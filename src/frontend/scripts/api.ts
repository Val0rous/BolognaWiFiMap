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
  msUntilNextSyncUtc,
  readCachedJson,
  SYNC_WINDOWS_MAIN,
  SYNC_WINDOWS_WEATHER,
  writeCachedJson,
} from "@/utils/persistentCache";

const API_HEADERS: HeadersInit = {
  "X-Bologna-Client": "web",
};

const PROD_STATS_BASE_URL = "https://bologna-stats.valorous.dev";

/**
 * Resolve base URL for precomputed R2 analytics JSON:
 * - Explicit `VITE_STATS_BASE_URL` env override (set to `""` or `"none"` to force Worker `/api/yearly`)
 * - Production builds (`import.meta.env.PROD`): `https://bologna-stats.valorous.dev` (direct R2 CDN, 0 Worker calls)
 * - Local dev (`npm run dev`): `null` (uses local Worker `/api/yearly` + local SQLite fallback)
 */
function getStatsBaseUrl(): string | null {
  const override = import.meta.env.VITE_STATS_BASE_URL;
  if (override !== undefined) {
    const trimmed = override.trim().replace(/\/+$/, "");
    return trimmed.length > 0 && trimmed.toLowerCase() !== "none" ? trimmed : null;
  }
  return import.meta.env.PROD ? PROD_STATS_BASE_URL : null;
}

/**
 * Fetch raw unwrapped analytics JSON directly from `bologna-stats.valorous.dev` without custom headers
 * (zero CORS `OPTIONS` preflights, zero Worker CPU, zero D1 reads), transparently falling back to
 * Worker `/api/yearly?...` on 404 (e.g., Jan 1 before first cron populates R2), outdated schema, or network failure.
 */
async function fetchStatsWithFallback<T>(
  r2Path: string,
  fallbackUrl: string,
  isValidDirect: (payload: T) => boolean,
  isValidFallback: (payload: T) => boolean = isValidDirect
): Promise<T | null> {
  const statsBase = getStatsBaseUrl();
  if (statsBase) {
    try {
      // Simple CORS GET (no custom headers) -> browser sends Origin/Referer automatically, 0 preflights
      const directRes = await fetch(`${statsBase}/${r2Path}`);
      if (directRes.ok) {
        const directData = (await directRes.json()) as T;
        if (directData && isValidDirect(directData)) {
          return directData;
        }
      }
    } catch {
      // Fall through to Worker `/api/yearly` fallback below
    }
  }

  const response = await fetch(fallbackUrl, { headers: API_HEADERS });
  if (!response.ok) return null;
  const data = (await response.json()) as ApiResponse<T>;
  if (data.success) {
    if (!data.results || !isValidFallback(data.results)) return null;
    return data.results;
  }
  console.error(`Failed to fetch ${fallbackUrl}:`, data.message);
  return null;
}

const inFlightRequests = new Map<string, Promise<unknown>>();

function deduplicateInFlight<T>(key: string, task: () => Promise<T>): Promise<T> {
  const existing = inFlightRequests.get(key);
  if (existing) return existing as Promise<T>;

  const promise = task().finally(() => {
    if (inFlightRequests.get(key) === promise) {
      inFlightRequests.delete(key);
    }
  });
  inFlightRequests.set(key, promise);
  return promise;
}

/**
 * Fetch available date ranges directly from R2 CDN (`bologna-stats.valorous.dev/metadata.json`,
 * falling back to `/api/metadata`), with persistent Cache Storage aligned to 06:15 / 09:45 UTC crons.
 */
export function fetchMetadata(): Promise<DateRangeMetadata | null> {
  const fallbackUrl = "/api/metadata";
  return deduplicateInFlight<DateRangeMetadata | null>(fallbackUrl, async () => {
    try {
      const cached = await readCachedJson<DateRangeMetadata>(fallbackUrl);
      if (cached) return cached;

      const result = await fetchStatsWithFallback<DateRangeMetadata>(
        "metadata.json",
        fallbackUrl,
        (d) => Boolean(d.crowding_attendance?.max_date || d.movements?.max_date),
        (d) => Boolean(d.crowding_attendance && d.movements)
      );
      if (result) {
        if (result.crowding_attendance.max_date || result.movements.max_date) {
          void writeCachedJson(fallbackUrl, result, msUntilNextSyncUtc(SYNC_WINDOWS_MAIN));
        }
        return result;
      }
    } catch (error) {
      console.error("Failed to fetch metadata: an error occurred.", error);
    }
    return null;
  });
}

/**
 * Fetch all 81 areas & polygon coordinates directly from R2 CDN (`bologna-stats.valorous.dev/areas.json`,
 * falling back to `/api/areas`), cached in persistent Cache Storage for 24 hours.
 */
