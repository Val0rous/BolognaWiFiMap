import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { resolve } from "node:path";
import { DatabaseSync } from "node:sqlite";
import { fetchAreas } from "@backend/integrations/areas_coordinates";
import { fetchCrowdingAttendance } from "@backend/integrations/crowding_attendance";
import { fetchMovements } from "@backend/integrations/movements";
import { METADATA_R2_CACHE_CONTROL, metadataR2Key } from "@backend/models/StaticSnapshots";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import { NodeSqliteAdapter } from "@backend/utils/NodeSqliteAdapter";

/**
 * Automated single-day remote D1 backfill step (designed for GitHub Actions nightly cron
 * at 01:15 UTC, right after Cloudflare's 00:00 UTC D1 Free-tier write quota reset).
 *
 * How it stays safely under 100,000 D1 row writes/day:
 *   1. Inspects remote D1 for which dates are already loaded.
 *   2. Fast-exits in ~2s once historical backfill (2021..present) is complete!
 *   3. Otherwise stages OpenData into a temporary SQLite DB, selects ONLY dates missing
 *      in remote D1 (newest-first), caps the batch at 28,000 rows (~84,000 D1 writes),
 *      and executes it against remote D1 via `wrangler d1 execute --remote`.
 *
 * Usage:
 *   npm run d1:backfill-step              -> Run one <=28,000-row upload step to remote D1
 *   npm run d1:backfill-step -- --dry-run -> Inspect what would be uploaded without writing
 */

const DB_NAME = "bologna-wifi-map-db";
const STATS_BUCKET_NAME = "bologna-stats";
const MAX_ROWS_PER_RUN = 28_000;
const WRITES_PER_ROW = 3; // table row + UNIQUE index + sqlite_sequence (AUTOINCREMENT)

interface WranglerD1JsonResult<T> {
  results?: T[];
  success?: boolean;
}

function queryRemoteD1<T>(sql: string): T[] {
  const out = execFileSync(
    "npx",
    ["wrangler", "d1", "execute", DB_NAME, "--remote", "--json", "--command", sql],
    { encoding: "utf-8", maxBuffer: 32 * 1024 * 1024 }
  );
  const parsed = JSON.parse(out) as WranglerD1JsonResult<T>[];
  return parsed[0]?.results ?? [];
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
    return `INSERT OR IGNORE INTO ${tableName} (${colList}) VALUES (${vals});`;
  });
}

