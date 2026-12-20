import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import type { DumpManifest } from "./updater";

/**
 * Helper CLI to upload one daily SQL batch at a time to remote Cloudflare D1
 * while staying comfortably below the 100,000 rows-written/day Free tier quota.
 *
 * Usage:
 *   npm run d1:status          -> Show upload progress across all daily files
 *   npm run d1:upload          -> Upload the NEXT pending day (auto-detected)
 *   npm run d1:upload -- 3     -> Upload a specific day number (e.g. day-03.sql)
 *   npm run d1:upload -- --dry-run  -> Preview the wrangler command without executing
 */

const DB_NAME = "bologna-wifi-map-db";
const DUMPS_DIR = resolve(process.cwd(), "data/dumps");
const MANIFEST_PATH = resolve(DUMPS_DIR, "manifest.json");
const STATE_PATH = resolve(DUMPS_DIR, "upload-state.json");

interface UploadState {
  completedDays: Record<number, { uploadedAt: string; utcDate: string }>;
}

function loadManifest(): DumpManifest {
  if (!existsSync(MANIFEST_PATH)) {
    console.error("No dump manifest found. Generate daily SQL files first with:\n\n  npm run sync:dump\n");
    process.exit(1);
  }
  return JSON.parse(readFileSync(MANIFEST_PATH, "utf8")) as DumpManifest;
}

function loadState(): UploadState {
  if (!existsSync(STATE_PATH)) {
    return { completedDays: {} };
  }
  return JSON.parse(readFileSync(STATE_PATH, "utf8")) as UploadState;
}

function saveState(state: UploadState): void {
  writeFileSync(STATE_PATH, JSON.stringify(state, null, 2) + "\n", "utf8");
}

function printStatus(manifest: DumpManifest, state: UploadState): void {
  console.log(`\nCloudflare D1 Daily Upload Schedule (${DB_NAME})`);
  console.log(`Free tier cap: 100,000 writes/day (each batch capped at <= 84,000 writes)\n`);

  for (const entry of manifest.days) {
    const done = state.completedDays[entry.day];
    const badge = done ? `[DONE ${done.utcDate}]` : "[PENDING]        ";
    console.log(
      `  Day ${String(entry.day).padStart(2, "0")}  ${badge}  ` +
        `${entry.rows.toLocaleString().padStart(6)} rows (~${entry.estimatedD1Writes.toLocaleString().padStart(6)} writes)  ` +
        `${entry.summary}`
    );
  }

  const completedCount = Object.keys(state.completedDays).length;
  console.log(`\nProgress: ${completedCount}/${manifest.days.length} days uploaded.`);
  if (completedCount < manifest.days.length) {
    console.log("Run 'npm run d1:upload' to upload the next pending day.\n");
  } else {
    console.log("All historical batches have been uploaded!\n");
  }
}

function main(): void {
  const argv = process.argv.slice(2);
  const manifest = loadManifest();
  const state = loadState();

  if (argv.includes("--status")) {
    printStatus(manifest, state);
    return;
  }

  const dryRun = argv.includes("--dry-run");
  const force = argv.includes("--force");
  const explicitDayArg = argv.find((a) => /^\d+$/.test(a));

  const targetEntry = explicitDayArg
    ? manifest.days.find((d) => d.day === Number.parseInt(explicitDayArg, 10))
    : manifest.days.find((d) => !state.completedDays[d.day]);

  if (!targetEntry) {
    if (explicitDayArg) {
      console.error(`Day ${explicitDayArg} not found in manifest (valid: 1..${manifest.days.length}).`);
      process.exit(1);
    }
    console.log("All daily batches are already uploaded! Run 'npm run d1:status' to review.");
    return;
  }

  // Safety guard: warn if another batch was already uploaded today (UTC)
  const todayUtc = new Date().toISOString().slice(0, 10);
  const uploadedToday = Object.entries(state.completedDays).find(
    ([, info]) => info.utcDate === todayUtc
  );
  if (uploadedToday && !force && !dryRun) {
    console.error(
      `Safety stop: Day ${uploadedToday[0]} was already uploaded today (${todayUtc} UTC).\n` +
        `Uploading a second 80k-write batch on the same UTC day would exceed Cloudflare D1 Free tier's 100k writes/day limit.\n` +
        `Wait until 00:00 UTC tomorrow, or pass --force if you are on Workers Paid.`
    );
    process.exit(1);
  }

  const sqlFile = resolve(DUMPS_DIR, targetEntry.file);
  if (!existsSync(sqlFile)) {
    console.error(`Missing SQL file: ${sqlFile}. Re-run 'npm run sync:dump'.`);
    process.exit(1);
  }

  const wranglerArgs = ["wrangler", "d1", "execute", DB_NAME, "--remote", `--file=${sqlFile}`];
  console.log(
    `Uploading Day ${targetEntry.day}/${manifest.days.length} (${targetEntry.file}): ` +
      `${targetEntry.rows.toLocaleString()} rows (~${targetEntry.estimatedD1Writes.toLocaleString()} D1 writes)`
  );
  console.log(`Contents: ${targetEntry.summary}\n`);

  if (dryRun) {
    console.log(`[dry-run] Would execute: npx ${wranglerArgs.join(" ")}`);
    return;
  }

  execFileSync("npx", wranglerArgs, { stdio: "inherit" });

  state.completedDays[targetEntry.day] = {
    uploadedAt: new Date().toISOString(),
    utcDate: todayUtc,
  };
  saveState(state);

  console.log(`\nDay ${targetEntry.day} uploaded and recorded!`);
  printStatus(manifest, state);
}

main();
