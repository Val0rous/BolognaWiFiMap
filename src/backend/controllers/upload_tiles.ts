import { execFileSync } from "node:child_process";
import { existsSync, statSync } from "node:fs";
import { resolve } from "node:path";

/**
 * Upload extracted local Bologna PMTiles (`data/tiles/*.pmtiles`) to your Cloudflare R2 bucket
 * under the `bologna/` prefix (served at `https://tiles.valorous.dev/bologna/...`).
 *
 * Usage:
 *   npm run tiles:upload                   -> Upload all present PMTiles to R2 bucket `bologna-tiles`
 *   npm run tiles:upload -- --only=satellite -> Upload only satellite*.pmtiles
 *   npm run tiles:upload -- --dry-run      -> Preview wrangler commands without uploading
 */

const BUCKET_NAME = "bologna-tiles";
const TILES_DIR = resolve(process.cwd(), "data/tiles");
const FILES = [
  "streets.pmtiles",
  "terrain.pmtiles",
  "satellite.pmtiles",
  "satellite_hd.pmtiles",
] as const;

function main() {
  const dryRun = process.argv.includes("--dry-run");
  const onlyArg = process.argv.find((a) => a.startsWith("--only="));
  const onlyPrefix = onlyArg ? onlyArg.slice("--only=".length) : null;

  const found = FILES.filter(
    (f) => (!onlyPrefix || f.startsWith(onlyPrefix)) && existsSync(resolve(TILES_DIR, f))
  );

  if (found.length === 0) {
    console.error(`No .pmtiles files found in ${TILES_DIR}.`);
    process.exit(1);
  }

  for (const file of found) {
    const localPath = resolve(TILES_DIR, file);
    const sizeMb = (statSync(localPath).size / (1024 * 1024)).toFixed(2);
    const remoteKey = `${BUCKET_NAME}/bologna/${file}`;
    const args = [
      "wrangler",
      "r2",
      "object",
      "put",
      remoteKey,
      "--remote",
      `--file=${localPath}`,
      "--content-type=application/octet-stream",
      "--cache-control=public, max-age=31536000, immutable",
    ];

    console.log(`Uploading ${file} (${sizeMb} MB) -> r2://${remoteKey}`);
    if (dryRun) {
      console.log(`  [dry-run] npx ${args.join(" ")}`);
      continue;
    }

    execFileSync("npx", args, { stdio: "inherit" });
  }

  console.log("\nDone! Tiles are available at https://tiles.valorous.dev/bologna/<file>");
}

main();
