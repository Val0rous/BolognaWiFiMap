import { execFile } from "node:child_process";
import { existsSync, mkdirSync, rmSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { promisify } from "node:util";
import { gzipSync } from "node:zlib";
import { ALL_YEARLY_SLOTS } from "@backend/models/YearlyStats";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import {
  findWranglerLocalD1Path,
  NodeSqliteAdapter,
} from "@backend/utils/NodeSqliteAdapter";
import type { YearlyStatsSlot } from "@shared/types";

const execFileAsync = promisify(execFile);

/**
 * Generate precompiled yearly rollup JSON files (`data/stats/yearly/{year}/{max,00..23}.json`)
 * from your local Wrangler SQLite DB, and optionally upload all slices in parallel to your
 * private Cloudflare R2 bucket `bologna-stats`.
 *
 * Usage:
 *   npm run stats:build                   -> Generate `data/stats/yearly/YYYY/{max,00..23}.json` locally
 *   npm run stats:upload                  -> Generate + upload all JSON slices to remote R2 `bologna-stats`
 *   npm run stats:upload -- --dry-run     -> Preview wrangler R2 put commands without uploading
 *   npm run stats:upload -- --year=2026   -> Build/upload only a single year
 */

const BUCKET_NAME = "bologna-stats";
const OUT_DIR = resolve(process.cwd(), "data/stats/yearly");
const UPLOAD_CONCURRENCY = 4;

interface UploadJob {
  year: number;
  slot: YearlyStatsSlot;
  filePath: string;
  remoteKey: string;
  cacheControl: string;
}

async function runPool<T>(
  items: T[],
  concurrency: number,
  worker: (item: T, index: number) => Promise<void>
): Promise<void> {
  let nextIdx = 0;
  const runners = Array.from({ length: Math.min(concurrency, items.length) }, async () => {
    while (true) {
      const idx = nextIdx++;
      if (idx >= items.length) break;
      await worker(items[idx]!, idx);
    }
  });
  await Promise.all(runners);
}

async function main() {
  const upload = process.argv.includes("--upload");
  const dryRun = process.argv.includes("--dry-run");
  const customDbArg = process.argv.find((a) => a.startsWith("--db="));
  const yearFilterArg = process.argv.find((a) => a.startsWith("--year="));
  const yearFilter = yearFilterArg ? Number.parseInt(yearFilterArg.slice("--year=".length), 10) : null;

  const dbPath = customDbArg ? customDbArg.slice("--db=".length) : findWranglerLocalD1Path();
  if (!dbPath) {
    console.error(
      "Could not locate Wrangler local D1 SQLite database. Run `npm run db:init:local` and `npm run sync` first."
    );
    process.exit(1);
  }

  const adapter = new NodeSqliteAdapter(dbPath);
  const db = new DatabaseHelper(adapter);

  const yearRows = await adapter.all<{ year: string }>(
    `SELECT DISTINCT substr(date, 1, 4) AS year FROM crowding_attendance
     UNION
     SELECT DISTINCT substr(date, 1, 4) AS year FROM movements
     ORDER BY year ASC`
  );
  let years = yearRows
    .map((r) => Number.parseInt(r.year, 10))
    .filter((y) => Number.isInteger(y) && y >= 2021);

  if (yearFilter !== null && Number.isInteger(yearFilter)) {
    years = years.filter((y) => y === yearFilter);
  }

  if (years.length === 0) {
    console.error("No matching yearly rows found in local SQLite database.");
    adapter.close();
    process.exit(1);
  }

  // Clean old single-file layout if present
  if (!yearFilter && existsSync(OUT_DIR)) {
    rmSync(OUT_DIR, { recursive: true, force: true });
  }
  mkdirSync(OUT_DIR, { recursive: true });

  let totalRaw = 0;
  let totalGz = 0;
  const jobs: UploadJob[] = [];
  const currentYear = new Date().getUTCFullYear();

  for (const year of years) {
    const t0 = Date.now();
    const allSlots = await db.getAllYearlyStatsForYear(year);
    const yearDir = resolve(OUT_DIR, String(year));
    mkdirSync(yearDir, { recursive: true });

    let yearRaw = 0;
    let yearGz = 0;
    const cacheControl =
      year < currentYear
        ? "public, max-age=3600, s-maxage=604800"
        : "public, max-age=1800, s-maxage=43200";

    for (const slot of ALL_YEARLY_SLOTS) {
      const payload = allSlots[slot];
      const json = JSON.stringify(payload);
      const filePath = resolve(yearDir, `${slot}.json`);
      writeFileSync(filePath, json, "utf-8");

      const rawBytes = Buffer.byteLength(json, "utf-8");
      const gzBytes = gzipSync(json).length;
      yearRaw += rawBytes;
      yearGz += gzBytes;

      jobs.push({
        year,
        slot,
        filePath,
        remoteKey: `${BUCKET_NAME}/yearly/${year}/${slot}.json`,
        cacheControl,
      });
    }

    totalRaw += yearRaw;
    totalGz += yearGz;

    console.log(
      `Built yearly/${year}/ (25 slices: max + 00..23) — ${allSlots.max.dates.length} days, ${Object.keys(allSlots.max.zones).length} zones, ${(yearRaw / 1024 / 1024).toFixed(2)} MB raw / ${(yearGz / 1024).toFixed(1)} KB gzip (${Date.now() - t0} ms)`
    );
  }

  adapter.close();
  console.log(
    `Total across ${years.length} years (${jobs.length} files): ${(totalRaw / 1024 / 1024).toFixed(2)} MB raw / ${(totalGz / 1024 / 1024).toFixed(2)} MB gzip`
  );

  if (!upload) {
    console.log(`\nFiles saved in ${OUT_DIR}. Run \`npm run stats:upload\` when ready to push to R2.`);
    return;
  }

  if (dryRun) {
    console.log(`\n[dry-run] Would upload ${jobs.length} files to R2 bucket '${BUCKET_NAME}':`);
    for (const sample of jobs.slice(0, 4)) {
      console.log(`  npx wrangler r2 object put ${sample.remoteKey} --remote --file=${sample.filePath}`);
    }
    if (jobs.length > 4) {
      console.log(`  ... and ${jobs.length - 4} more files (${ALL_YEARLY_SLOTS.length} slices × ${years.length} years).`);
    }
    return;
  }

  console.log(
    `\nUploading ${jobs.length} yearly slice files to R2 bucket '${BUCKET_NAME}' (concurrency=${UPLOAD_CONCURRENCY})...`
  );
  const uploadStart = Date.now();
  let completed = 0;

  await runPool(jobs, UPLOAD_CONCURRENCY, async (job) => {
    await execFileAsync("npx", [
      "wrangler",
      "r2",
      "object",
      "put",
      job.remoteKey,
      "--remote",
      `--file=${job.filePath}`,
      "--content-type=application/json; charset=utf-8",
      `--cache-control=${job.cacheControl}`,
    ]);
    completed++;
    if (completed % 10 === 0 || completed === jobs.length) {
      console.log(`  [${completed}/${jobs.length}] Uploaded yearly/${job.year}/${job.slot}.json`);
    }
  });

  const elapsedSec = ((Date.now() - uploadStart) / 1000).toFixed(1);
  console.log(
    `\nDone in ${elapsedSec}s! All ${jobs.length} precompiled yearly slices are live in R2 bucket '${BUCKET_NAME}'.`
  );
}

main().catch((err) => {
  console.error("Failed to build/upload yearly stats:", err);
  process.exit(1);
});
