import type { CrowdingAttendanceInput } from "@backend/models/CrowdingAttendance";
import type { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import urls from "@backend/routes/urls.json";
import {
  addDays,
  convertToReadableTime,
  createEmptyHourlyData,
  extractDateFromTimestamp,
  extractHourFromTimestamp,
  fetchJsonWithRetry,
  formatItalianDay,
  runWithConcurrency,
  todayIsoDate,
} from "@backend/utils/utils";

export interface FetchCrowdingAttendanceOptions {
  /** "incremental" fetches recent live data (Worker Cron); "full" backfills 2021..present (CLI). */
  mode?: "incremental" | "full";
  /** Optional start date override (YYYY-MM-DD) for incremental mode. */
  sinceDate?: string;
  concurrency?: number;
  logger?: (msg: string) => void;
}

export interface FetchCrowdingAttendanceResult {
  upsertedRows: number;
  changedRows: number;
  crowdingRecordsProcessed: number;
  attendanceRecordsProcessed: number;
  skippedUnknownZones: number;
  elapsedSeconds: number;
}

interface DatasetSpec {
  dataset: string;
  zoneField: string;
  dateField: string;
  dayField?: string;
  valueField: string;
}

interface MonthWindow {
  label: string;
  start: string;
  end: string;
  crowdingSpec?: DatasetSpec;
  attendanceSpec?: DatasetSpec;
}

function buildExportUrl(spec: DatasetSpec, whereClause: string): string {
  const selectParts = [spec.zoneField, spec.dateField, spec.valueField];
  if (spec.dayField) selectParts.push(spec.dayField);
  return (
    `${urls.base_url}/${spec.dataset}/exports/json` +
    `?select=${encodeURIComponent(selectParts.join(","))}` +
    `&where=${encodeURIComponent(whereClause)}`
  );
}

function buildMonthWindowsForYear(
  year: number,
  maxDate: string,
  crowdingSpec?: DatasetSpec,
  attendanceSpec?: DatasetSpec
): MonthWindow[] {
  const windows: MonthWindow[] = [];
  for (let month = 1; month <= 12; month++) {
    const start = `${year}-${String(month).padStart(2, "0")}-01`;
    if (start > maxDate) break;
    const nextYear = month === 12 ? year + 1 : year;
    const nextMonth = month === 12 ? 1 : month + 1;
    const end = `${nextYear}-${String(nextMonth).padStart(2, "0")}-01`;
    windows.push({
      label: `${year}-${String(month).padStart(2, "0")}`,
      start,
      end,
      crowdingSpec,
      attendanceSpec,
    });
  }
  return windows;
}

function aggregateRecords(
  crowdingRows: Record<string, unknown>[],
  crowdingSpec: DatasetSpec | undefined,
  attendanceRows: Record<string, unknown>[],
  attendanceSpec: DatasetSpec | undefined,
  knownZoneIds: Set<string>
): {
  batch: CrowdingAttendanceInput[];
  crowdingCount: number;
  attendanceCount: number;
  skippedZones: Set<string>;
} {
  const map = new Map<string, CrowdingAttendanceInput>();
  const skippedZones = new Set<string>();
  let crowdingCount = 0;
  let attendanceCount = 0;

  const getOrCreate = (date: string, zoneId: string, day?: string): CrowdingAttendanceInput => {
    const key = `${date}|${zoneId}`;
    let entry = map.get(key);
    if (!entry) {
      entry = {
        date,
        day: day || formatItalianDay(date),
        avgCrowding: createEmptyHourlyData(),
        avgAttendance: createEmptyHourlyData(),
        zoneId,
      };
      map.set(key, entry);
    } else if (!entry.day && day) {
      entry.day = day;
    }
    return entry;
  };

  if (crowdingSpec) {
    for (const row of crowdingRows) {
      const zoneId = String(row[crowdingSpec.zoneField] ?? "");
      const rawDate = String(row[crowdingSpec.dateField] ?? "");
      if (!zoneId || !rawDate) continue;
      if (!knownZoneIds.has(zoneId)) {
        skippedZones.add(zoneId);
        continue;
      }

      const date = extractDateFromTimestamp(rawDate);
      const hour = extractHourFromTimestamp(rawDate);
      if (hour < 0 || hour > 23) continue;

      const value = Math.max(0, Math.round(Number(row[crowdingSpec.valueField] ?? 0)));
      const day = crowdingSpec.dayField ? String(row[crowdingSpec.dayField] ?? "") : "";
      const entry = getOrCreate(date, zoneId, day);
      entry.avgCrowding[hour] = Math.max(entry.avgCrowding[hour] ?? 0, value);
      crowdingCount++;
    }
  }

  if (attendanceSpec) {
    for (const row of attendanceRows) {
      const zoneId = String(row[attendanceSpec.zoneField] ?? "");
      const rawDate = String(row[attendanceSpec.dateField] ?? "");
      if (!zoneId || !rawDate) continue;
      if (!knownZoneIds.has(zoneId)) {
        skippedZones.add(zoneId);
        continue;
      }

      const date = extractDateFromTimestamp(rawDate);
      const hour = extractHourFromTimestamp(rawDate);
      if (hour < 0 || hour > 23) continue;

      const value = Math.max(0, Math.round(Number(row[attendanceSpec.valueField] ?? 0)));
      const day = attendanceSpec.dayField ? String(row[attendanceSpec.dayField] ?? "") : "";
      const entry = getOrCreate(date, zoneId, day);
      entry.avgAttendance[hour] = Math.max(entry.avgAttendance[hour] ?? 0, value);
      attendanceCount++;
    }
  }

  return {
    batch: Array.from(map.values()),
    crowdingCount,
    attendanceCount,
    skippedZones,
  };
}

/**
 * Translated & optimized from legacy/src/backend/integrations/crowding_attendance.php
 * Uses Bologna OpenData's `/exports/json` endpoint + bounded parallel downloads.
 */
export async function fetchCrowdingAttendance(
  db: DatabaseHelper,
  options: FetchCrowdingAttendanceOptions = {}
): Promise<FetchCrowdingAttendanceResult> {
  const startMs = Date.now();
  const mode = options.mode ?? "incremental";
  const concurrency = options.concurrency ?? 6;
  const log = options.logger ?? console.log;

  log(`Fetching crowding & attendance (mode=${mode})...`);

  const knownZoneIds = new Set(await db.getAllZoneIds());
  let upsertedRows = 0;
  let changedRows = 0;
  let crowdingRecordsProcessed = 0;
  let attendanceRecordsProcessed = 0;
  const allSkippedZones = new Set<string>();

  if (mode === "incremental") {
    const lastDate = await db.getLastCrowdingAttendanceDate();
    // Overlap by 1 day so partially published days are cleanly merged via ON CONFLICT MAX(...)
    const startDate =
      options.sinceDate ?? (lastDate ? addDays(lastDate, -1) : `${new Date().getUTCFullYear()}-01-01`);

    const crowdingSpec = urls.live.crowding;
    const attendanceSpec = urls.live.attendance;
    const crowdingWhere = `${crowdingSpec.dateField} >= "${startDate}T00:00:00Z"`;
    const attendanceWhere = `${attendanceSpec.dateField} >= "${startDate}T00:00:00Z"`;

    // Literally 2 parallel HTTP requests total — ideal for Cloudflare Workers Free tier!
    const [crowdingRows, attendanceRows] = await Promise.all([
      fetchJsonWithRetry<Record<string, unknown>[]>(buildExportUrl(crowdingSpec, crowdingWhere)),
      fetchJsonWithRetry<Record<string, unknown>[]>(
        buildExportUrl(attendanceSpec, attendanceWhere)
      ),
    ]);

    const agg = aggregateRecords(
      crowdingRows,
      crowdingSpec,
      attendanceRows,
      attendanceSpec,
      knownZoneIds
    );
    if (agg.batch.length > 0) {
      changedRows += await db.addCrowdingAttendanceBatch(agg.batch);
    }

    upsertedRows += agg.batch.length;
    crowdingRecordsProcessed += agg.crowdingCount;
    attendanceRecordsProcessed += agg.attendanceCount;
    for (const z of agg.skippedZones) allSkippedZones.add(z);
  } else {
    // Full historical backfill (2021..2025 historical + current year live), chunked by month in parallel
    const today = todayIsoDate();
    const currentYear = Number.parseInt(today.slice(0, 4), 10);
    const windows: MonthWindow[] = [];

    const crowdingByYear = new Map(urls.historical.crowding.map((c) => [c.year, c]));
    const attendanceByYear = new Map(urls.historical.attendance.map((a) => [a.year, a]));
    const historicalYears = Array.from(
      new Set([...crowdingByYear.keys(), ...attendanceByYear.keys()])
    ).sort((a, b) => a - b);

    for (const year of historicalYears) {
      windows.push(
        ...buildMonthWindowsForYear(
          year,
          today,
          crowdingByYear.get(year),
          attendanceByYear.get(year)
        )
      );
    }

    // Current live year(s) from after the last historical year up to currentYear
    const firstLiveYear = (historicalYears[historicalYears.length - 1] ?? 2025) + 1;
    for (let year = firstLiveYear; year <= currentYear; year++) {
      windows.push(
        ...buildMonthWindowsForYear(year, today, urls.live.crowding, urls.live.attendance)
      );
    }

    log(`Downloading ${windows.length} monthly windows (concurrency=${concurrency})...`);

    let completed = 0;
    await runWithConcurrency(windows, concurrency, async (win) => {
      const [crowdingRows, attendanceRows] = await Promise.all([
        win.crowdingSpec
          ? fetchJsonWithRetry<Record<string, unknown>[]>(
              buildExportUrl(
                win.crowdingSpec,
                `${win.crowdingSpec.dateField} >= "${win.start}T00:00:00Z" and ${win.crowdingSpec.dateField} < "${win.end}T00:00:00Z"`
              )
            )
          : Promise.resolve([]),
        win.attendanceSpec
          ? fetchJsonWithRetry<Record<string, unknown>[]>(
              buildExportUrl(
                win.attendanceSpec,
                `${win.attendanceSpec.dateField} >= "${win.start}T00:00:00Z" and ${win.attendanceSpec.dateField} < "${win.end}T00:00:00Z"`
              )
            )
          : Promise.resolve([]),
      ]);

      const agg = aggregateRecords(
        crowdingRows,
        win.crowdingSpec,
        attendanceRows,
        win.attendanceSpec,
        knownZoneIds
      );

      if (agg.batch.length > 0) {
        await db.addCrowdingAttendanceBatch(agg.batch);
      }

      upsertedRows += agg.batch.length;
      crowdingRecordsProcessed += agg.crowdingCount;
      attendanceRecordsProcessed += agg.attendanceCount;
      for (const z of agg.skippedZones) allSkippedZones.add(z);

      completed++;
      log(
        `  [${completed}/${windows.length}] ${win.label}: ` +
          `${agg.batch.length} daily rows (crowding=${agg.crowdingCount}, attendance=${agg.attendanceCount})`
      );
    });
  }

  const elapsedSeconds = (Date.now() - startMs) / 1000;
  if (allSkippedZones.size > 0) {
    log(`Warning: skipped unknown zone_ids in crowding/attendance: ${Array.from(allSkippedZones).join(", ")}`);
  }
  log(
    `Crowding & Attendance sync complete: ${upsertedRows} daily rows ` +
      `(crowding=${crowdingRecordsProcessed}, attendance=${attendanceRecordsProcessed}) ` +
      `in ${convertToReadableTime(elapsedSeconds)}`
  );

  return {
    upsertedRows,
    changedRows,
    crowdingRecordsProcessed,
    attendanceRecordsProcessed,
    skippedUnknownZones: allSkippedZones.size,
    elapsedSeconds,
  };
}
