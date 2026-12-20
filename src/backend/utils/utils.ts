import type { HourlyData } from "@shared/types";

const ITALIAN_DAYS = [
  "7-Domenica",
  "1-Lunedi",
  "2-Martedi",
  "3-Mercoledi",
  "4-Giovedi",
  "5-Venerdi",
  "6-Sabato",
] as const;

/**
 * Format elapsed seconds as "00h 00m 00.000s" (translated from legacy utils.php).
 */
export function convertToReadableTime(totalSeconds: number): string {
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds - hours * 3600 - minutes * 60;

  const hh = String(hours).padStart(2, "0");
  const mm = String(minutes).padStart(2, "0");
  const ss = seconds.toFixed(3).padStart(6, "0");
  return `${hh}h ${mm}m ${ss}s`;
}

/**
 * Extract the hour (0..23) between 'T' and ':' in an ISO-8601 timestamp
 * (translated from legacy utils.php).
 */
export function extractHourFromTimestamp(timestamp: string): number {
  const tIndex = timestamp.indexOf("T");
  if (tIndex === -1) return 0;
  return Number.parseInt(timestamp.slice(tIndex + 1, tIndex + 3), 10) || 0;
}

/**
 * Extract YYYY-MM-DD from an ISO-8601 timestamp or date string.
 */
export function extractDateFromTimestamp(timestamp: string): string {
  const tIndex = timestamp.indexOf("T");
  return tIndex === -1 ? timestamp.slice(0, 10) : timestamp.slice(0, tIndex);
}

/**
 * Derive Bologna OpenData's Italian day label (e.g. "1-Lunedi") from a YYYY-MM-DD date.
 */
export function formatItalianDay(isoDate: string): string {
  const date = new Date(`${isoDate}T12:00:00Z`);
  if (Number.isNaN(date.getTime())) return "";
  return ITALIAN_DAYS[date.getUTCDay()] ?? "";
}

/**
 * Return a YYYY-MM-DD date shifted by `days` days (UTC-safe).
 */
export function addDays(isoDate: string, days: number): string {
  const date = new Date(`${isoDate}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

/**
 * Return today's date in YYYY-MM-DD (UTC).
 */
export function todayIsoDate(): string {
  return new Date().toISOString().slice(0, 10);
}

/**
 * Create a fresh 24-element zeroed HourlyData tuple.
 */
export function createEmptyHourlyData(): HourlyData {
  return [
    0, 0, 0, 0, 0, 0,
    0, 0, 0, 0, 0, 0,
    0, 0, 0, 0, 0, 0,
    0, 0, 0, 0, 0, 0,
  ];
}

/**
 * Validate a YYYY-MM-DD date string.
 */
export function isValidIsoDate(value: string): boolean {
  return /^\d{4}-\d{2}-\d{2}$/.test(value);
}

/**
 * Run async tasks with bounded concurrency (parallel downloads without hammering the API).
 */
export async function runWithConcurrency<T, R>(
  items: T[],
  concurrency: number,
  worker: (item: T, index: number) => Promise<R>
): Promise<R[]> {
  const results = new Array<R>(items.length);
  let nextIndex = 0;

  const runners = Array.from({ length: Math.min(concurrency, items.length) }, async () => {
    while (true) {
      const current = nextIndex++;
      if (current >= items.length) break;
      const item = items[current];
      if (item === undefined) break;
      results[current] = await worker(item, current);
    }
  });

  await Promise.all(runners);
  return results;
}

/**
 * Fetch JSON with automatic retries and exponential backoff for transient API errors or 429s.
 */
export async function fetchJsonWithRetry<T>(url: string, retries = 3): Promise<T> {
  let lastError: unknown;

  for (let attempt = 0; attempt <= retries; attempt++) {
    try {
      const response = await fetch(url, {
        headers: {
          Accept: "application/json",
          "User-Agent": "BolognaWiFiMap/2.0 (OpenData sync)",
        },
      });

      if (response.ok) {
        return (await response.json()) as T;
      }

      // Retry on 429 or 5xx
      if ((response.status === 429 || response.status >= 500) && attempt < retries) {
        const delayMs = 500 * Math.pow(2, attempt);
        await new Promise((resolve) => setTimeout(resolve, delayMs));
        continue;
      }

      throw new Error(`HTTP ${response.status} ${response.statusText} for ${url}`);
    } catch (error) {
      lastError = error;
      if (attempt < retries) {
        const delayMs = 500 * Math.pow(2, attempt);
        await new Promise((resolve) => setTimeout(resolve, delayMs));
        continue;
      }
    }
  }

  throw lastError instanceof Error ? lastError : new Error(`Failed to fetch ${url}`);
}
