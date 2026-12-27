/**
 * Shared TypeScript domain types for BolognaWiFiMap.
 * Translated and expanded from legacy/src/frontend/utils/types.js
 */

/** A [latitude, longitude] coordinate pair. */
export type LatLngTuple = [number, number];

/** An array containing 24 integers, one for each hour (00..23). */
export type HourlyData = [
  number, number, number, number, number, number,
  number, number, number, number, number, number,
  number, number, number, number, number, number,
  number, number, number, number, number, number,
];

/** Wi-Fi coverage area with centroid and polygon ring coordinates. */
export interface Area {
  zone_id: string;
  zone_name: string;
  latitude: number;
  longitude: number;
  coordinates: LatLngTuple[];
}

/** Crowding (affollamento) indexed by zone_id -> 24 hourly values. */
export type Crowding = Record<string, HourlyData>;

/** Attendance (affluenza) indexed by zone_id -> 24 hourly values. */
export type Attendance = Record<string, HourlyData>;

/** Combined crowding & attendance response payload for a single date. */
export interface CrowdingAttendance {
  crowding: Crowding;
  attendance: Attendance;
}

/** Total passengers (tot_pass) indexed by zone_id_from -> zone_id_to -> 24 hourly values. */
export type Movements = Record<string, Record<string, HourlyData>>;

/** Median / 50th percentile (percentile_50) indexed by zone_id_from -> zone_id_to -> 24 hourly values. */
export type Medians = Record<string, Record<string, HourlyData>>;

/** Combined movements & medians response payload for a single date. */
export interface MovementsMedians {
  tot_pass: Movements;
  percentile_50: Medians;
}

/** Cache maps keyed by ISO date string (YYYY-MM-DD). */
export type CrowdingByDate = Record<string, Crowding>;
export type AttendanceByDate = Record<string, Attendance>;
export type MovementsByDate = Record<string, Movements>;
export type MediansByDate = Record<string, Medians>;

/** Types of map data views. */
export const View = {
  Areas: "Areas",
  Crowding: "Crowding",
  Attendance: "Attendance",
  Movements: "Movements",
  Medians: "Medians",
} as const;
export type View = (typeof View)[keyof typeof View];

/** Types of base map layers. */
export const Maps = {
  Default: "Default",
  Satellite: "Satellite",
  Terrain: "Terrain",
} as const;
export type Maps = (typeof Maps)[keyof typeof Maps];

/** Standard API response envelope matching legacy PHP endpoints. */
export type ApiResponse<T> =
  | { success: true; results: T }
  | { success: false; message: string };

/** Metadata about available date ranges in the database (useful for TimeMachine slider later). */
export interface DateRangeMetadata {
  crowding_attendance: {
    min_date: string | null;
    max_date: string | null;
  };
  movements: {
    min_date: string | null;
    max_date: string | null;
  };
}

/** Discrete yearly rollup slot: daily max/total ("max") or exact discrete hour ("00".."23"). */
export type YearlyStatsSlot =
  | "max"
  | "00" | "01" | "02" | "03" | "04" | "05"
  | "06" | "07" | "08" | "09" | "10" | "11"
  | "12" | "13" | "14" | "15" | "16" | "17"
  | "18" | "19" | "20" | "21" | "22" | "23";

/** Per-zone daily rollup arrays for one calendar year & slot (index-aligned with `YearlyStatsPayload.dates`). */
export interface YearlyZoneSeries {
  /** Crowding (daily max for "max" slot, or exact discrete hour value for "00".."23") */
  c: number[];
  /** Attendance (daily max for "max" slot, or exact discrete hour value for "00".."23") */
  a: number[];
  /** Inflow passengers (daily total for "max" slot, or exact discrete hour inflow for "00".."23") */
  in: number[];
  /** Outflow passengers (daily total for "max" slot, or exact discrete hour outflow for "00".."23") */
  out: number[];
}