export async function fetchAreas(areas: Ref<Area[]>): Promise<boolean> {
  const fallbackUrl = "/api/areas";
  const result = await deduplicateInFlight<Area[] | null>(fallbackUrl, async () => {
    const cached = await readCachedJson<Area[]>(fallbackUrl);
    if (cached && cached.length > 0) return cached;

    try {
      const fetched = await fetchStatsWithFallback<Area[]>(
        "areas.json",
        fallbackUrl,
        (d) => Array.isArray(d) && d.length > 0,
        (d) => Array.isArray(d)
      );
      if (fetched) {
        if (fetched.length > 0) {
          void writeCachedJson(fallbackUrl, fetched, CACHE_TTL.AREAS);
        }
        return fetched;
      }
    } catch (error) {
      console.error("Failed to fetch areas: an error occurred.", error);
    }
    return null;
  });

  if (result) {
    areas.value = result;
    return true;
  }
  return false;
}

/**
 * Fetch crowding & attendance for a specific day:
 *   1. Session memory cache (instant, 0 I/O)
 *   2. Persistent browser Cache Storage (365d immutable historical dates >4d old, sync-window aligned for recent)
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
  const payload = await deduplicateInFlight<CrowdingAttendance | null>(url, async () => {
    const cached = await readCachedJson<CrowdingAttendance>(url);
    if (cached) return cached;

    try {
      const response = await fetch(url, { headers: API_HEADERS });
      if (!response.ok) return null;
      const data = (await response.json()) as ApiResponse<CrowdingAttendance>;
      if (data.success) {
        if (!data.results) return null;
        const hasData =
          Object.keys(data.results.crowding ?? {}).length > 0 ||
          Object.keys(data.results.attendance ?? {}).length > 0;
        const historical = isHistoricalDate(date);
        // Long-cache non-empty historical dates for 365d; align recent (and empty historical pre-backfill)
        // dates to the next UTC sync window so newly published/backfilled days unlock promptly.
        if (hasData) {
          const ttl = historical ? CACHE_TTL.HISTORICAL_DAY : msUntilNextSyncUtc(SYNC_WINDOWS_MAIN);
          void writeCachedJson(url, data.results, ttl);
        } else if (historical) {
          void writeCachedJson(url, data.results, msUntilNextSyncUtc(SYNC_WINDOWS_MAIN));
        }
        return data.results;
      }
      console.error("Failed to fetch crowding and attendance:", data.message);
    } catch (error) {
      console.error("Failed to fetch crowding and attendance: an error occurred.", error);
    }
    return null;
  });

  if (payload) {
    addObjectToKey(crowding, date, payload.crowding);
    addObjectToKey(attendance, date, payload.attendance);
    return true;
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
  const payload = await deduplicateInFlight<MovementsMedians | null>(url, async () => {
    const cached = await readCachedJson<MovementsMedians>(url);
    if (cached) return cached;

    try {
      const response = await fetch(url, { headers: API_HEADERS });
      if (!response.ok) return null;
      const data = (await response.json()) as ApiResponse<MovementsMedians>;
      if (data.success) {
        if (!data.results) return null;
        const hasData =
          Object.keys(data.results.tot_pass ?? {}).length > 0 ||
          Object.keys(data.results.percentile_50 ?? {}).length > 0;
        const historical = isHistoricalDate(date);
        if (hasData) {
          const ttl = historical ? CACHE_TTL.HISTORICAL_DAY : msUntilNextSyncUtc(SYNC_WINDOWS_MAIN);
          void writeCachedJson(url, data.results, ttl);
        } else if (historical) {
          void writeCachedJson(url, data.results, msUntilNextSyncUtc(SYNC_WINDOWS_MAIN));
        }
        return data.results;
      }
      console.error("Failed to fetch movements:", data.message);
    } catch (error) {
      console.error("Failed to fetch movements: an error occurred.", error);
    }
    return null;
  });

  if (payload) {
    addObjectToKey(movements, date, payload.tot_pass);
    addObjectToKey(medians, date, payload.percentile_50);
    return true;
  }
  return false;
}

/**
 * Fetch a precompiled yearly rollup slice (`max` or discrete hour `00`..`23`) directly from R2 CDN
 * (`bologna-stats.valorous.dev/yearly/{year}/{slot}.json`, falling back to `/api/yearly`)
 * with persistent browser Cache Storage (365d for past years, sync-window aligned for current year).
 */
export async function fetchYearlyStats(
  year: number,
  slot: YearlyStatsSlot,
  cache: Ref<YearlyStatsCache>
): Promise<YearlyStatsPayload | null> {
  const key = `${year}:${slot}`;
  const existing = cache.value[key];
  if (existing) return existing;

  const fallbackUrl = `/api/yearly?year=${year}&slot=${encodeURIComponent(slot)}`;
  const r2Path = `yearly/${year}/${encodeURIComponent(slot)}.json`;
  const payload = await deduplicateInFlight<YearlyStatsPayload | null>(fallbackUrl, async () => {
    const cached = await readCachedJson<YearlyStatsPayload>(fallbackUrl);
    if (cached && cached.pairs !== undefined) return cached;

    try {
      const result = await fetchStatsWithFallback<YearlyStatsPayload>(
        r2Path,
        fallbackUrl,
        (d) => Array.isArray(d.dates) && d.pairs !== undefined,
        (d) => Array.isArray(d.dates)
      );
      if (result) {
        if (result.dates.length > 0) {
          const isPastYear = year < new Date().getUTCFullYear();
          const ttl = isPastYear
            ? CACHE_TTL.HISTORICAL_YEAR_STATS
            : msUntilNextSyncUtc(SYNC_WINDOWS_MAIN);
          void writeCachedJson(fallbackUrl, result, ttl);
        }
        return result;
      }
    } catch (error) {
      console.error("Failed to fetch yearly stats: an error occurred.", error);
    }
    return null;
  });

  if (payload) {
    cache.value = {
      ...cache.value,
      [key]: payload,
    };
  }
  return payload;
}

