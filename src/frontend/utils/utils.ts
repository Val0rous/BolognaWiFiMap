import type { Ref } from "vue";

/**
 * Store/merge a daily payload onto a Vue Ref cache object keyed by date (YYYY-MM-DD).
 */
export function addObjectToKey<T extends object>(
  targetRef: Ref<Record<string, T>>,
  key: string,
  newObject: T
): void {
  const existing = targetRef.value[key] ?? ({} as T);
  targetRef.value = {
    ...targetRef.value,
    [key]: Object.assign({}, existing, newObject),
  };
}

export type LatestDateKind = "crowding" | "movements";

/**
 * Compute the latest calendar date expected to have published Bologna Wi-Fi data
 * (Europe/Rome calendar day; Worker syncs daily at 09:30 UTC):
 * - Crowding / Attendance: 2 days ago normally, 3 days ago between Rome midnight and ~10:00 UTC
 * - Movements / Medians:   3 days ago normally, 4 days ago between Rome midnight and ~10:00 UTC
 */
export function getLatestExpectedDate(
  kind: LatestDateKind = "crowding",
  now = new Date()
): string {
  const formatter = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Europe/Rome",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    hourCycle: "h23",
  });

  const parts = formatter.formatToParts(now);
  const get = (type: Intl.DateTimeFormatPartTypes) =>
    parts.find((p) => p.type === type)?.value ?? "00";

  const bolognaToday = `${get("year")}-${get("month")}-${get("day")}`;
  const romeHour = Number.parseInt(get("hour"), 10) % 24;
  // Covers BOTH 00:00..00:59/01:59 Rome time (when UTC is still 22..23 of prev day) AND 00:00..09:59 UTC
  const beforePublish = now.getUTCHours() < 10 || romeHour < 10;

  const lagDays =
    kind === "movements"
      ? beforePublish
        ? -4
        : -3
      : beforePublish
        ? -3
        : -2;

  return calculateDate(bolognaToday, lagDays);
}

/**
 * Current local time used as default time and Reset target:
 * - Interpolated mode: exact current hour & minute (e.g. 17:16)
 * - Raw hourly mode: current hour at :00 (e.g. 17:00 until 17:59)
 */
export function getCurrentTime(
  interpolated: boolean,
  now = new Date()
): { hour: number; minute: number } {
  return {
    hour: now.getHours(),
    minute: interpolated ? now.getMinutes() : 0,
  };
}

/**
 * Current local hour (0..23).
 */
export function getCurrentHour(now = new Date()): number {
  return now.getHours();
}

/**
 * Default initial date (respects Bologna's daily publish schedule).
 */
export function getInitialDate(): string {
  return getLatestExpectedDate();
}

/**
 * Shift an ISO date string (YYYY-MM-DD) by `offset` days (UTC-safe to avoid DST shifts).
 */
