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
  YearlyStatsCache,
  YearlyStatsPayload,
  YearlyStatsSlot,
} from "@shared/types";
import { addObjectToKey } from "@/utils/utils";

const API_HEADERS: HeadersInit = {
  "X-Bologna-Client": "web",
};

/**
 * Fetch available date ranges from the backend.
 */
export async function fetchMetadata(): Promise<DateRangeMetadata | null> {
  try {
    const response = await fetch("/api/metadata", { headers: API_HEADERS });
    const data = (await response.json()) as ApiResponse<DateRangeMetadata>;
    if (data.success) {
      return data.results;
    }
    console.error("Failed to fetch metadata:", data.message);
  } catch (error) {
    console.error("Failed to fetch metadata: an error occurred.", error);
  }
  return null;
}

/**
 * Fetch all areas from server (GET enables Cloudflare edge caching).
 */
export async function fetchAreas(areas: Ref<Area[]>): Promise<void> {
  try {
    const response = await fetch("/api/areas", { headers: API_HEADERS });
    const data = (await response.json()) as ApiResponse<Area[]>;
    if (data.success) {
      areas.value = data.results;
    } else {
      console.error("Failed to fetch areas:", data.message);
    }
  } catch (error) {
    console.error("Failed to fetch areas: an error occurred.", error);
  }
}

/**
 * Fetch all crowding and attendance for a specific day (GET for edge cache + in-memory cache).
 */
export async function fetchCrowdingAttendance(
  date: string,
  crowding: Ref<CrowdingByDate>,
  attendance: Ref<AttendanceByDate>
): Promise<void> {
  if (crowding.value[date] && attendance.value[date]) {
    return;
  }

  try {
    const response = await fetch(
      `/api/crowding_attendance?date=${encodeURIComponent(date)}`,
      { headers: API_HEADERS }
    );
    const data = (await response.json()) as ApiResponse<CrowdingAttendance>;
    if (data.success) {
      addObjectToKey(crowding, date, data.results.crowding);
      addObjectToKey(attendance, date, data.results.attendance);
    } else {
      console.error("Failed to fetch crowding and attendance:", data.message);
    }
  } catch (error) {
    console.error("Failed to fetch crowding and attendance: an error occurred.", error);
  }
}

/**
 * Fetch all movements for a specific day (GET for edge cache + in-memory cache).
 */
export async function fetchMovements(
  date: string,
  movements: Ref<MovementsByDate>,
  medians: Ref<MediansByDate>
): Promise<void> {
  if (movements.value[date] && medians.value[date]) {
    return;
  }

  try {
    const response = await fetch(`/api/movements?date=${encodeURIComponent(date)}`, {
      headers: API_HEADERS,
    });
    const data = (await response.json()) as ApiResponse<MovementsMedians>;
    if (data.success) {
      addObjectToKey(movements, date, data.results.tot_pass);
      addObjectToKey(medians, date, data.results.percentile_50);
    } else {
      console.error("Failed to fetch movements:", data.message);
    }
  } catch (error) {
    console.error("Failed to fetch movements: an error occurred.", error);
  }
}

/**
 * Fetch a precompiled yearly rollup slice (`max` or discrete hour `00`..`23`)
 * served from private R2 `bologna-stats` via `GET /api/yearly?year=YYYY&slot=...`.
 */
export async function fetchYearlyStats(
  year: number,
  slot: YearlyStatsSlot,
  cache: Ref<YearlyStatsCache>
): Promise<YearlyStatsPayload | null> {
  const key = `${year}:${slot}`;
  const existing = cache.value[key];
  if (existing) return existing;

  try {
    const response = await fetch(`/api/yearly?year=${year}&slot=${encodeURIComponent(slot)}`, {
      headers: API_HEADERS,
    });
    const data = (await response.json()) as ApiResponse<YearlyStatsPayload>;
    if (data.success) {
      cache.value = {
        ...cache.value,
        [key]: data.results,
      };
      return data.results;
    }
    console.error("Failed to fetch yearly stats:", data.message);
  } catch (error) {
    console.error("Failed to fetch yearly stats: an error occurred.", error);
  }
  return null;
}