/**
 * Fetch precomputed discrete 24-hour weekday averages for all 81 Wi-Fi zones (7-day Cache Storage).
 */
export function fetchWeekdayZoneProfiles(): Promise<WeekdayZonesPayload | null> {
  const fallbackUrl = "/api/yearly?weekday=zones";
  return deduplicateInFlight<WeekdayZonesPayload | null>(fallbackUrl, async () => {
    const cached = await readCachedJson<WeekdayZonesPayload>(fallbackUrl);
    if (cached && cached.city !== undefined && Object.keys(cached.zones ?? {}).length > 0) return cached;

    try {
      const result = await fetchStatsWithFallback<WeekdayZonesPayload>(
        "profiles/weekday_zones.json",
        fallbackUrl,
        (d) => d.city !== undefined && Object.keys(d.zones ?? {}).length > 0,
        (d) => Object.keys(d.zones ?? {}).length > 0
      );
      if (result) {
        void writeCachedJson(fallbackUrl, result, CACHE_TTL.WEEKDAY_PROFILES);
        return result;
      }
    } catch (error) {
      console.error("Failed to fetch weekday zone profiles:", error);
    }
    return null;
  });
}

/**
 * Fetch precomputed discrete 24-hour weekday averages for directed O-D arcs on a specific weekday (0=Mon..6=Sun).
 */
export function fetchWeekdayArcProfiles(dow: number): Promise<WeekdayArcsPayload | null> {
  const cleanDow = Math.max(0, Math.min(6, Math.trunc(dow)));
  const fallbackUrl = `/api/yearly?weekday=arcs&dow=${cleanDow}`;
  return deduplicateInFlight<WeekdayArcsPayload | null>(fallbackUrl, async () => {
    const cached = await readCachedJson<WeekdayArcsPayload>(fallbackUrl);
    if (cached && cached.dayCount > 0) return cached;

    try {
      const result = await fetchStatsWithFallback<WeekdayArcsPayload>(
        `profiles/weekday_arcs_${cleanDow}.json`,
        fallbackUrl,
        (d) => typeof d.dayCount === "number" && d.dayCount > 0 && d.pairs !== undefined,
        (d) => typeof d.dayCount === "number" && d.dayCount > 0
      );
      if (result) {
        void writeCachedJson(fallbackUrl, result, CACHE_TTL.WEEKDAY_PROFILES);
        return result;
      }
    } catch (error) {
      console.error("Failed to fetch weekday arc profiles:", error);
    }
    return null;
  });
}

/**
 * Fetch compact historical hourly weather + AQI for Bologna for a full calendar year directly from R2 CDN
 * (`bologna-stats.valorous.dev/weather/{year}.json`, falling back to `/api/yearly?weather=YYYY`,
 * cached 365d for past years and aligned to 06:15 UTC cron for current year).
 */
export function fetchYearlyWeather(year: number): Promise<YearlyWeatherPayload | null> {
  const fallbackUrl = `/api/yearly?weather=${year}`;
  return deduplicateInFlight<YearlyWeatherPayload | null>(fallbackUrl, async () => {
    const cached = await readCachedJson<YearlyWeatherPayload>(fallbackUrl);
    if (
      cached &&
      Object.keys(cached.days ?? {}).length > 0 &&
      (year < 2023 || Object.values(cached.days).some((d) => Array.isArray(d.q))) &&
      Object.values(cached.days).some((d) => Array.isArray(d.f))
    ) {
      return cached;
    }

    try {
      const result = await fetchStatsWithFallback<YearlyWeatherPayload>(
        `weather/${year}.json`,
        fallbackUrl,
        (d) =>
          Object.keys(d.days ?? {}).length > 0 &&
          (year < 2023 || Object.values(d.days).some((day) => Array.isArray(day.q))) &&
          Object.values(d.days).some((day) => Array.isArray(day.f)),
        (d) => Object.keys(d.days ?? {}).length > 0
      );
      if (result) {
        const isPastYear = year < new Date().getUTCFullYear();
        const ttl = isPastYear
          ? CACHE_TTL.HISTORICAL_YEAR_STATS
          : msUntilNextSyncUtc(SYNC_WINDOWS_WEATHER);
        void writeCachedJson(fallbackUrl, result, ttl);
        return result;
      }
    } catch (error) {
      console.error(`Failed to fetch yearly weather (${year}):`, error);
    }
    return null;
  });
}
