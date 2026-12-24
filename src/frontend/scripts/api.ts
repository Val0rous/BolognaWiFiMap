import type { Ref } from "vue";
import type {
  ApiResponse,
  Area,
  AttendanceByDate,
  CrowdingAttendance,
  CrowdingByDate,
  DateRangeMetadata,
  MediansByDate,
  MovementsByDate,
  MovementsMedians,
  WeekdayArcsPayload,
  WeekdayZonesPayload,
  YearlyStatsCache,
  YearlyStatsPayload,
  YearlyStatsSlot,
  YearlyWeatherPayload,
} from "@shared/types";
import { addObjectToKey } from "@/utils/utils";
import {
  CACHE_TTL,
  isHistoricalDate,
  readCachedJson,
  writeCachedJson,
} from "@/utils/persistentCache";

const API_HEADERS: HeadersInit = {
  "X-Bologna-Client": "web",
};

let metadataInFlight: Promise<DateRangeMetadata | null> | null = null;

/**
 * Fetch available date ranges from the backend (30-min persistent Cache Storage).
 */
export function fetchMetadata(): Promise<DateRangeMetadata | null> {
  if (metadataInFlight) return metadataInFlight;

  const url = "/api/metadata";
  metadataInFlight = (async () => {
    try {
      const cached = await readCachedJson<DateRangeMetadata>(url);
      if (cached) return cached;

      const response = await fetch(url, { headers: API_HEADERS });
      if (!response.ok) return null;
      const data = (await response.json()) as ApiResponse<DateRangeMetadata>;
      if (data.success) {
        void writeCachedJson(url, data.results, CACHE_TTL.METADATA);
        return data.results;
      }
      console.error("Failed to fetch metadata:", data.message);
    } catch (error) {
      console.error("Failed to fetch metadata: an error occurred.", error);
    } finally {
      metadataInFlight = null;
    }
    return null;
  })();

  return metadataInFlight;
}

/**
 * Fetch all 81 areas & polygon coordinates (24-hour persistent Cache Storage).
 */
export async function fetchAreas(areas: Ref<Area[]>): Promise<boolean> {
  const url = "/api/areas";
  const cached = await readCachedJson<Area[]>(url);
  if (cached && cached.length > 0) {
    areas.value = cached;
    return true;
  }

  try {
    const response = await fetch(url, { headers: API_HEADERS });
    if (!response.ok) return false;
    const data = (await response.json()) as ApiResponse<Area[]>;
    if (data.success) {
      areas.value = data.results;
      if (data.results.length > 0) {
        void writeCachedJson(url, data.results, CACHE_TTL.AREAS);
      }
      return true;
    }
    console.error("Failed to fetch areas:", data.message);
  } catch (error) {
    console.error("Failed to fetch areas: an error occurred.", error);
  }
  return false;
}

/**
 * Fetch crowding & attendance for a specific day:
 *   1. Session memory cache (instant, 0 I/O)
 *   2. Persistent browser Cache Storage (immutable for historical dates >4d old, 30m recent)
 *   3. Cloudflare Edge-cached GET /api/crowding_attendance
 */
export async function fetchCrowdingAttendance(
  date: string,
  crowding: Ref<CrowdingByDate>,
  attendance: Ref<AttendanceByDate>
): Promise<boolean> {
  if (crowding.value[date] && attendance.value[date]) {
    return true;
  }

  const url = `/api/crowding_attendance?date=${encodeURIComponent(date)}`;
  const cached = await readCachedJson<CrowdingAttendance>(url);
  if (cached) {
    addObjectToKey(crowding, date, cached.crowding);
    addObjectToKey(attendance, date, cached.attendance);
    return true;
  }

  try {
    const response = await fetch(url, { headers: API_HEADERS });
    if (!response.ok) return false;
    const data = (await response.json()) as ApiResponse<CrowdingAttendance>;
    if (data.success) {
      addObjectToKey(crowding, date, data.results.crowding);
      addObjectToKey(attendance, date, data.results.attendance);

      const hasData =
        Object.keys(data.results.crowding).length > 0 ||
        Object.keys(data.results.attendance).length > 0;
      const historical = isHistoricalDate(date);
      // Never lock empty recent dates in long-term cache so newly published days appear promptly
      if (hasData || historical) {
        const ttl = historical ? CACHE_TTL.HISTORICAL_DAY : CACHE_TTL.RECENT_DAY;
        void writeCachedJson(url, data.results, ttl);
      }
      return true;
    }
    console.error("Failed to fetch crowding and attendance:", data.message);
  } catch (error) {
    console.error("Failed to fetch crowding and attendance: an error occurred.", error);
  }
  return false;
}

/**
 * Fetch movements & medians for a specific day (memory + persistent Cache Storage + edge cache).
 */
export async function fetchMovements(
  date: string,
  movements: Ref<MovementsByDate>,
  medians: Ref<MediansByDate>
): Promise<boolean> {
  if (movements.value[date] && medians.value[date]) {
    return true;
  }

  const url = `/api/movements?date=${encodeURIComponent(date)}`;
  const cached = await readCachedJson<MovementsMedians>(url);
  if (cached) {
    addObjectToKey(movements, date, cached.tot_pass);
    addObjectToKey(medians, date, cached.percentile_50);
    return true;
  }

  try {
    const response = await fetch(url, { headers: API_HEADERS });
    if (!response.ok) return false;
    const data = (await response.json()) as ApiResponse<MovementsMedians>;
    if (data.success) {
      addObjectToKey(movements, date, data.results.tot_pass);
      addObjectToKey(medians, date, data.results.percentile_50);

      const hasData =
        Object.keys(data.results.tot_pass).length > 0 ||
        Object.keys(data.results.percentile_50).length > 0;
      const historical = isHistoricalDate(date);
      if (hasData || historical) {
        const ttl = historical ? CACHE_TTL.HISTORICAL_DAY : CACHE_TTL.RECENT_DAY;
        void writeCachedJson(url, data.results, ttl);
      }
      return true;
    }
    console.error("Failed to fetch movements:", data.message);
  } catch (error) {
    console.error("Failed to fetch movements: an error occurred.", error);
  }
  return false;
}

