import type { MovementInput } from "@backend/models/Movements";
import type { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import urls from "@backend/routes/urls.json";
import {
  addDays,
  convertToReadableTime,
  createEmptyHourlyData,
  extractDateFromTimestamp,
  fetchJsonWithRetry,
  formatItalianDay,
  runWithConcurrency,
  todayIsoDate,
} from "@backend/utils/utils";

export interface FetchMovementsOptions {
  /** "incremental" fetches recent live data (Worker Cron); "full" backfills 2021..present (CLI). */
  mode?: "incremental" | "full";
  /** Optional start date override (YYYY-MM-DD) for incremental mode. */
  sinceDate?: string;
  concurrency?: number;
  logger?: (msg: string) => void;
}

export interface FetchMovementsResult {
  upsertedRows: number;
  changedRows: number;
  recordsProcessed: number;
  skippedUnknownZones: number;
  elapsedSeconds: number;
}

interface MovementDatasetSpec {
  dataset: string;
  dateField: string;
  hourField: string;
  dayField: string;
  percentileField: string;
  totalField: string;
  fromField: string;
  toField: string;
}

interface MovementWindow {
  label: string;
  start: string;
  end: string;
  spec: MovementDatasetSpec;
}

function buildExportUrl(spec: MovementDatasetSpec, whereClause: string): string {
  const selectFields = [
    spec.dateField,
    spec.hourField,
    spec.dayField,
    spec.percentileField,
    spec.totalField,
    spec.fromField,
    spec.toField,
  ].join(",");

  return (
    `${urls.base_url}/${spec.dataset}/exports/json` +
    `?select=${encodeURIComponent(selectFields)}` +
    `&where=${encodeURIComponent(whereClause)}`
  );
}

function aggregateMovements(
  rows: Record<string, unknown>[],
  spec: MovementDatasetSpec,
  knownZoneIds: Set<string>
): {
  batch: MovementInput[];
  processedCount: number;
  skippedZones: Set<string>;
} {
  const map = new Map<string, MovementInput>();
  const skippedZones = new Set<string>();
  let processedCount = 0;

  for (const row of rows) {
    const zoneIdFrom = String(row[spec.fromField] ?? "");
    const zoneIdTo = String(row[spec.toField] ?? "");
    const rawDate = String(row[spec.dateField] ?? "");
    if (!zoneIdFrom || !zoneIdTo || !rawDate) continue;

    if (!knownZoneIds.has(zoneIdFrom)) {
      skippedZones.add(zoneIdFrom);
      continue;
    }
    if (!knownZoneIds.has(zoneIdTo)) {
      skippedZones.add(zoneIdTo);
      continue;
    }

    const date = extractDateFromTimestamp(rawDate);
    const hour = Number.parseInt(String(row[spec.hourField] ?? "-1"), 10);
    if (Number.isNaN(hour) || hour < 0 || hour > 23) continue;

    const day = String(row[spec.dayField] ?? "") || formatItalianDay(date);
    const percentile = Math.max(0, Math.round(Number(row[spec.percentileField] ?? 0)));
    const total = Math.max(0, Math.round(Number(row[spec.totalField] ?? 0)));

    const key = `${date}|${zoneIdFrom}|${zoneIdTo}`;
    let entry = map.get(key);
    if (!entry) {
      entry = {
        date,
        day,
        fiftiethPercentile: createEmptyHourlyData(),
        totPass: createEmptyHourlyData(),
        zoneIdFrom,
        zoneIdTo,
      };
      map.set(key, entry);
    }

    entry.fiftiethPercentile[hour] = Math.max(entry.fiftiethPercentile[hour] ?? 0, percentile);
    entry.totPass[hour] = Math.max(entry.totPass[hour] ?? 0, total);
    processedCount++;
  }

  return {
    batch: Array.from(map.values()),
    processedCount,
    skippedZones,
  };
}

function generateMonthlyWindows(
  startYear: number,
  startMonth: number,
  endYear: number,
  endMonth: number,
  maxDate: string,
  spec: MovementDatasetSpec
): MovementWindow[] {
  const windows: MovementWindow[] = [];
  let y = startYear;
  let m = startMonth;

  while (y < endYear || (y === endYear && m <= endMonth)) {
    const start = `${y}-${String(m).padStart(2, "0")}-01`;
    if (start > maxDate) break;
    const nextY = m === 12 ? y + 1 : y;
    const nextM = m === 12 ? 1 : m + 1;
    const end = `${nextY}-${String(nextM).padStart(2, "0")}-01`;
    windows.push({
      label: `${y}-${String(m).padStart(2, "0")}`,
      start,
      end,
      spec,
    });
    y = nextY;
    m = nextM;
  }

  return windows;
}

/**
 * Translated & optimized from legacy/src/backend/integrations/movements.php
 * Uses Bologna OpenData's `/exports/json` endpoint + bounded parallel downloads.
 */
export async function fetchMovements(
  db: DatabaseHelper,
  options: FetchMovementsOptions = {}
): Promise<FetchMovementsResult> {
  const startMs = Date.now();
  const mode = options.mode ?? "incremental";
  const concurrency = options.concurrency ?? 6;
  const log = options.logger ?? console.log;

  log(`Fetching movements (mode=${mode})...`);

  const knownZoneIds = new Set(await db.getAllZoneIds());
  let upsertedRows = 0;
  let changedRows = 0;
  let recordsProcessed = 0;
  const allSkippedZones = new Set<string>();

  if (mode === "incremental") {
    const lastDate = await db.getLastMovementsDate();
    const startDate =
      options.sinceDate ?? (lastDate ? addDays(lastDate, -1) : `${new Date().getUTCFullYear()}-01-01`);

    const spec = urls.live.movements;
    const whereClause = `${spec.dateField} >= "${startDate}"`;

    // Literally 1 HTTP request for daily cron!
    const rows = await fetchJsonWithRetry<Record<string, unknown>[]>(
      buildExportUrl(spec, whereClause)
    );
    const agg = aggregateMovements(rows, spec, knownZoneIds);

    if (agg.batch.length > 0) {
      changedRows += await db.addMovementsBatch(agg.batch);
    }

    upsertedRows += agg.batch.length;
    recordsProcessed += agg.processedCount;
    for (const z of agg.skippedZones) allSkippedZones.add(z);
  } else {
    // Full historical backfill (2021-04..2025-12 historical + 2026..present live)
    const today = todayIsoDate();
    const currentYear = Number.parseInt(today.slice(0, 4), 10);
    const currentMonth = Number.parseInt(today.slice(5, 7), 10);
    const historicalSpec = urls.historical.movements[0]!;
    const liveSpec = urls.live.movements;

    const windows: MovementWindow[] = [
      ...generateMonthlyWindows(2021, 4, 2025, 12, today, historicalSpec),
      ...generateMonthlyWindows(2026, 1, currentYear, currentMonth, today, liveSpec),
    ];

    log(`Downloading ${windows.length} monthly movement windows (concurrency=${concurrency})...`);

    let completed = 0;
    await runWithConcurrency(windows, concurrency, async (win) => {
      const whereClause = `${win.spec.dateField} >= "${win.start}" and ${win.spec.dateField} < "${win.end}"`;
      const rows = await fetchJsonWithRetry<Record<string, unknown>[]>(
        buildExportUrl(win.spec, whereClause)
      );
      const agg = aggregateMovements(rows, win.spec, knownZoneIds);

      if (agg.batch.length > 0) {
        await db.addMovementsBatch(agg.batch);
      }

      upsertedRows += agg.batch.length;
      recordsProcessed += agg.processedCount;
      for (const z of agg.skippedZones) allSkippedZones.add(z);

      completed++;
      log(
        `  [${completed}/${windows.length}] ${win.label}: ` +
          `${agg.batch.length} daily OD rows (hourly records=${agg.processedCount})`
      );
    });
  }

  const elapsedSeconds = (Date.now() - startMs) / 1000;
  if (allSkippedZones.size > 0) {
    log(`Warning: skipped unknown zone_ids in movements: ${Array.from(allSkippedZones).join(", ")}`);
  }
  log(
    `Movements sync complete: ${upsertedRows} daily OD rows ` +
      `(hourly records=${recordsProcessed}) in ${convertToReadableTime(elapsedSeconds)}`
  );

  return {
    upsertedRows,
    changedRows,
    recordsProcessed,
    skippedUnknownZones: allSkippedZones.size,
    elapsedSeconds,
  };
}
