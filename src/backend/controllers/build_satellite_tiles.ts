import { execFile, execFileSync } from "node:child_process";
import { existsSync, mkdirSync, readFileSync, rmSync, statSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { resolve } from "node:path";
import { DatabaseSync } from "node:sqlite";
import { promisify } from "node:util";

const execFileAsync = promisify(execFile);

/**
 * Self-hosted Ultra-HD Bologna Satellite PMTiles Builder (Phase 2B).
 *
 * Fetches official Regione Emilia-Romagna / AGEA 2023 20 cm/px orthophoto imagery
 * (`Agea2023_RGB` WMS, EPSG:3857) in polite 4x4 Web-Mercator super-tiles (2048x2048px -> 16 tiles/req),
 * crops to crisp 512x512 WebP tiles with `cwebp`, packs resumable MBTiles, and converts to PMTiles:
 *
 *   1. `data/tiles/satellite.pmtiles`     — Full Bologna metro (11.12,44.36..11.58,44.64), z10..z15 (512px = eff. z16)
 *   2. `data/tiles/satellite_hd.pmtiles`  — Urban Bologna + all 81 Wi-Fi zones (11.24,44.45..11.425,44.57), z16..z17 (512px = eff. z18 ~30cm/px)
 *
 * Both stay comfortably below Cloudflare Wrangler's 300 MB single-object upload limit,
 * so `npm run tiles:upload` pushes them straight to `bologna-tiles` R2 with zero extra S3 tools!
 *
 * Usage:
 *   npm run tiles:build-satellite
 */

const WMS_BASE = "https://servizigis.regione.emilia-romagna.it/wms/agea2023_rgb";
const WMS_LAYER = "Agea2023_RGB";
const ORIGIN = 20037508.342789244;
const TILE_PX = 512;
const BLOCK_TILES = 4; // 4x4 tiles = 2048x2048 super-tile per WMS HTTP request
const WEBP_QUALITY = 76;
const CONCURRENCY = 6;
const TILES_DIR = resolve(process.cwd(), "data/tiles");

interface PyramidSpec {
  name: string;
  outPmtiles: string;
  mbtilesPath: string;
  bbox: [number, number, number, number]; // [west, south, east, north]
  minZoom: number;
  maxZoom: number;
}

const PYRAMIDS: PyramidSpec[] = [
  {
    name: "Bologna Metro Satellite Base (z10–z15, 512px)",
    outPmtiles: resolve(TILES_DIR, "satellite.pmtiles"),
    mbtilesPath: resolve(TILES_DIR, "satellite.mbtiles"),
    bbox: [11.12, 44.36, 11.58, 44.64],
    minZoom: 10,
    maxZoom: 15,
  },
  {
    name: "Bologna Urban Ultra-HD Satellite (z16–z17, 512px = eff. z18)",
    outPmtiles: resolve(TILES_DIR, "satellite_hd.pmtiles"),
    mbtilesPath: resolve(TILES_DIR, "satellite_hd.mbtiles"),
    bbox: [11.24, 44.45, 11.425, 44.57],
    minZoom: 16,
    maxZoom: 17,
  },
];

function lon2x(lon: number, z: number): number {
  return Math.floor(((lon + 180) / 360) * Math.pow(2, z));
}

function lat2y(lat: number, z: number): number {
  const rad = (lat * Math.PI) / 180;
  return Math.floor(
    ((1 - Math.log(Math.tan(rad) + 1 / Math.cos(rad)) / Math.PI) / 2) * Math.pow(2, z)
  );
}

interface BlockJob {
  z: number;
  x0: number;
  y0: number;
  cols: number;
  rows: number;
}

function initMbtiles(spec: PyramidSpec): DatabaseSync {
  const db = new DatabaseSync(spec.mbtilesPath);
  db.exec(`
    PRAGMA journal_mode = WAL;
    PRAGMA synchronous = NORMAL;
    CREATE TABLE IF NOT EXISTS metadata (name TEXT PRIMARY KEY, value TEXT);
    CREATE TABLE IF NOT EXISTS tiles (
      zoom_level INTEGER NOT NULL,
      tile_column INTEGER NOT NULL,
      tile_row INTEGER NOT NULL,
      tile_data BLOB NOT NULL,
      PRIMARY KEY (zoom_level, tile_column, tile_row)
    );
  `);

  const [west, south, east, north] = spec.bbox;
  const centerLon = ((west + east) / 2).toFixed(5);
  const centerLat = ((south + north) / 2).toFixed(5);
  const meta: Record<string, string> = {
    name: spec.name,
    type: "baselayer",
    version: "1.0.0",
    description: "Regione Emilia-Romagna / AGEA 2023 RGB 20cm orthophotos",
    format: "webp",
    bounds: `${west},${south},${east},${north}`,
    center: `${centerLon},${centerLat},${Math.min(14, spec.maxZoom)}`,
    minzoom: String(spec.minZoom),
    maxzoom: String(spec.maxZoom),
    attribution: "Ortofoto AGEA 2023 — Regione Emilia-Romagna",
  };
  const upsertMeta = db.prepare("INSERT OR REPLACE INTO metadata (name, value) VALUES (?, ?)");
  for (const [k, v] of Object.entries(meta)) {
    upsertMeta.run(k, v);
  }
  return db;
}

async function fetchSuperTileWithRetry(
  job: BlockJob,
  retries = 3
): Promise<Buffer> {
  const tileSpan = (2 * ORIGIN) / Math.pow(2, job.z);
  const minX = -ORIGIN + job.x0 * tileSpan;
  const maxX = minX + job.cols * tileSpan;
  const maxY = ORIGIN - job.y0 * tileSpan;
  const minY = maxY - job.rows * tileSpan;

  const width = job.cols * TILE_PX;
  const height = job.rows * TILE_PX;
  const url =
    `${WMS_BASE}?SERVICE=WMS&VERSION=1.1.1&REQUEST=GetMap` +
    `&LAYERS=${WMS_LAYER}&STYLES=&SRS=EPSG:3857` +
    `&BBOX=${minX.toFixed(4)},${minY.toFixed(4)},${maxX.toFixed(4)},${maxY.toFixed(4)}` +
    `&WIDTH=${width}&HEIGHT=${height}&FORMAT=image/jpeg`;

  let lastErr: unknown = null;
  for (let attempt = 1; attempt <= retries; attempt++) {
    try {
      const res = await fetch(url, { signal: AbortSignal.timeout(45_000) });
      if (!res.ok) {
        throw new Error(`HTTP ${res.status} ${res.statusText}`);
      }
      const contentType = res.headers.get("content-type") ?? "";
      const buf = Buffer.from(await res.arrayBuffer());
      if (!contentType.includes("image") || buf.length < 1000) {
        throw new Error(`Unexpected WMS response (${contentType}, ${buf.length} bytes)`);
      }
      return buf;
    } catch (err) {
      lastErr = err;
      if (attempt < retries) {
        await new Promise((r) => setTimeout(r, 800 * attempt));
      }
    }
  }
  throw lastErr;
}

async function buildPyramid(spec: PyramidSpec): Promise<void> {
  console.log(`\n=== Building ${spec.name} ===`);
  const startedAt = Date.now();
  const db = initMbtiles(spec);

  const hasTileStmt = db.prepare(
    "SELECT 1 FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ?"
  );
  const insertTileStmt = db.prepare(
    "INSERT OR REPLACE INTO tiles (zoom_level, tile_column, tile_row, tile_data) VALUES (?, ?, ?, ?)"
  );

  // Build list of block jobs (skipping blocks where every tile is already saved for full resumability!)
  const jobs: BlockJob[] = [];
  let totalTargetTiles = 0;
  let alreadyPresentTiles = 0;

  const [west, south, east, north] = spec.bbox;
  for (let z = spec.minZoom; z <= spec.maxZoom; z++) {
    const minX = lon2x(west, z);
    const maxX = lon2x(east, z);
    const minY = lat2y(north, z);
    const maxY = lat2y(south, z);
    const maxTileIdx = (1 << z) - 1;

    for (let x0 = minX; x0 <= maxX; x0 += BLOCK_TILES) {
      const cols = Math.min(BLOCK_TILES, maxX - x0 + 1);
      for (let y0 = minY; y0 <= maxY; y0 += BLOCK_TILES) {
        const rows = Math.min(BLOCK_TILES, maxY - y0 + 1);
        let missingInBlock = false;
        for (let dx = 0; dx < cols; dx++) {
          for (let dy = 0; dy < rows; dy++) {
            totalTargetTiles++;
            const tmsY = maxTileIdx - (y0 + dy);
            const exists = hasTileStmt.get(z, x0 + dx, tmsY);
            if (exists) {
              alreadyPresentTiles++;
            } else {
              missingInBlock = true;
            }
          }
        }
        if (missingInBlock) {
          jobs.push({ z, x0, y0, cols, rows });
        }
      }
    }
  }

  console.log(
    `Target tiles: ${totalTargetTiles.toLocaleString()} (already cached: ${alreadyPresentTiles.toLocaleString()}, pending WMS super-tiles: ${jobs.length})`
  );

  const scratchDir = resolve(tmpdir(), `bologna-sat-${Date.now()}`);
  mkdirSync(scratchDir, { recursive: true });

  let completedBlocks = 0;
  let writtenTiles = 0;
  let nextIdx = 0;

  try {
    const workers = Array.from({ length: Math.min(CONCURRENCY, Math.max(1, jobs.length)) }, async (_, workerId) => {
      while (true) {
        const idx = nextIdx++;
        if (idx >= jobs.length) break;
        const job = jobs[idx]!;
        const superPath = resolve(scratchDir, `w${workerId}_super.jpg`);
        const tilePath = resolve(scratchDir, `w${workerId}_tile.webp`);

        const jpegBuf = await fetchSuperTileWithRetry(job);
        writeFileSync(superPath, jpegBuf);

        const maxTileIdx = (1 << job.z) - 1;
        for (let dx = 0; dx < job.cols; dx++) {
          for (let dy = 0; dy < job.rows; dy++) {
            const x = job.x0 + dx;
            const y = job.y0 + dy;
            const tmsY = maxTileIdx - y;

            await execFileAsync("cwebp", [
              "-quiet",
              "-q",
              String(WEBP_QUALITY),
              "-crop",
              String(dx * TILE_PX),
              String(dy * TILE_PX),
              String(TILE_PX),
              String(TILE_PX),
              superPath,
              "-o",
              tilePath,
            ]);

            const webpBuf = readFileSync(tilePath);
            insertTileStmt.run(job.z, x, tmsY, webpBuf);
            writtenTiles++;
          }
        }

        completedBlocks++;
        if (completedBlocks % 15 === 0 || completedBlocks === jobs.length) {
          const elapsed = ((Date.now() - startedAt) / 1000).toFixed(0);
          console.log(
            `  [${completedBlocks}/${jobs.length} blocks] ${writtenTiles.toLocaleString()} tiles encoded (${elapsed}s elapsed)`
          );
        }
      }
    });

    await Promise.all(workers);
  } finally {
    rmSync(scratchDir, { recursive: true, force: true });
    db.close();
  }

  // Convert MBTiles -> PMTiles (deduplicated & Hilbert-indexed)
  if (existsSync(spec.outPmtiles)) rmSync(spec.outPmtiles, { force: true });
  console.log(`Converting ${spec.mbtilesPath} -> ${spec.outPmtiles}...`);
  execFileSync("pmtiles", ["convert", spec.mbtilesPath, spec.outPmtiles], { stdio: "inherit" });

  // Clean up temporary MBTiles (and WAL/SHM sidecars)
  rmSync(spec.mbtilesPath, { force: true });
  rmSync(`${spec.mbtilesPath}-wal`, { force: true });
  rmSync(`${spec.mbtilesPath}-shm`, { force: true });

  const sizeMb = (statSync(spec.outPmtiles).size / (1024 * 1024)).toFixed(2);
  const totalSec = ((Date.now() - startedAt) / 1000).toFixed(1);
  console.log(`Built ${spec.outPmtiles} (${sizeMb} MB) in ${totalSec}s!`);
}

async function main() {
  mkdirSync(TILES_DIR, { recursive: true });
  const onlyBase = process.argv.includes("--base-only");
  const onlyHd = process.argv.includes("--hd-only");

  const targets = onlyBase
    ? [PYRAMIDS[0]!]
    : onlyHd
      ? [PYRAMIDS[1]!]
      : PYRAMIDS;

  for (const spec of targets) {
    await buildPyramid(spec);
  }

  console.log("\nAll requested Bologna Satellite PMTiles are built!");
  console.log("Upload them to R2 with: npm run tiles:upload -- --only=satellite");
}

main().catch((err) => {
  console.error("Satellite build failed:", err);
  process.exit(1);
});