/**
 * Fetch a precompiled yearly rollup slice (`max` or discrete hour `00`..`23`)
 * with persistent browser Cache Storage (365d for past years, 6h for current year).
 */
export async function fetchYearlyStats(
  year: number,
  slot: YearlyStatsSlot,
  cache: Ref<YearlyStatsCache>
): Promise<YearlyStatsPayload | null> {
  const key = `${year}:${slot}`;
  const existing = cache.value[key];
  if (existing) return existing;

  const url = `/api/yearly?year=${year}&slot=${encodeURIComponent(slot)}`;
  const cached = await readCachedJson<YearlyStatsPayload>(url);
  if (cached && cached.pairs !== undefined) {
    cache.value = {
      ...cache.value,
      [key]: cached,
    };
    return cached;
  }

  try {
    const response = await fetch(url, { headers: API_HEADERS });
    const data = (await response.json()) as ApiResponse<YearlyStatsPayload>;
    if (data.success) {
      cache.value = {
        ...cache.value,
        [key]: data.results,
      };
      if (data.results.dates.length > 0) {
        const isPastYear = year < new Date().getUTCFullYear();
        const ttl = isPastYear ? CACHE_TTL.HISTORICAL_YEAR_STATS : CACHE_TTL.CURRENT_YEAR_STATS;
        void writeCachedJson(url, data.results, ttl);
      }
      return data.results;
    }
    console.error("Failed to fetch yearly stats:", data.message);
  } catch (error) {
    console.error("Failed to fetch yearly stats: an error occurred.", error);
  }
  return null;
}

/**
 * Fetch precomputed discrete 24-hour weekday averages for all 81 Wi-Fi zones (7-day Cache Storage).
 */
export async function fetchWeekdayZoneProfiles(): Promise<WeekdayZonesPayload | null> {
  const url = "/api/yearly?weekday=zones";
  const cached = await readCachedJson<WeekdayZonesPayload>(url);
  if (cached && Object.keys(cached.zones ?? {}).length > 0) return cached;

  try {
    const response = await fetch(url, { headers: API_HEADERS });
    if (!response.ok) return null;
    const data = (await response.json()) as ApiResponse<WeekdayZonesPayload>;
    if (data.success && data.results && Object.keys(data.results.zones ?? {}).length > 0) {
      void writeCachedJson(url, data.results, CACHE_TTL.WEEKDAY_PROFILES);
      return data.results;
    }
  } catch (error) {
    console.error("Failed to fetch weekday zone profiles:", error);
  }
  return null;
}

/**
 * Fetch precomputed discrete 24-hour weekday averages for directed O-D arcs on a specific weekday (0=Mon..6=Sun).
 */
export async function fetchWeekdayArcProfiles(dow: number): Promise<WeekdayArcsPayload | null> {
  const cleanDow = Math.max(0, Math.min(6, Math.trunc(dow)));
  const url = `/api/yearly?weekday=arcs&dow=${cleanDow}`;
  const cached = await readCachedJson<WeekdayArcsPayload>(url);
  if (cached && cached.dayCount > 0) return cached;

  try {
    const response = await fetch(url, { headers: API_HEADERS });
    if (!response.ok) return null;
    const data = (await response.json()) as ApiResponse<WeekdayArcsPayload>;
    if (data.success && data.results && data.results.dayCount > 0) {
      void writeCachedJson(url, data.results, CACHE_TTL.WEEKDAY_PROFILES);
      return data.results;
    }
  } catch (error) {
    console.error("Failed to fetch weekday arc profiles:", error);
  }
  return null;
}

/**
 * Fetch compact historical hourly weather for Bologna for a full calendar year from R2 edge cache
 * (`GET /api/yearly?weather=YYYY`, cached 365d for past years and 6h for current year).
 */
export async function fetchYearlyWeather(year: number): Promise<YearlyWeatherPayload | null> {
  const url = `/api/yearly?weather=${year}`;
  const cached = await readCachedJson<YearlyWeatherPayload>(url);
  if (
    cached &&
    Object.keys(cached.days ?? {}).length > 0 &&
    (year < 2023 || Object.values(cached.days).some((d) => Array.isArray(d.q)))
  ) {
    return cached;
  }

  try {
    const response = await fetch(url, { headers: API_HEADERS });
    if (!response.ok) return null;
    const data = (await response.json()) as ApiResponse<YearlyWeatherPayload>;
    if (data.success && data.results && Object.keys(data.results.days ?? {}).length > 0) {
      const isPastYear = year < new Date().getUTCFullYear();
      const ttl = isPastYear ? CACHE_TTL.HISTORICAL_YEAR_STATS : CACHE_TTL.CURRENT_YEAR_STATS;
      void writeCachedJson(url, data.results, ttl);
      return data.results;
    }
  } catch (error) {
    console.error(`Failed to fetch yearly weather (${year}):`, error);
  }
  return null;
}
