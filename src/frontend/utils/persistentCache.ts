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
  if (!isCacheApiAvailable() || ttlMs <= 0) return;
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