async function main() {
  const dryRun = process.argv.includes("--dry-run") || process.env.DRY_RUN === "true";
  const startedAt = Date.now();

  console.log(`Checking remote D1 (${DB_NAME}) backfill progress...`);

  const caByDate = queryRemoteD1<{ date: string; cnt: number }>(
    "SELECT date, COUNT(*) AS cnt FROM crowding_attendance GROUP BY date ORDER BY date"
  );
  const movByDate = queryRemoteD1<{ date: string; cnt: number }>(
    "SELECT date, COUNT(*) AS cnt FROM movements GROUP BY date ORDER BY date"
  );
  const [areaCountRow] = queryRemoteD1<{ count: number }>(
    "SELECT COUNT(*) AS count FROM areas"
  );

  const remoteCaCounts = new Map(caByDate.map((r) => [r.date, Number(r.cnt)]));
  const remoteMovCounts = new Map(movByDate.map((r) => [r.date, Number(r.cnt)]));

  const remoteCaCount = caByDate.reduce((sum, r) => sum + Number(r.cnt), 0);
  const remoteMovCount = movByDate.reduce((sum, r) => sum + Number(r.cnt), 0);
  const remoteAreaCount = Number(areaCountRow?.count ?? 0);
  const remoteCaMinDate = caByDate[0]?.date ?? null;
  const remoteMovMinDate = movByDate[0]?.date ?? null;

  console.log(
    `Remote D1 state: areas=${remoteAreaCount}, crowding_attendance=${remoteCaCount} (min=${remoteCaMinDate ?? "none"}), movements=${remoteMovCount} (min=${remoteMovMinDate ?? "none"})`
  );
  console.log(
    `Remote dates loaded: crowding_attendance=${remoteCaCounts.size} days, movements=${remoteMovCounts.size} days`
  );

  // Fast exit once historical backfill back to 2021 is already complete
  if (
    remoteAreaCount >= 75 &&
    remoteCaCount >= 155_000 &&
    remoteMovCount >= 175_000 &&
    remoteCaMinDate &&
    remoteCaMinDate <= "2021-01-05" &&
    remoteMovMinDate &&
    remoteMovMinDate <= "2021-04-05"
  ) {
    console.log("Historical backfill (2021–present) is already complete! Nothing to do.");
    return;
  }

  // Stage full Bologna OpenData into a temporary local SQLite file
  const stageDbPath = resolve(tmpdir(), `bologna-backfill-${Date.now()}.sqlite`);
  const sqlFilePath = resolve(tmpdir(), `bologna-backfill-batch-${Date.now()}.sql`);
  const metadataFilePath = resolve(tmpdir(), `bologna-backfill-metadata-${Date.now()}.json`);

  try {
    const schemaSql = readFileSync(resolve(process.cwd(), "src/backend/config/schema.sql"), "utf-8");
    const initDb = new DatabaseSync(stageDbPath);
    initDb.exec(schemaSql);
    initDb.close();

    const adapter = new NodeSqliteAdapter(stageDbPath);
    const db = new DatabaseHelper(adapter);

    console.log("Fetching Bologna OpenData into temporary staging SQLite...");
    await fetchAreas(db, { includeHistorical: true, logger: (m) => console.log(`[areas] ${m}`) });
    await Promise.all([
      fetchCrowdingAttendance(db, {
        mode: "full",
        concurrency: 6,
        logger: (m) => console.log(`[ca] ${m}`),
      }),
      fetchMovements(db, {
        mode: "full",
        concurrency: 6,
        logger: (m) => console.log(`[mov] ${m}`),
      }),
    ]);
    adapter.close();

    // Select missing rows newest-first, capped strictly at MAX_ROWS_PER_RUN
    const stageDb = new DatabaseSync(stageDbPath, { readOnly: true });
    const lines: string[] = [];
    let totalRows = 0;

    // Ensure areas & coordinates exist if remote DB is empty
    if (remoteAreaCount < 81) {
      const areaRows = stageDb
        .prepare("SELECT * FROM areas ORDER BY zone_id")
        .all() as Record<string, unknown>[];
      const coordRows = stageDb
        .prepare('SELECT * FROM coordinates ORDER BY zone_id, "order"')
        .all() as Record<string, unknown>[];
      lines.push(...buildInsertLines("areas", areaRows));
      lines.push(...buildInsertLines("coordinates", coordRows));
      totalRows += areaRows.length + coordRows.length;
    }

    const stageYears = (
      stageDb
        .prepare(
          `SELECT DISTINCT substr(date, 1, 4) AS year FROM crowding_attendance
           UNION
           SELECT DISTINCT substr(date, 1, 4) AS year FROM movements
           ORDER BY year DESC`
        )
        .all() as { year: string }[]
    ).map((r) => r.year);

    let addedCa = 0;
    let addedMov = 0;
    let budgetFull = false;

    const groupByDate = (rows: Record<string, unknown>[]): [string, Record<string, unknown>[]][] => {
      const grouped = new Map<string, Record<string, unknown>[]>();
      for (const r of rows) {
        const d = String(r.date);
        const list = grouped.get(d);
        if (list) list.push(r);
        else grouped.set(d, [r]);
      }
      return Array.from(grouped.entries());
    };

    for (const year of stageYears) {
      if (budgetFull) break;

      const caAll = stageDb
        .prepare("SELECT * FROM crowding_attendance WHERE date LIKE ? ORDER BY date DESC, zone_id")
        .all(`${year}-%`) as Record<string, unknown>[];

      for (const [day, dayRows] of groupByDate(caAll)) {
        // Skip days already 100% present; automatically self-heal any partial boundary day!
        if ((remoteCaCounts.get(day) ?? 0) >= dayRows.length) continue;
        if (totalRows > 0 && totalRows + dayRows.length > MAX_ROWS_PER_RUN) {
          budgetFull = true;
          break;
        }
        lines.push(...buildInsertLines("crowding_attendance", dayRows));
        totalRows += dayRows.length;
        addedCa += dayRows.length;
      }

      if (budgetFull) break;

      const movAll = stageDb
        .prepare(
          "SELECT * FROM movements WHERE date LIKE ? ORDER BY date DESC, zone_id_from, zone_id_to"
        )
        .all(`${year}-%`) as Record<string, unknown>[];

      for (const [day, dayRows] of groupByDate(movAll)) {
        // Skip days already 100% present; automatically self-heal any partial boundary day!
        if ((remoteMovCounts.get(day) ?? 0) >= dayRows.length) continue;
        if (totalRows > 0 && totalRows + dayRows.length > MAX_ROWS_PER_RUN) {
          budgetFull = true;
          break;
        }
        lines.push(...buildInsertLines("movements", dayRows));
        totalRows += dayRows.length;
        addedMov += dayRows.length;
      }
    }

    stageDb.close();

    if (totalRows === 0) {
      console.log("0 missing rows found! Remote D1 is completely up to date.");
      return;
    }

    const estimatedWrites = totalRows * WRITES_PER_ROW;
    console.log(
      `Prepared batch: ${totalRows.toLocaleString()} rows (+${addedCa.toLocaleString()} crowding_attendance, +${addedMov.toLocaleString()} movements; ~${estimatedWrites.toLocaleString()} D1 writes)`
    );

    if (dryRun) {
      console.log("[dry-run] Skipping remote D1 execute.");
      return;
    }

    writeFileSync(sqlFilePath, `${lines.join("\n")}\n`, "utf-8");
    console.log(`Executing batch against remote D1 (${DB_NAME})...`);
    execFileSync(
      "npx",
      ["wrangler", "d1", "execute", DB_NAME, "--remote", "--yes", `--file=${sqlFilePath}`],
      { stdio: "inherit" }
    );

    // Best-effort refresh of metadata.json in R2 so newly backfilled min_date unlocks immediately
    try {
      const [caRange] = queryRemoteD1<{ min_date: string | null; max_date: string | null }>(
        `SELECT (SELECT MIN(date) FROM crowding_attendance) AS min_date, (SELECT MAX(date) FROM crowding_attendance) AS max_date`
      );
      const [movRange] = queryRemoteD1<{ min_date: string | null; max_date: string | null }>(
        `SELECT (SELECT MIN(date) FROM movements) AS min_date, (SELECT MAX(date) FROM movements) AS max_date`
      );
      const updatedMeta = {
        crowding_attendance: { min_date: caRange?.min_date ?? null, max_date: caRange?.max_date ?? null },
        movements: { min_date: movRange?.min_date ?? null, max_date: movRange?.max_date ?? null },
      };
      if (updatedMeta.crowding_attendance.max_date || updatedMeta.movements.max_date) {
        writeFileSync(metadataFilePath, JSON.stringify(updatedMeta), "utf-8");
        execFileSync(
          "npx",
          [
            "wrangler",
            "r2",
            "object",
            "put",
            `${STATS_BUCKET_NAME}/${metadataR2Key()}`,
            "--file",
            metadataFilePath,
            "--content-type",
            "application/json; charset=utf-8",
            "--cache-control",
            METADATA_R2_CACHE_CONTROL,
            "--remote",
          ],
          { stdio: "inherit" }
        );
        console.log(`Updated ${STATS_BUCKET_NAME}/${metadataR2Key()} in R2.`);
      }
    } catch (r2Err) {
      console.warn(
        "Note: skipped optional R2 metadata.json refresh (next Worker cron will refresh it):",
        r2Err instanceof Error ? r2Err.message : r2Err
      );
    }

    const elapsedSec = ((Date.now() - startedAt) / 1000).toFixed(1);
    console.log(`Daily backfill step finished in ${elapsedSec}s!`);
  } finally {
    if (existsSync(stageDbPath)) rmSync(stageDbPath, { force: true });
    if (existsSync(sqlFilePath)) rmSync(sqlFilePath, { force: true });
    if (existsSync(metadataFilePath)) rmSync(metadataFilePath, { force: true });
  }
}

main().catch((err) => {
  console.error("Backfill step failed:", err);
  process.exit(1);
});