/** Per-pair daily movement rollup arrays for one calendar year & slot (index-aligned with `dates`). */
export interface YearlyPairSeries {
  /** Passengers (daily total for "max" slot, or exact discrete hour count for "00".."23") */
  p: number[];
  /** Median travel time in seconds (weighted daily average for "max" slot, or exact discrete hour for "00".."23") */
  m: number[];
}

/** Precomputed yearly rollup JSON stored in private R2 bucket `bologna-stats` (`yearly/YYYY/{slot}.json`). */
export interface YearlyStatsPayload {
  year: number;
  slot: YearlyStatsSlot;
  generatedAt: string;
  /** Sorted ISO dates (YYYY-MM-DD) with data in this calendar year */
  dates: string[];
  /** City-wide daily totals of zone peaks/flows (aligned with `dates`) for the Year TimeMachine ribbon */
  city: {
    crowding: number[];
    attendance: number[];
    movements: number[];
  };
  /** Per-zone daily series keyed by zone_id */
  zones: Record<string, YearlyZoneSeries>;
  /** Per-directed-pair daily series keyed by `${zone_id_from}|${zone_id_to}` (only active pairs included) */
  pairs?: Record<string, YearlyPairSeries>;
}

/** In-memory cache keyed by `${year}:${slot}` (e.g. "2026:max", "2026:17"). */
export type YearlyStatsCache = Record<string, YearlyStatsPayload>;

/**
 * Typical hourly profile per weekday (0 = Monday .. 6 = Sunday) for one Wi-Fi zone.
 * Each metric holds 7 arrays of 24 discrete hourly averages (`00`..`23`).
 */
export interface WeekdayZoneProfile {
  /** Crowding average by [dow][hour] */
  c: number[][];
  /** Attendance average by [dow][hour] */
  a: number[][];
  /** Average directional flow `(in + out) / 2` by [dow][hour] */
  f: number[][];
}

/** Precomputed zone + citywide weekday profiles stored in R2 (`profiles/weekday_zones.json`). */
export interface WeekdayZonesPayload {
  generatedAt: string;
  /** Number of sampled days per weekday (0 = Mon .. 6 = Sun) */
  dayCounts: number[];
  /** Citywide hourly averages by [dow][hour] for the global TimeMachine ribbon */
  city?: {
    c: number[][];
    a: number[][];
    m: number[][];
    med: number[][];
  };
  zones: Record<string, WeekdayZoneProfile>;
}

/** Typical hourly profile for one directed O-D pair on a specific weekday (24 discrete hours). */
export interface WeekdayArcProfile {
  /** Typical hourly passengers (`00`..`23`) */
  p: number[];
  /** Typical hourly median travel time in seconds (`00`..`23`) */
  m: number[];
}

/** Precomputed directed-arc weekday profile stored in R2 (`profiles/weekday_arcs_{dow}.json`). */
export interface WeekdayArcsPayload {
  dow: number;
  generatedAt: string;
  dayCount: number;
  pairs: Record<string, WeekdayArcProfile>;
}

/** 24-hour historical weather + air quality series for one ISO date (`00:00`..`23:00` Europe/Rome). */
export interface DailyWeatherHours {
  /** Temperature at 2m (°C, rounded to 0.5°C) */
  t: number[];
  /** Hourly precipitation (mm, rounded to 0.1 mm) */
  p: number[];
  /** WMO weather interpretation code */
  w: number[];
  /** Optional European AQI (0..100+, Copernicus CAMS via Open-Meteo; available from Aug 2022+) */
  q?: number[];
  /** Optional apparent ("feels like") temperature at 2m (°C, rounded to 0.5°C) */
  f?: number[];
  /** Optional relative humidity at 2m (0..100%) */
  h?: number[];
  /** Optional wind speed at 10m (km/h, rounded integer) */
  s?: number[];
}

/** Compact per-year hourly weather archive stored in R2 (`weather/{year}.json`). */
export interface YearlyWeatherPayload {
  year: number;
  generatedAt: string;
  days: Record<string, DailyWeatherHours>;
}
