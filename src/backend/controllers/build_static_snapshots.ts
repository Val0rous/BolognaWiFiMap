import { execFile, execFileSync } from "node:child_process";
import { mkdirSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { promisify } from "node:util";
import { gzipSync } from "node:zlib";
import {
  AREAS_R2_CACHE_CONTROL,
  areasR2Key,
  METADATA_R2_CACHE_CONTROL,
  metadataR2Key,
} from "@backend/models/StaticSnapshots";
import { DatabaseHelper } from "@backend/utils/DatabaseHelper";
import { findWranglerLocalD1Path, NodeSqliteAdapter } from "@backend/utils/NodeSqliteAdapter";
import type { Area, DateRangeMetadata, LatLngTuple } from "@shared/types";

const execFileAsync = promisify(execFile);

/**
 * Generate static core snapshots (`areas.json` and `metadata.json`) and optionally
 * upload them to R2 `bologna-stats` (`https://bologna-stats.valorous.dev/areas.json` & `/metadata.json`).
 *
 * When `--upload` is set, reads directly from remote D1 (`bologna-wifi-map-db`) by default
 * so `metadata.json` always reflects the exact dates actually published on remote D1
 * (pass `--local` to read from your local Wrangler SQLite DB instead).
 *
 * Usage:
 *   npm run stats:build-core    -> Build `data/stats/areas.json` & `metadata.json` from local SQLite
 *   npm run stats:upload-core   -> Fetch from remote D1 & upload to remote R2 `bologna-stats`
 */
const DB_NAME = "bologna-wifi-map-db";
const BUCKET_NAME = "bologna-stats";
const OUT_DIR = resolve(process.cwd(), "data/stats");

interface WranglerD1JsonResult<T> {
  results?: T[];
  success?: boolean;
}

function queryRemoteD1<T>(sql: string): T[] {
  const out = execFileSync(
    "npx",
    ["wrangler", "d1", "execute", DB_NAME, "--remote", "--json", "--command", sql],
    { encoding: "utf-8", maxBuffer: 16 * 1024 * 1024 }
  );
  const parsed = JSON.parse(out) as WranglerD1JsonResult<T>[];
  return parsed[0]?.results ?? [];
}

function loadFromRemoteD1(): { areas: Area[]; metadata: DateRangeMetadata } {
  console.log(`Reading areas & date ranges from remote D1 (${DB_NAME})...`);
  const areaRows = queryRemoteD1<{
    zone_id: string;
    zone_name: string;
    geo_point_2d_lat: number;
    geo_point_2d_lon: number;
  }>("SELECT zone_id, zone_name, geo_point_2d_lat, geo_point_2d_lon FROM areas ORDER BY zone_id");

  const coordRows = queryRemoteD1<{
    zone_id: string;
    latitude: number;
    longitude: number;
  }>('SELECT zone_id, latitude, longitude FROM coordinates ORDER BY zone_id, "order"');

  const coordsByZone = new Map<string, LatLngTuple[]>();
  for (const row of coordRows) {
    let list = coordsByZone.get(row.zone_id);
    if (!list) {
      list = [];
      coordsByZone.set(row.zone_id, list);
    }
    list.push([Number(row.latitude), Number(row.longitude)]);
  }

  const areas: Area[] = areaRows.map((row) => ({
    zone_id: row.zone_id,
    zone_name: row.zone_name,
    latitude: Number(row.geo_point_2d_lat),
    longitude: Number(row.geo_point_2d_lon),
    coordinates: coordsByZone.get(row.zone_id) ?? [],
  }));

  const [caRange] = queryRemoteD1<{ min_date: string | null; max_date: string | null }>(
    `SELECT
      (SELECT MIN(date) FROM crowding_attendance) AS min_date,
      (SELECT MAX(date) FROM crowding_attendance) AS max_date`
  );
  const [movRange] = queryRemoteD1<{ min_date: string | null; max_date: string | null }>(
    `SELECT
      (SELECT MIN(date) FROM movements) AS min_date,
      (SELECT MAX(date) FROM movements) AS max_date`
  );

  const metadata: DateRangeMetadata = {
    crowding_attendance: {
      min_date: caRange?.min_date ?? null,
      max_date: caRange?.max_date ?? null,
    },
    movements: {
      min_date: movRange?.min_date ?? null,
      max_date: movRange?.max_date ?? null,
    },
  };

  return { areas, metadata };
}

async function loadFromLocalSqlite(customDbPath?: string): Promise<{
  areas: Area[];
  metadata: DateRangeMetadata;
}> {
  const dbPath = customDbPath ?? findWranglerLocalD1Path();
  if (!dbPath) {
    console.error(
      "Could not locate Wrangler local D1 SQLite database. Run `npm run db:init:local` and `npm run sync` first."
    );
    process.exit(1);
  }
  const adapter = new NodeSqliteAdapter(dbPath);
  const db = new DatabaseHelper(adapter);
  try {
    const [areas, metadata] = await Promise.all([db.getAllAreas(), db.getDateRanges()]);
    return { areas, metadata };
  } finally {
    adapter.close();
  }
}

async function main() {
  const upload = process.argv.includes("--upload");
  const dryRun = process.argv.includes("--dry-run");
  const forceLocal = process.argv.includes("--local");
  const customDbArg = process.argv.find((a) => a.startsWith("--db="));
  const customDbPath = customDbArg ? customDbArg.slice("--db=".length) : undefined;

  const { areas, metadata } =
    upload && !forceLocal && !customDbPath
      ? loadFromRemoteD1()
      : await loadFromLocalSqlite(customDbPath);

  if (areas.length === 0) {
    console.error("Refusing to write empty areas.json.");
    process.exit(1);
  }
  if (!metadata.crowding_attendance.max_date && !metadata.movements.max_date) {
    console.error("Refusing to write empty metadata.json (no dates found).");
    process.exit(1);
  }

  mkdirSync(OUT_DIR, { recursive: true });
  const areasFile = resolve(OUT_DIR, areasR2Key());
  const metadataFile = resolve(OUT_DIR, metadataR2Key());
  const areasJson = JSON.stringify(areas);
  const metadataJson = JSON.stringify(metadata);

  writeFileSync(areasFile, areasJson, "utf-8");
  writeFileSync(metadataFile, metadataJson, "utf-8");

  console.log(
    `Built ${areasR2Key()} — ${areas.length} zones, ${(Buffer.byteLength(areasJson) / 1024).toFixed(1)} KB raw / ${(gzipSync(areasJson).length / 1024).toFixed(1)} KB gzip`
  );
  console.log(`Built ${metadataR2Key()} — ${metadataJson}`);

  if (!upload) return;

  const jobs = [
    {
      filePath: areasFile,
      remoteKey: `${BUCKET_NAME}/${areasR2Key()}`,
      cacheControl: AREAS_R2_CACHE_CONTROL,
    },
    {
      filePath: metadataFile,
      remoteKey: `${BUCKET_NAME}/${metadataR2Key()}`,
      cacheControl: METADATA_R2_CACHE_CONTROL,
    },
  ];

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
      job.cacheControl,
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
