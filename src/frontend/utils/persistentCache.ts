/**
 * Persistent browser Cache Storage (`window.caches`) layer for BolognaWiFiMap API responses.
 *
 * Works identically in BOTH regular browser tabs and installed PWAs — uses ZERO cookies
 * (no GDPR cookie banner needed, no 4 KB limit, never sent in HTTP headers) while slashing
 * repeat Cloudflare Worker, D1, and R2 calls across reloads and sessions.
 */

const CACHE_NAME = "bwfm-api-v2";
const CACHED_AT_HEADER = "X-BWFM-Cached-At";
const TTL_MS_HEADER = "X-BWFM-Ttl-Ms";
const MAX_CACHE_ENTRIES = 220;

const MS_MINUTE = 60_000;
const MS_HOUR = 60 * MS_MINUTE;
const MS_DAY = 24 * MS_HOUR;

export const CACHE_TTL = {
  METADATA: 30 * MS_MINUTE,
  AREAS: 24 * MS_HOUR,
  RECENT_DAY: 30 * MS_MINUTE,
  HISTORICAL_DAY: 365 * MS_DAY,
  CURRENT_YEAR_STATS: 6 * MS_HOUR,
  HISTORICAL_YEAR_STATS: 365 * MS_DAY,
  WEEKDAY_PROFILES: 7 * MS_DAY,
} as const;

function isCacheApiAvailable(): boolean {
  return typeof window !== "undefined" && "caches" in window;
}

/**
 * Determine if an ISO date (YYYY-MM-DD) is strictly older than 4 days (immutable historical data).
 */
export function isHistoricalDate(isoDate: string): boolean {
  const ms = Date.parse(`${isoDate}T00:00:00Z`);
  if (Number.isNaN(ms)) return false;
  return Date.now() - ms > 4 * MS_DAY;
}

/**
 * Read a JSON payload from persistent Cache Storage if present and not expired.
 */
export async function readCachedJson<T>(url: string): Promise<T | null> {
  if (!isCacheApiAvailable()) return null;
  try {
    const cache = await window.caches.open(CACHE_NAME);
    const reqUrl = new URL(url, window.location.origin).toString();
    const res = await cache.match(reqUrl);
    if (!res) return null;

    const cachedAt = Number.parseInt(res.headers.get(CACHED_AT_HEADER) ?? "0", 10);
    const ttlMs = Number.parseInt(res.headers.get(TTL_MS_HEADER) ?? "0", 10);
    if (!cachedAt || !ttlMs || Date.now() - cachedAt > ttlMs) {
      void cache.delete(reqUrl);
      return null;
    }

    return (await res.json()) as T;
  } catch {
    return null;
  }
}

/**
 * Persist a JSON payload into Cache Storage with an explicit TTL and automatic LRU cap.
 */
export async function writeCachedJson<T>(url: string, data: T, ttlMs: number): Promise<void> {
  if (!isCacheApiAvailable() || !Number.isFinite(ttlMs) || ttlMs <= 0) return;
  try {
    const cache = await window.caches.open(CACHE_NAME);
    const reqUrl = new URL(url, window.location.origin).toString();
    const body = JSON.stringify(data);

    const response = new Response(body, {
      status: 200,
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        [CACHED_AT_HEADER]: String(Date.now()),
        [TTL_MS_HEADER]: String(ttlMs),
      },
    });

    await cache.put(reqUrl, response);

    // Opportunistic FIFO/LRU cap so local storage stays tidy across heavy year-scrubbing
    const keys = await cache.keys();
    if (keys.length > MAX_CACHE_ENTRIES) {
      const overflow = keys.length - MAX_CACHE_ENTRIES;
      await Promise.all(keys.slice(0, overflow).map((k) => cache.delete(k)));
    }
  } catch {
    // QuotaExceededError or restricted storage — safely ignore and rely on in-memory cache
  }
}

/**
 * Remove any outdated cache versions if the schema version ever bumps.
 */
export async function cleanupOldApiCaches(): Promise<void> {
  if (!isCacheApiAvailable()) return;
  try {
    const names = await window.caches.keys();
    await Promise.all(
      names
        .filter((n) => n.startsWith("bwfm-api-") && n !== CACHE_NAME)
        .map((n) => window.caches.delete(n))
    );
  } catch {
    // Ignore
  }
}

export const SYNC_WINDOWS_MAIN: ReadonlyArray<readonly [hour: number, minute: number]> = [
  [6, 15],
  [9, 45],
];

export const SYNC_WINDOWS_WEATHER: ReadonlyArray<readonly [hour: number, minute: number]> = [
  [6, 15],
];

/**
 * Returns milliseconds until the next scheduled UTC sync window finishes
 * (e.g. 06:15 UTC and 09:45 UTC), so afternoon/evening visitors cache for
 * up to ~20.5 hours while morning visitors refresh promptly after new data lands.
 */
export function msUntilNextSyncUtc(
  windowsUtc: ReadonlyArray<readonly [hour: number, minute: number]> = SYNC_WINDOWS_MAIN
): number {
  if (windowsUtc.length === 0) return CACHE_TTL.METADATA;

  const now = new Date();
  const nowMs = now.getTime();
  let soonest = Number.POSITIVE_INFINITY;

  for (const [h, m] of windowsUtc) {
    if (!Number.isInteger(h) || h < 0 || h > 23 || !Number.isInteger(m) || m < 0 || m > 59) {
      continue;
    }
    const target = Date.UTC(
      now.getUTCFullYear(),
      now.getUTCMonth(),
      now.getUTCDate(),
      h,
      m,
      0,
      0
    );
    const candidate = target > nowMs ? target : target + 24 * 60 * 60 * 1000;
    if (Number.isFinite(candidate) && candidate < soonest) soonest = candidate;
  }

  if (!Number.isFinite(soonest)) return CACHE_TTL.METADATA;

  // Floor at 5 minutes so a visit right at 06:14 UTC doesn't thrash
  return Math.max(5 * 60 * 1000, soonest - nowMs);
}
