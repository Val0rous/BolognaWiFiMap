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
