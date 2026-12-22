import { execFile } from "node:child_process";
import { mkdirSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { promisify } from "node:util";
import { gzipSync } from "node:zlib";
import { weekdayArcsR2Key, weekdayZonesR2Key } from "@backend/models/WeekdayProfiles";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import { findWranglerLocalD1Path, NodeSqliteAdapter } from "@backend/utils/NodeSqliteAdapter";

const execFileAsync = promisify(execFile);

/**
 * Generate precompiled weekday typical hourly histograms (`data/stats/profiles/weekday_*.json`)
 * from your local Wrangler SQLite DB, and optionally upload all 8 files to private R2 `bologna-stats`.
 *
 * Usage:
 *   npm run stats:build-weekdays   -> Generate local JSON profiles
 *   npm run stats:upload-weekdays  -> Generate + upload to remote R2 `bologna-stats`
 */
const BUCKET_NAME = "bologna-stats";
const OUT_DIR = resolve(process.cwd(), "data/stats/profiles");
const CACHE_CONTROL = "public, max-age=3600, s-maxage=604800";

async function main() {
  const upload = process.argv.includes("--upload");
  const dryRun = process.argv.includes("--dry-run");
  const customDbArg = process.argv.find((a) => a.startsWith("--db="));
  const dbPath = customDbArg ? customDbArg.slice("--db=".length) : findWranglerLocalD1Path();

  if (!dbPath) {
    console.error(
      "Could not locate Wrangler local D1 SQLite database. Run `npm run db:init:local` and `npm run sync` first."
    );
    process.exit(1);
  }

  const adapter = new NodeSqliteAdapter(dbPath);
  const db = new DatabaseHelper(adapter);
  mkdirSync(OUT_DIR, { recursive: true });

  const jobs: { filePath: string; remoteKey: string }[] = [];

  const t0 = Date.now();
  const zonesPayload = await db.getWeekdayZoneProfiles();
  const zonesJson = JSON.stringify(zonesPayload);
  const zonesFile = resolve(OUT_DIR, "weekday_zones.json");
  writeFileSync(zonesFile, zonesJson, "utf-8");
  jobs.push({ filePath: zonesFile, remoteKey: `${BUCKET_NAME}/${weekdayZonesR2Key()}` });
  console.log(
    `Built weekday_zones.json — ${Object.keys(zonesPayload.zones).length} zones, ${(Buffer.byteLength(zonesJson) / 1024).toFixed(1)} KB raw / ${(gzipSync(zonesJson).length / 1024).toFixed(1)} KB gzip (${Date.now() - t0} ms)`
  );

  for (let dow = 0; dow < 7; dow++) {
    const td = Date.now();
    const arcsPayload = await db.getWeekdayArcProfiles(dow);
    const arcsJson = JSON.stringify(arcsPayload);
    const arcsFile = resolve(OUT_DIR, `weekday_arcs_${dow}.json`);
    writeFileSync(arcsFile, arcsJson, "utf-8");
    jobs.push({ filePath: arcsFile, remoteKey: `${BUCKET_NAME}/${weekdayArcsR2Key(dow)}` });
    console.log(
      `Built weekday_arcs_${dow}.json — ${Object.keys(arcsPayload.pairs).length} pairs (${arcsPayload.dayCount} days), ${(Buffer.byteLength(arcsJson) / 1024).toFixed(1)} KB raw / ${(gzipSync(arcsJson).length / 1024).toFixed(1)} KB gzip (${Date.now() - td} ms)`
    );
  }

  adapter.close();

  if (!upload) return;

  for (const job of jobs) {
    const args = [
      "wrangler",
      "r2",
      "object",
      "put",
      job.remoteKey,
      "--file",
      job.filePath,
      "--content-type",
      "application/json; charset=utf-8",
      "--cache-control",
      CACHE_CONTROL,
      "--remote",
    ];
    if (dryRun) {
      console.log(`[dry-run] npx ${args.join(" ")}`);
    } else {
      await execFileAsync("npx", args, { maxBuffer: 10 * 1024 * 1024 });
      console.log(`Uploaded ${job.remoteKey}`);
    }
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