export function calculateDate(dateString: string, offset: number): string {
  const date = new Date(`${dateString}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + offset);
  const year = date.getUTCFullYear();
  const month = String(date.getUTCMonth() + 1).padStart(2, "0");
  const day = String(date.getUTCDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

/**
 * Convert (YYYY-MM-DD, hour 0..23, minute 0..59) into UTC epoch milliseconds for continuous TimeMachine math.
 */
export function dateHourToEpochMs(dateStr: string, hour: number, minute = 0): number {
  const base = Date.parse(`${dateStr}T00:00:00Z`);
  return base + hour * 3_600_000 + minute * 60_000;
}

/**
 * Convert UTC epoch milliseconds back to { date: YYYY-MM-DD, hour: 0..23, minute: 0..59 }.
 */
export function epochMsToDateHour(epochMs: number): {
  date: string;
  hour: number;
  minute: number;
} {
  const d = new Date(epochMs);
  const year = d.getUTCFullYear();
  const month = String(d.getUTCMonth() + 1).padStart(2, "0");
  const day = String(d.getUTCDate()).padStart(2, "0");
  return {
    date: `${year}-${month}-${day}`,
    hour: d.getUTCHours(),
    minute: d.getUTCMinutes(),
  };
}

/**
 * Sample an hourly 24-element series either raw (exact integer hour) or linearly interpolated
 * between `hour` and `hour + 1` (or `nextDayHour0` when crossing 23:xx -> 00:00).
 *
 * When `treatZeroAsMissing` is true (used for intensive metrics like median travel time where
 * `0` means "No data" rather than 0 seconds), never linearly ramp toward/from `0` — otherwise
 * interpolated durations near a no-data hour approach 0s and speed shoots to infinity!
 */
export function sampleHourlyValue(
  series: readonly number[] | undefined,
  hour: number,
  minute: number,
  interpolated: boolean,
  nextDayHour0?: number,
  treatZeroAsMissing = false
): number {
  if (!series) return NaN;
  const v0 = series[hour];
  if (v0 === undefined) return NaN;
  if (!interpolated || minute <= 0) return v0;

  const frac = Math.max(0, Math.min(1, minute / 60));
  const v1 = hour < 23 ? (series[hour + 1] ?? v0) : (nextDayHour0 ?? v0);

  if (treatZeroAsMissing && (v0 <= 0 || v1 <= 0)) {
    if (v0 <= 0 && v1 <= 0) return 0;
    return frac < 0.5 ? v0 : v1;
  }

  return v0 + (v1 - v0) * frac;
}

/**
 * Sample an hourly median-time series without ever interpolating toward `0` ("No data").
 */
export function sampleHourlyMedian(
  series: readonly number[] | undefined,
  hour: number,
  minute: number,
  interpolated: boolean,
  nextDayHour0?: number
): number {
  return sampleHourlyValue(series, hour, minute, interpolated, nextDayHour0, true);
}

/**
 * Format a compact whole-hour tick label for daily charts (`00`..`23` in 24h, or `12A`, `3A`, `12P`, `3P` in 12h).
 */
export function formatHourTick(hour: number, use24Hour: boolean): string {
  const h = ((Math.trunc(hour) % 24) + 24) % 24;
  if (use24Hour) return String(h).padStart(2, "0");
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return `${h12}${h < 12 ? "A" : "P"}`;
}

/**
 * Format a whole-hour label with full AM/PM (`00`..`23` in 24h, or `12 AM`, `3 PM` in 12h).
 * Used for TimeMachine ruler ticks and Weather/AQI chart ticks.
 */
export function formatHourAmPm(hour: number, use24Hour: boolean): string {
  const h = ((Math.trunc(hour) % 24) + 24) % 24;
  if (use24Hour) return String(h).padStart(2, "0");
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return `${h12} ${h < 12 ? "AM" : "PM"}`;
}

/**
 * Format a discrete whole hour (`14:00` in 24h, or `12 AM`, `4 PM` in 12h).
 */
export function formatHourClock(hour: number, use24Hour: boolean): string {
  const h = ((Math.trunc(hour) % 24) + 24) % 24;
  if (use24Hour) return `${String(h).padStart(2, "0")}:00`;
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return `${h12} ${h < 12 ? "AM" : "PM"}`;
}

/**
 * Format a discrete whole hour with full AM/PM (`14:00` in 24h, or `12 AM`, `1 PM` in 12h).
 */
export function formatHourClockAmPm(hour: number, use24Hour: boolean): string {
  return formatHourClock(hour, use24Hour);
}

/**
 * Format an exact hour & minute (`14:05` in 24h, or `2:05 PM` in 12h).
 */
export function formatClockTime(hour: number, minute: number, use24Hour: boolean): string {
  const h = ((Math.trunc(hour) % 24) + 24) % 24;
  const m = Math.max(0, Math.min(59, Math.trunc(minute)));
  const mm = String(m).padStart(2, "0");
  if (use24Hour) return `${String(h).padStart(2, "0")}:${mm}`;
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return `${h12}:${mm} ${h < 12 ? "AM" : "PM"}`;
}

/**
 * Format an exact hour & minute with full AM/PM (`14:05` in 24h, or `2:05 PM` in 12h).
 */
export function formatClockTimeAmPm(hour: number, minute: number, use24Hour: boolean): string {
  return formatClockTime(hour, minute, use24Hour);
}

/**
 * Format duration in seconds into a readable label (e.g. "4m 12s" or "45s") for median travel times.
 */
export function formatDurationSeconds(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds <= 0) return "0s";
  if (seconds < 60) return `${Math.round(seconds)}s`;
  const mins = Math.floor(seconds / 60);
  const secs = Math.round(seconds % 60);
  if (mins < 60) return secs > 0 ? `${mins}m ${secs}s` : `${mins}m`;
  const hrs = Math.floor(mins / 60);
  const remMins = mins % 60;
  return `${hrs}h ${remMins}m`;
}

/**
 * Great-circle (Haversine) distance in meters between two WGS-84 coordinates.
 */
export function haversineDistanceMeters(
  lat1: number,
  lon1: number,
  lat2: number,
  lon2: number
): number {
  const R = 6_371_000;
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

/**
 * Format meters cleanly ("240 m" or "1.24 km").
 */
export function formatDistanceMeters(meters: number): string {
  if (!Number.isFinite(meters) || meters <= 0) return "0 m";
  if (meters < 1000) return `${Math.round(meters)} m`;
  return `${(meters / 1000).toFixed(2)} km`;
}

/**
 * Compute & format effective travel speed in km/h from distance (m) and median time (s).
 */
export function formatSpeedKmh(distanceMeters: number, seconds: number): string | null {
  if (!Number.isFinite(distanceMeters) || !Number.isFinite(seconds) || distanceMeters <= 0 || seconds <= 0) {
    return null;
  }
  const kmh = (distanceMeters / seconds) * 3.6;
  return `${kmh < 10 ? kmh.toFixed(1) : Math.round(kmh)} km/h`;
}
