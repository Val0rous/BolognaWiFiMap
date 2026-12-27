/**
 * Bologna WiFi Map — Lightweight PWA Service Worker
 *
 * Strategy:
 * - Never intercepts `/api/*` or `bologna-stats.valorous.dev` (managed by persistent Cache Storage in `persistentCache.ts` with exact per-endpoint TTLs)
 * - Never intercepts `Range` requests (`bologna-tiles.valorous.dev` PMTiles HTTP 206 Partial Content)
 * - Navigation (`/`): Network-first with cached app-shell fallback for offline launch
 * - Hashed Vite assets (`/assets/*`), app icons, fonts, and Protomaps glyphs/sprites: Cache-first / stale-while-revalidate
 */

const SHELL_CACHE = "bwfm-shell-v6";
const PRECACHE_URLS = [
  "/",
  "/icons/favicon.svg",
  "/icons/icon.svg",
  "/icons/icon-192.png",
  "/icons/icon-512.png",
  "/icons/apple-touch-icon.png",
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(SHELL_CACHE)
      .then((cache) => cache.addAll(PRECACHE_URLS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys
            .filter((k) => k.startsWith("bwfm-shell-") && k !== SHELL_CACHE)
            .map((k) => caches.delete(k))
        )
      )
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const { request } = event;
  if (request.method !== "GET") return;
  if (request.headers.has("range")) return;

  const url = new URL(request.url);

  // Never intercept API calls, direct R2 analytics/tiles hosts (handled by persistentCache.ts & CDN), or PMTiles files
  if (url.pathname.startsWith("/api/")) return;
  if (url.hostname === "bologna-stats.valorous.dev" || url.hostname === "bologna-tiles.valorous.dev") return;
  if (url.pathname.endsWith(".pmtiles")) return;

  // Navigation requests (SPA shell & static legal pages): network-first, fallback to cached index
  if (request.mode === "navigate") {
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response.ok && url.pathname === "/") {
            const clone = response.clone();
            caches.open(SHELL_CACHE).then((c) => c.put("/", clone));
          }
          return response;
        })
        .catch(() => caches.match("/").then((cached) => cached || Response.error()))
    );
    return;
  }

  // Never cache-first the web manifest — always fetch fresh so title/theme_color updates apply immediately
  if (url.pathname === "/manifest.webmanifest") return;

  const isSameOriginAsset =
    url.origin === self.location.origin &&
    (url.pathname.startsWith("/assets/") ||
      url.pathname.startsWith("/icons/") ||
      url.pathname.startsWith("/data/"));

  const isExternalFontOrSprite =
    url.hostname === "fonts.googleapis.com" ||
    url.hostname === "fonts.gstatic.com" ||
    url.hostname === "protomaps.github.io";

  if (isSameOriginAsset || isExternalFontOrSprite) {
    event.respondWith(
      caches.open(SHELL_CACHE).then(async (cache) => {
        const cached = await cache.match(request);
        if (cached) {
          // Background refresh for non-hashed external resources (Google Fonts CSS / sprites)
          if (isExternalFontOrSprite) {
            fetch(request)
              .then((res) => {
                if (res.ok) cache.put(request, res);
              })
              .catch(() => {});
          }
          return cached;
        }
        const response = await fetch(request);
        if (response.ok) {
          cache.put(request, response.clone());
        }
        return response;
      })
    );
  }
});
