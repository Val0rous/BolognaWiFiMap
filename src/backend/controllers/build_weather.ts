import { execFile } from "node:child_process";
import { mkdirSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { promisify } from "node:util";
import { gzipSync } from "node:zlib";
import {
  fetchYearlyWeatherFromOpenMeteo,
  yearlyWeatherR2Key,
} from "@backend/models/WeatherData";

const execFileAsync = promisify(execFile);

/**
 * Fetch Bologna's historical hourly weather (2021..present) from Open-Meteo (ERA5 + recent bridge),
 * write compact yearly JSON files into `data/stats/weather/YYYY.json`, and optionally upload them
 * to private R2 bucket `bologna-stats` (`weather/YYYY.json`).
 *
 * Usage:
 *   npm run weather:build          -> Fetch & write local JSON files
 *   npm run weather:upload         -> Fetch + upload all years to remote R2 `bologna-stats`
 *   npm run weather:build -- 2026  -> Only a specific year
 */
const BUCKET_NAME = "bologna-stats";
const OUT_DIR = resolve(process.cwd(), "data/stats/weather");

async function main() {
  const args = process.argv.slice(2);
  const upload = args.includes("--upload");
  const dryRun = args.includes("--dry-run");
  const currentYear = new Date().getUTCFullYear();

  const explicitYears = args
    .filter((a) => /^\d{4}$/.test(a))
    .map((a) => Number.parseInt(a, 10))
    .filter((y) => y >= 2021 && y <= currentYear);

  const years =
    explicitYears.length > 0
      ? explicitYears
      : Array.from({ length: currentYear - 2021 + 1 }, (_, i) => 2021 + i);

  mkdirSync(OUT_DIR, { recursive: true });

  const jobs: { year: number; filePath: string; remoteKey: string }[] = [];

  for (const year of years) {
    const t0 = Date.now();
    const payload = await fetchYearlyWeatherFromOpenMeteo(year);
    const dayCount = Object.keys(payload.days).length;
    if (dayCount === 0) {
      console.warn(`Skipped weather/${year}.json (0 valid days returned from Open-Meteo)`);
      continue;
    }
    const jsonText = JSON.stringify(payload);
    const filePath = resolve(OUT_DIR, `${year}.json`);
    writeFileSync(filePath, jsonText, "utf-8");
    const rawKb = (Buffer.byteLength(jsonText) / 1024).toFixed(1);
    const gzKb = (gzipSync(jsonText).length / 1024).toFixed(1);
    console.log(
      `Built weather/${year}.json — ${dayCount} days, ${rawKb} KB raw / ${gzKb} KB gzip (${Date.now() - t0} ms)`
    );
    jobs.push({
      year,
      filePath,
      remoteKey: `${BUCKET_NAME}/${yearlyWeatherR2Key(year)}`,
    });
  }

  if (!upload) return;

  for (const job of jobs) {
    const isPastYear = job.year < currentYear;
    const cacheControl = isPastYear
      ? "public, max-age=3600, s-maxage=604800"
      : "public, max-age=1800, s-maxage=43200";
    const putArgs = [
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
      cacheControl,
      "--remote",
    ];
    if (dryRun) {
      console.log(`[dry-run] npx ${putArgs.join(" ")}`);
    } else {
      await execFileAsync("npx", putArgs, { maxBuffer: 10 * 1024 * 1024 });
      console.log(`Uploaded ${job.remoteKey}`);
    }
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
