import { existsSync, mkdirSync, rmSync, statSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { DatabaseSync } from "node:sqlite";
import { fetchAreas } from "@backend/integrations/areas_coordinates";
import { fetchCrowdingAttendance } from "@backend/integrations/crowding_attendance";
import { fetchMovements } from "@backend/integrations/movements";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import {
  findWranglerLocalD1Path,
  NodeSqliteAdapter,
} from "@backend/utils/NodeSqliteAdapter";
import { convertToReadableTime } from "@backend/utils/utils";

/**
 * Local Node.js CLI updater (translated from legacy/src/backend/controllers/updater.php).
 *
 * Usage:
 *   npm run sync            -> Full historical backfill (2021..present) into Wrangler's local D1 SQLite
 *   npm run sync:recent     -> Fast live-only sync (current year / incremental)
 *   npm run sync:dump       -> Export local SQLite into daily <=40k-row .sql files (<=80k D1 writes/day)
 *
 * Optional flags:
 *   --concurrency=8         -> Number of parallel HTTP downloads (default: 6)
 *   --db=/path/to/file.db   -> Custom SQLite file path (defaults to Wrangler's local D1 file)
 *   --since=YYYY-MM-DD      -> Override start date in --recent mode
 */

/**
 * Max SQL rows per daily D1 Free-tier upload batch.
 * Each table row + its 1 UNIQUE index + SQLite AUTOINCREMENT `sqlite_sequence` update = 3 D1 rows written.
 * 28,000 rows => ~84,000 D1 writes/day (safely under the 100,000/day Free tier limit,
 * leaving ~16,000 writes/day of headroom for the daily cron and overhead).
 */
const MAX_ROWS_PER_DAY = 28_000;

export interface DumpDayManifestEntry {
  day: number;
  file: string;
  rows: number;
  estimatedD1Writes: number;
  summary: string;
}

export interface DumpManifest {
  generatedAt: string;
  maxRowsPerDay: number;
  totalRows: number;
  totalEstimatedD1Writes: number;
  days: DumpDayManifestEntry[];
}

function parseArgs(argv: string[]) {
  const args = new Set(argv);
  const getValue = (prefix: string): string | undefined => {
    const found = argv.find((a) => a.startsWith(prefix));
    return found ? found.slice(prefix.length) : undefined;
  };

  return {
    recent: args.has("--recent"),
    dumpSql: args.has("--dump-sql"),
    concurrency: Number.parseInt(getValue("--concurrency=") ?? "6", 10) || 6,
    customDbPath: getValue("--db="),
    sinceDate: getValue("--since="),
  };
}

function sqlEscape(value: unknown): string {
  if (value === null || value === undefined) return "NULL";
  if (typeof value === "number") return Number.isFinite(value) ? String(value) : "0";
  return `'${String(value).replace(/'/g, "''")}'`;
}

function buildInsertLines(tableName: string, rows: Record<string, unknown>[]): string[] {
  if (rows.length === 0) return [];
  const cols = Object.keys(rows[0]!).filter(
    (c) => c !== "coordinate_id" && c !== "crowding_attendance_id" && c !== "movement_id"
  );
  const colList = cols.map((c) => (c === "order" ? '"order"' : c)).join(", ");

  return rows.map((row) => {
    const vals = cols.map((c) => sqlEscape(row[c])).join(", ");
    return `INSERT OR REPLACE INTO ${tableName} (${colList}) VALUES (${vals});`;
  });
}

/**
 * Dump local SQLite tables into daily SQL files (`day-01.sql`, `day-02.sql`, ...)
 * ordered newest-first (areas + coordinates + 2026 on Day 1, then 2025 -> 2021)
 * so the live site works with current data immediately after Day 1 while staying
 * strictly below Cloudflare D1 Free tier's 100,000 rows-written/day limit.
 */
function exportDailySqlDumps(dbPath: string, outDir: string): void {
  if (existsSync(outDir)) {
    rmSync(outDir, { recursive: true, force: true });
  }
  mkdirSync(outDir, { recursive: true });

  const rawDb = new DatabaseSync(dbPath, { readOnly: true });

  // Collect ordered sections: areas & coordinates first (required for FKs),
  // then newest year -> oldest year interleaving crowding_attendance + movements per year.
  const sections: { label: string; table: string; writesPerRow: number; rows: Record<string, unknown>[] }[] = [];

  const areaRows = rawDb.prepare("SELECT * FROM areas ORDER BY zone_id").all() as Record<string, unknown>[];
  sections.push({ label: "areas", table: "areas", writesPerRow: 1, rows: areaRows });

  const coordRows = rawDb
    .prepare('SELECT * FROM coordinates ORDER BY zone_id, "order"')
    .all() as Record<string, unknown>[];
  sections.push({ label: "coordinates", table: "coordinates", writesPerRow: 3, rows: coordRows });

  const yearRows = rawDb
    .prepare(
      `SELECT DISTINCT substr(date, 1, 4) AS year FROM crowding_attendance
       UNION
       SELECT DISTINCT substr(date, 1, 4) AS year FROM movements
       ORDER BY year DESC`
    )
    .all() as { year: string }[];

  for (const { year } of yearRows) {
    const caRows = rawDb
      .prepare("SELECT * FROM crowding_attendance WHERE date LIKE ? ORDER BY date DESC, zone_id")
      .all(`${year}-%`) as Record<string, unknown>[];
    if (caRows.length > 0) {
      sections.push({
        label: `crowding_attendance (${year})`,
        table: "crowding_attendance",
        writesPerRow: 3,
        rows: caRows,
      });
    }

    const movRows = rawDb
      .prepare("SELECT * FROM movements WHERE date LIKE ? ORDER BY date DESC, zone_id_from, zone_id_to")
      .all(`${year}-%`) as Record<string, unknown>[];
    if (movRows.length > 0) {
      sections.push({
        label: `movements (${year})`,
        table: "movements",
        writesPerRow: 3,
        rows: movRows,
      });
    }
  }

  rawDb.close();

  // Pack sections into daily buckets capped at MAX_ROWS_PER_DAY rows (~80k D1 writes)
  const days: DumpDayManifestEntry[] = [];
  let currentDay = 1;
  let currentLines: string[] = [];
  let currentRows = 0;
  let currentWrites = 0;
  let currentParts: string[] = [];

  const flushDay = () => {
    if (currentRows === 0) return;
    const file = `day-${String(currentDay).padStart(2, "0")}.sql`;
    const outPath = resolve(outDir, file);
    writeFileSync(outPath, currentLines.join("\n") + "\n", "utf8");
    const entry: DumpDayManifestEntry = {
      day: currentDay,
      file,
      rows: currentRows,
      estimatedD1Writes: currentWrites,
      summary: currentParts.join(" + "),
    };
    days.push(entry);
    console.log(
      `  ${file}: ${entry.rows.toLocaleString()} rows (~${entry.estimatedD1Writes.toLocaleString()} D1 writes) — ${entry.summary}`
    );
    currentDay++;
    currentLines = [];
    currentRows = 0;
    currentWrites = 0;
    currentParts = [];
  };

  console.log(`Generating daily D1 upload files (max ${MAX_ROWS_PER_DAY.toLocaleString()} rows/day, <= 80k D1 writes/day)...\n`);

  for (const section of sections) {
    let offset = 0;
    while (offset < section.rows.length) {
      const remainingCapacity = MAX_ROWS_PER_DAY - currentRows;
      if (remainingCapacity <= 0) {
        flushDay();
        continue;
      }

      const slice = section.rows.slice(offset, offset + remainingCapacity);
      currentLines.push(...buildInsertLines(section.table, slice));
      currentRows += slice.length;
      currentWrites += slice.length * section.writesPerRow;
      currentParts.push(`${section.label}: ${slice.length.toLocaleString()}`);
      offset += slice.length;

      if (currentRows >= MAX_ROWS_PER_DAY) {
        flushDay();
      }
    }
  }
  flushDay();

  const manifest: DumpManifest = {
    generatedAt: new Date().toISOString(),
    maxRowsPerDay: MAX_ROWS_PER_DAY,
    totalRows: days.reduce((acc, d) => acc + d.rows, 0),
    totalEstimatedD1Writes: days.reduce((acc, d) => acc + d.estimatedD1Writes, 0),
    days,
  };
  writeFileSync(resolve(outDir, "manifest.json"), JSON.stringify(manifest, null, 2) + "\n", "utf8");

  console.log(
    `\nExported ${days.length} daily upload files to ${outDir}\n` +
      `Total rows: ${manifest.totalRows.toLocaleString()} (~${manifest.totalEstimatedD1Writes.toLocaleString()} D1 writes across ${days.length} days).`
  );
  console.log(`\nRun 'npm run d1:status' to view the schedule, and 'npm run d1:upload' once per day!`);
}

async function main() {
  const totalStart = Date.now();
  const opts = parseArgs(process.argv.slice(2));
  const schemaPath = resolve(process.cwd(), "src/backend/config/schema.sql");

  const dbPath = opts.customDbPath ?? findWranglerLocalD1Path();
  if (!dbPath) {
    console.error(
      "Could not find Wrangler's local D1 SQLite database.\n" +
        "Please initialize it first by running:\n\n  npm run db:init:local\n"
    );
    process.exit(1);
  }

  if (opts.dumpSql) {
    exportDailySqlDumps(dbPath, resolve(process.cwd(), "data/dumps"));
    return;
  }

  console.log(`Using local SQLite database: ${dbPath}`);
  const adapter = new NodeSqliteAdapter(dbPath);
  if (existsSync(schemaPath)) {
    adapter.execSqlFile(schemaPath);
  }
  const db = new DatabaseHelper(adapter);

  try {
    const mode = opts.recent ? "incremental" : "full";
    console.log(`Starting BolognaWiFiMap sync (mode=${mode}, concurrency=${opts.concurrency})...\n`);

    await fetchAreas(db, {
      includeHistorical: mode === "full",
      concurrency: opts.concurrency,
    });
    console.log();

    await fetchCrowdingAttendance(db, {
      mode,
      sinceDate: opts.sinceDate,
      concurrency: opts.concurrency,
    });
    console.log();

    await fetchMovements(db, {
      mode,
      sinceDate: opts.sinceDate,
      concurrency: opts.concurrency,
    });
    console.log();

    const [counts, ranges] = await Promise.all([db.getRowCounts(), db.getDateRanges()]);
    adapter.close();

    const sizeBytes = statSync(dbPath).size;
    const sizeMb = (sizeBytes / (1024 * 1024)).toFixed(2);
    const totalElapsed = (Date.now() - totalStart) / 1000;

    console.log("========== SYNC SUMMARY ==========");
    console.log(`Total elapsed:        ${convertToReadableTime(totalElapsed)}`);
    console.log(`SQLite file size:     ${sizeMb} MB (${sizeBytes.toLocaleString()} bytes)`);
    console.log(`Cloudflare D1 Free:   ${((sizeBytes / (5 * 1024 ** 3)) * 100).toFixed(2)}% of 5 GB limit`);
    console.log(`Rows - areas:         ${counts.areas.toLocaleString()}`);
    console.log(`Rows - coordinates:   ${counts.coordinates.toLocaleString()}`);
    console.log(
      `Rows - crowding/att:  ${counts.crowding_attendance.toLocaleString()} ` +
        `(${ranges.crowding_attendance.min_date ?? "n/a"} .. ${ranges.crowding_attendance.max_date ?? "n/a"})`
    );
    console.log(
      `Rows - movements:     ${counts.movements.toLocaleString()} ` +
        `(${ranges.movements.min_date ?? "n/a"} .. ${ranges.movements.max_date ?? "n/a"})`
    );
    console.log("==================================");
  } catch (error) {
    adapter.close();
    console.error("Sync failed:", error);
    process.exit(1);
  }
}

main();
