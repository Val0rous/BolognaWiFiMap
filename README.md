# Bologna Wi-Fi Map

Interactive geospatial data visualization of **Comune di Bologna's public Wi-Fi open data** (crowding, attendance, and origin-destination pedestrian movements across 81 city zones from 2021 to present).

Originally built in 2025 as a BSc thesis in Computer Science & Software Engineering (Vue + JS + PHP + MySQL), modernized in 2026 into a full-stack **TypeScript + Vue 3 + SCSS + MapLibre GL JS + Cloudflare Workers + D1 (SQLite)** application with a **Material 3 Expressive (M3E)** interface.

---

## Features & Metrics

- **5 Map Views** (accessible via the floating M3E bottom dock):
  - **Areas** *(Blue)* — all 81 Bologna Wi-Fi coverage polygons.
  - **Crowding** *(Orange)* — average hourly crowding (*affollamento medio*).
  - **Attendance** *(Red)* — average hourly attendance (*affluenza media*).
  - **Movements: Passengers** *(Deep Purple)* — hourly total transitions (`tot_pass`) between zone pairs, rendered as separated bidirectional curved arcs.
  - **Movements: Medians** *(Purple)* — 50th percentile (`percentile_50`) median transition duration **in seconds** between zone pairs.
  - **Net Flow Area Shading (Movements & Medians):** Polygons shade lighter when emptying (`inflow < outflow`) and darker when filling (`inflow > outflow`).
- **Helios-Inspired TimeMachine Scrubber:** V-notched canvas timeline with circadian backdrop + live 24h city-wide activity wave, pointer drag & momentum fling, tap stepping, desktop wheel scrubbing, `Day` / `Year` zoom modes, quick 24h popover, and automatic publish-schedule clamping (2 days ago in `Europe/Rome`, or 3 days ago between 00:00 and 06:00).
- **M3E Bottom Sheet & Interactive Charts:** Click any area polygon or movement arc for stats, net-flow breakdown, active connections, and interactive 24-hour charts (click/drag the chart to scrub hours).
- **Light, Dark & System Themes** with matching MapLibre GL vector basemaps.
- **Automated Daily Updates:** Cloudflare Cron Trigger (`0 6 * * *`) fetches newly published OpenData daily in ~4 HTTP requests.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Frontend** | Vue 3 (`<script setup lang="ts">`), TypeScript, SCSS (M3E tokens), MapLibre GL JS |
| **Backend** | Cloudflare Workers, Hono (TypeScript), Cloudflare Cron Triggers |
| **Database** | Cloudflare D1 (SQLite) in production; Wrangler local SQLite + Node `node:sqlite` locally |
| **Build & Dev** | Vite 6, `@cloudflare/vite-plugin`, Wrangler 4, `tsx` |
| **Data Source** | [Comune di Bologna Open Data v2.1 API](https://opendata.comune.bologna.it) (`/exports/json` bulk endpoints) |

---

## Project Structure

```text
BolognaWiFiMap/
├── index.html
├── package.json
├── tsconfig.json / tsconfig.backend.json / tsconfig.frontend.json
├── vite.config.ts
├── wrangler.jsonc
├── secrets.properties             # Local secrets (git-ignored)
├── public/favicon.png
└── src/
    ├── main.ts
    ├── App.vue
    ├── shared/
    │   └── types.ts               # Shared domain & API TypeScript types
    ├── backend/
    │   ├── index.ts               # Hono Worker entrypoint + scheduled() daily cron
    │   ├── api/                   # Route handlers + WebStorm requests.http
    │   ├── config/schema.sql      # SQLite / D1 schema (4 tables)
    │   ├── controllers/
    │   │   ├── sync.ts            # Worker-safe incremental daily sync
    │   │   ├── updater.ts         # Local parallel CLI backfill + SQL chunk dumper
    │   │   └── upload_day.ts      # Safe daily remote D1 batch uploader (<= 84k writes/day)
    │   ├── integrations/          # Parallel OpenDataSoft v2.1 downloaders
    │   ├── models/                # Areas, Coordinates, CrowdingAttendance, Movements
    │   ├── routes/urls.json       # Live (2026+) & historical (2021–2025) dataset specs
    │   └── utils/                 # DatabaseHelper, NodeSqliteAdapter, secrets, utils
    └── frontend/
        ├── assets/                # Open Data Bologna logos (light & dark)
        ├── components/            # TopBar, Map, BottomDock, TimeMachine, Navbar, BottomSheet, MetricChart, Layers
        ├── i18n/                  # English strings (ready for Italian `it.ts`)
        ├── scripts/               # api.ts, mapStyles.ts, mapOptionsFactory.ts, polygons.ts
        ├── styles/                # m3e.scss, main.scss, topbar.scss, pickers.scss, colors.scss
        └── utils/                 # theme.ts, colors.ts, views.ts, maps.ts, utils.ts, maxValues.json
```

---

## Local Setup & Development (WebStorm / macOS)

### Prerequisites
- **Node.js 22+** (uses built-in `node:sqlite` for local CLI sync; no native SQLite compilation needed)
- **npm**

### 1. Install Dependencies
```bash
npm install
```

### 2. Local Secrets (`secrets.properties`)
Create a git-ignored `secrets.properties` file in the project root if you want to store your manual sync token locally:

```properties
# Generate with: openssl rand -hex 32
SYNC_API_TOKEN=your_random_secret_here
```

### 3. Initialize & Populate Local SQLite Database
Create the 4 tables inside Wrangler's local D1 SQLite emulator:
```bash
npm run db:init:local
```

Then populate it from Bologna Open Data (parallel `/exports/json` downloads):
```bash
# Full historical backfill (2021..present — ~9.2M hourly records -> ~344k daily rows, ~62 MB SQLite, ~3–4 min)
npm run sync

# OR fast incremental sync (current live year / latest days only, ~5–10s)
npm run sync:recent

# Optional flags:
# npx tsx src/backend/controllers/updater.ts --concurrency=8
# npx tsx src/backend/controllers/updater.ts --recent --since=2026-12-01
```

### 4. Run the Full Stack Locally (1 Command)
```bash
npm run dev
```
- Starts **Vite HMR (Vue + TS + SCSS)** + **Cloudflare Worker (`/api/*`)** + **local D1 SQLite** together on `http://localhost:5173` (and prints a LAN `Network` URL for mobile testing on your phone).
- **100% local:** `npm run dev` never touches or writes to your remote Cloudflare D1 database.

### 5. Standalone Backend & WebStorm HTTP Client
If you only want the backend Worker:
```bash
npm run dev:backend
```
Open [src/backend/api/requests.http](src/backend/api/requests.http) in WebStorm and click the green play icon next to any endpoint.

To test the daily Cloudflare Cron Trigger locally:
```bash
npx wrangler dev --test-scheduled
# Then open or curl:
curl "http://localhost:8787/__scheduled?cron=0+6+*+*+*"
```

### 6. WebStorm SQLite Data Source (Clears SQL Inspections)
Point WebStorm's SQLite Data Source to Wrangler's local D1 file inside:
`.wrangler/state/v3/d1/miniflare-D1DatabaseObject/<hash>.sqlite`
Then in **Settings → Languages & Frameworks**:
- **SQL Dialects** → Project SQL Dialect: **SQLite**
- **SQL Resolution Scopes** → map `<Project>` to your SQLite data source.

### 7. Typecheck & Production Build
```bash
npm run typecheck   # Runs tsc (backend) + vue-tsc (frontend)
npm run build       # Builds dist/bolognawifimap (Worker) + dist/client (SPA assets)
```

---

## Cloudflare Production Deployment (Free Tier)

All day-to-day traffic runs at **$0/month** on Cloudflare Free tier (full 6-year DB is ~62 MB out of 5 GB free D1 storage; daily cron writes ~600–1,000 rows/day out of 100k/day).

### 1. Authenticate Wrangler
```bash
npx wrangler login
npx wrangler whoami
```

### 2. Create Remote D1 Database (Western Europe)
```bash
npx wrangler d1 create bologna-wifi-map-db --location=weur
```
Copy the returned `database_id` into `wrangler.jsonc` under `d1_databases[0].database_id`, then initialize the schema:
```bash
npm run db:init:remote
```

### 3. Upload Historical Data Safely Under the Free-Tier 100k Writes/Day Cap
> **Why chunked daily uploads?** Because `coordinates`, `crowding_attendance`, and `movements` use `INTEGER PRIMARY KEY AUTOINCREMENT` + a `UNIQUE` index, each inserted row counts as **3 D1 row writes** (`table row` + `UNIQUE index` + `sqlite_sequence`).
> Each generated batch is capped at **28,000 SQL rows (~84,000 D1 writes)** to stay comfortably below Cloudflare's **100,000 rows written/day** Free tier quota (resets daily at **00:00 UTC**). Batches are ordered **newest-first**, so Day 1 already makes the site live with current-year data!

Generate the daily SQL files into `data/dumps/` (git-ignored):
```bash
npm run sync:dump
```

Check upload progress at any time:
```bash
npm run d1:status
```

Upload **one batch per UTC day** (automatically picks the next pending day and guards against accidental same-day double uploads):
```bash
npm run d1:upload

# Preview without executing:
npm run d1:upload -- --dry-run
```

### 4. Configure Production Secret & Deploy Worker + Frontend
Set your `SYNC_API_TOKEN` secret on the Worker (protects manual `POST /api/sync` calls; the automatic daily Cron Trigger does not require it):
```bash
npx wrangler secret put SYNC_API_TOKEN
```

Build and deploy both the static Vue SPA (`dist/client`) and Hono Worker + D1 binding + daily Cron Trigger (`0 6 * * *`):
```bash
npm run deploy
```
> `npm run deploy` only uploads Worker code & static assets — it performs **0 writes to D1**.

### 5. Custom Domain & Bot Protection (WAF Security Rule)
Configure `"routes"` in `wrangler.jsonc` (with `"custom_domain": true`):
```jsonc
"routes": [
  {
    "pattern": "bolognawifimap.valorous.dev",
    "custom_domain": true
  }
],
"workers_dev": false,
"preview_urls": false
```
Cloudflare automatically creates the DNS record and provisions HTTPS. *(Note: Cloudflare Free Universal SSL covers single-level subdomains like `bolognawifimap.yourdomain.dev`, not nested subdomains like `a.b.yourdomain.dev`.)*

To protect `/api/*` from bots and scrapers (mirroring Helios's WAF rule), add a **Cloudflare WAF Custom Rule** (**Security → WAF → Custom rules → Action: Block**):
```text
(http.host eq "bolognawifimap.valorous.dev" and starts_with(http.request.uri.path, "/api/")) and not (
  (http.request.uri.path eq "/api/health" and http.request.method eq "GET") or
  (http.request.uri.path eq "/api/sync" and http.request.method eq "POST") or
  (http.request.uri.path in {"/api/areas" "/api/metadata" "/api/crowding_attendance" "/api/movements"} and http.request.method eq "GET" and any(http.request.headers["x-bologna-client"][*] eq "web"))
)
```
Also enable **Bot Fight Mode** (`Security → Bots`) and optionally add Cloudflare Free tier's 1 free **Rate Limiting Rule** on `/api/*` (e.g. max 60 requests / 10s per IP). `public/robots.txt` already blocks crawlers from `/api/`.

### 6. Self-Hosted Bologna Map Tiles on Cloudflare R2 (`bologna-tiles.valorous.dev`)
Vector streets + 3D buildings (`streets.pmtiles`, ~21 MB), 3D terrain DEM (`terrain.pmtiles`, ~4.1 MB), and official **Regione Emilia-Romagna / AGEA 2023** 20 cm/px hybrid satellite orthophotos (`satellite.pmtiles` full metro + `satellite_hd.pmtiles` urban ultra-HD) are served from Cloudflare R2 at `https://bologna-tiles.valorous.dev/*` in production, and directly from local `data/tiles/` during `npm run dev` (offline, zero R2 reads).

1. **Enable R2** in Cloudflare Dashboard → **R2 Object Storage** (Free tier: 10 GB storage, 10M reads/mo, 1M writes/mo, $0 egress).
2. **Create bucket (Western Europe):**
   ```bash
   npx wrangler r2 bucket create bologna-tiles --location=weur
   ```
3. **Upload local PMTiles** (already extracted/built in `data/tiles/`):
   ```bash
   npm run tiles:upload
   # Or upload only satellite tiles:
   npm run tiles:upload -- --only=satellite
   ```
   To refresh/rebuild Bologna tiles anytime (`brew install pmtiles webp`):
   ```bash
   pmtiles extract https://build.protomaps.com/YYYYMMDD.pmtiles data/tiles/streets.pmtiles --bbox=11.12,44.36,11.58,44.64 --maxzoom=15
   pmtiles extract https://download.mapterhorn.com/planet.pmtiles data/tiles/terrain.pmtiles --bbox=11.12,44.36,11.58,44.64
   npm run tiles:build-satellite
   ```
4. **Connect Custom Domain (`bologna-tiles.valorous.dev`):**
   - Cloudflare Dashboard → **R2 → `bologna-tiles` → Settings → Custom Domains → Connect Domain** → enter `bologna-tiles.valorous.dev` (keep `r2.dev` Public Dev URL disabled).
5. **Add CORS Policy** (**R2 → `bologna-tiles` → Settings → CORS Policy**):
   ```json
   [
     {
       "AllowedOrigins": ["*"],
       "AllowedMethods": ["GET", "HEAD"],
       "AllowedHeaders": ["Range", "If-None-Match", "If-Modified-Since"],
       "ExposeHeaders": ["ETag", "Content-Length", "Content-Range", "Accept-Ranges"],
       "MaxAgeSeconds": 86400
     }
   ]
   ```
6. **Combined WAF Rule for API + `bologna-tiles.valorous.dev` + `bologna-stats.valorous.dev` (Web + Native Android & iOS — Action: Block):**
   ```text
   (
     (http.host eq "bolognawifimap.valorous.dev" and starts_with(http.request.uri.path, "/api/")) and not (
       (http.request.uri.path eq "/api/health" and http.request.method eq "GET") or
       (http.request.uri.path eq "/api/sync" and http.request.method eq "POST") or
       (http.request.uri.path in {"/api/areas" "/api/metadata" "/api/crowding_attendance" "/api/movements" "/api/yearly"} and http.request.method eq "GET" and any(http.request.headers["x-bologna-client"][*] in {"web" "android" "ios"}))
     )
   ) or (
     (http.host in {"bologna-tiles.valorous.dev" "bologna-stats.valorous.dev"}) and not (
       http.request.method in {"GET" "HEAD" "OPTIONS"} and (
         starts_with(http.referer, "https://bolognawifimap.valorous.dev/") or
         starts_with(http.referer, "http://localhost:") or
         any(http.request.headers["origin"][*] in {"https://bolognawifimap.valorous.dev" "http://localhost:5173" "http://localhost:5174"}) or
         any(http.request.headers["x-bologna-client"][*] in {"android" "ios"})
       )
     )
   )
   ```

### 7. Precompiled Analytics, Weekday Profiles & Weather on R2 (`bologna-stats.valorous.dev`)
Yearly daily-max & discrete per-hour summaries (`yearly/YYYY/{max,00..23}.json`), weekday profiles (`profiles/weekday_zones.json`, `profiles/weekday_arcs_{0..6}.json`), and historical weather (`weather/YYYY.json`) live in `bologna-stats`, served directly via custom domain `https://bologna-stats.valorous.dev/...` (0 Worker calls, 0 D1 reads, cached at Cloudflare's edge via Cache Rule + Smart Tiered Cache) with `/api/yearly` kept as a backward-compatible fallback and automatic daily/weekly Worker cron refreshes.

1. **Create the bucket (Western Europe) & connect `bologna-stats.valorous.dev`:**
   ```bash
   npx wrangler r2 bucket create bologna-stats --location=weur
   ```
   *(Binding `STATS` is already configured in `wrangler.jsonc`; set wildcard CORS `AllowedOrigins: ["*"]` and add a Cache Rule matching `http.host in {"bologna-stats.valorous.dev" "bologna-tiles.valorous.dev"}` with Edge TTL set to respect origin `Cache-Control`.)*
2. **Build & upload yearly JSON slices, weekday profiles, and weather from local SQLite / Open-Meteo:**
   ```bash
   # Optional local-only build first:
   npm run stats:build

   # Build & upload in parallel to R2 bucket `bologna-stats`:
   npm run stats:upload
   npm run stats:upload-weekdays
   npm run weather:upload
   ```
3. **Deploy the Worker & frontend** (`npm run deploy`).

### 8. Hands-Free Historical D1 Backfill (GitHub Actions)
To upload remaining historical days (2021–2025) automatically at `01:15 UTC` every night without leaving your computer on:
1. Create a Cloudflare API Token with **Account → D1 → Edit** permission.
2. Add two GitHub Repository Secrets (**Settings → Secrets and variables → Actions**):
   - `CLOUDFLARE_API_TOKEN`
   - `CLOUDFLARE_ACCOUNT_ID`
3. `.github/workflows/d1-backfill.yml` runs `npm run d1:backfill-step` nightly (<=28,000 missing rows / ~84k D1 writes per night) and automatically becomes a 2-second no-op once 2021–present is complete.

---

## Backend API & Caching Reference

| Endpoint | Methods | Description | Edge `Cache-Control` |
| :--- | :--- | :--- | :--- |
| `/api/health` | `GET` | Worker status, DB row counts, min/max date ranges | No cache |
| `/api/metadata` | `GET` | Available min/max dates for TimeMachine clamping | No cache |
| `/api/areas` | `GET`, `POST` | All 81 zones with centroids & polygon coordinates | 1h browser / 24h edge (`GET`) |
| `/api/crowding_attendance` | `GET ?date=`, `POST {date}` | Hourly crowding & attendance per zone for `YYYY-MM-DD` | 24h / 7d edge for historical dates (`>3d` old); 5m / 30m recent |
| `/api/movements` | `GET ?date=`, `POST {date}` | Hourly `tot_pass` & `percentile_50` OD matrix for `YYYY-MM-DD` | 24h / 7d edge for historical dates (`>3d` old); 5m / 30m recent |
| `/api/yearly` | `GET ?year=&slot=` | Fallback route for yearly rollups, weekday profiles & weather (prod clients read `bologna-stats.valorous.dev` directly) | 1h / 7d edge for past years; 30m / 12h current year |
| `/api/sync` | `POST` | Manual incremental sync (requires `Authorization: Bearer <SYNC_API_TOKEN>`) | No cache |

Frontend data is cached both in-memory per session **and** persistently across reloads in the browser's **Cache Storage API (`window.caches`, zero cookies)** — historical dates (`>4d` old) and past yearly rollups (`2021–2025`) are cached permanently locally, while recent days (`30m`), areas (`24h`), and current-year rollups (`6h`) refresh automatically. The app is also an installable **PWA** (`public/manifest.webmanifest` + `public/sw.js`) with an M3E install modal & delayed banner for Android, Desktop, and iOS Safari.

---

## Static Legal & Credits Pages (DRY, Store-Ready)

Standalone static HTML pages are generated automatically during `npm run build` via `staticLegalPagesPlugin()` in `vite.config.ts` and `src/frontend/i18n/legalPages.ts`, reusing the exact same bilingual copy from `src/frontend/i18n/en.ts` and `src/frontend/i18n/it.ts`:

| Live URL | Generated File | Purpose |
| :--- | :--- | :--- |
| `https://bolognawifimap.valorous.dev/privacy` | `dist/client/privacy.html` | GDPR-friendly Privacy Policy (required public URL for Google Play & App Store submissions) |
| `https://bolognawifimap.valorous.dev/terms` | `dist/client/terms.html` | Terms of use, All Rights Reserved source-available copyright notice, and GitHub Issues contact |
| `https://bolognawifimap.valorous.dev/thanks` | `dist/client/thanks.html` | Acknowledgements for Comune di Bologna Open Data, Regione Emilia-Romagna / AGEA, and open-source mapping tools |

- **100% DRY:** Edit any legal string once in `src/frontend/i18n/en.ts` and `src/frontend/i18n/it.ts`, run `npm run deploy`, and both the in-app `LegalModal` and the static HTML pages stay in sync.
- **Zero Worker cost & crawler-friendly:** Served directly from Cloudflare Static Assets (`HTTP 200 OK`) with both English and Italian embedded in raw HTML so JS-less store crawlers can read them directly, plus an M3E light/dark UI and EN/IT switcher for human visitors.
- **License:** Copyright © 2025–2026 Francesco Valentini — All Rights Reserved (source-available). See [`LICENSE`](./LICENSE).

---

## Useful npm Scripts Summary

| Command | Touches Remote CF? | Purpose |
| :--- | :--- | :--- |
| `npm run dev` | No (Local) | Unified local dev server (Vue HMR + Worker + local SQLite) |
| `npm run dev:backend` | No (Local) | Standalone local Wrangler Worker on `:8787` |
| `npm run db:init:local` | No (Local) | Apply `schema.sql` to local Wrangler SQLite |
| `npm run sync` | No (Local DB) | Full parallel backfill (2021–present) into local SQLite |
| `npm run sync:recent` | No (Local DB) | Incremental live sync into local SQLite |
| `npm run sync:dump` | No (Local) | Export local SQLite into daily ≤28k-row SQL batches |
| `npm run d1:status` | No (Local) | View daily remote D1 upload progress |
| `npm run typecheck` | No (Local) | Strict TypeScript check for backend & frontend |
| `npm run build` | No (Local) | Production build for Worker + static frontend |
| `npm run deploy` | Yes (Code/Assets) | Build & deploy Worker + frontend (0 D1 writes) |
| `npm run db:init:remote` | Yes (Remote D1) | Apply `schema.sql` to remote Cloudflare D1 |
| `npm run d1:upload` | Yes (Remote D1) | Upload next daily batch (~84k D1 writes) to remote D1 |
| `npm run d1:backfill-step` | Yes (Remote D1) | Automated nightly missing-date batch uploader (used by GitHub Actions) |
| `npm run tiles:build-satellite` | No (Local) | Build `satellite.pmtiles` + `satellite_hd.pmtiles` from AGEA 2023 WMS |
| `npm run tiles:upload` | Yes (Remote R2) | Upload local `data/tiles/*.pmtiles` to R2 (`bologna-tiles` root) |
| `npm run stats:build` | No (Local) | Build precompiled `data/stats/yearly/YYYY.json` rollups from local SQLite |
| `npm run stats:upload` | Yes (Remote R2) | Build & upload yearly JSON rollups to R2 bucket `bologna-stats` |
| `npm run routes:build` | No (Local + OSM) | Precompute shortest Bologna OSM street routes (`public/data/street-routes.json`) for Street Arteries & Hybrid O-D modes |

---

## Native Mobile Apps (Kotlin Multiplatform + Android + iOS)

The `mobile/` subfolder hosts native Android and iOS apps powered by a single shared **Kotlin Multiplatform (KMP)** core (`mobile/shared/`) talking to the same Cloudflare Worker & self-hosted `pmtiles://` tiles (`bologna-tiles.valorous.dev/*.pmtiles`):

- **`mobile/shared/`** — Shared KMP non-UI logic (`Models`, `GeoMath`, `ColorScale`, `StreetRouter`, `MapDataBuilder`, `MapStyleBuilder`, Ktor `BolognaApiClient` with persistent disk caching, bilingual EN/IT `Strings`, and reactive `BolognaMapStore`). Compiles to Android JVM and `BolognaShared.xcframework` (`iosArm64`, `iosSimulatorArm64`, `macosArm64`).
- **`mobile/android/`** — Native **Jetpack Compose M3E** app (`AGP 9.5.3`, `Kotlin 2.4.21`, `Compose BOM 2026.11.01`, `Material3 1.5.0`, `MapLibre Android 13.8.0`) with true `enableEdgeToEdge()` transparent status & gesture navigation bars over the map.
- **`mobile/ios/`** — Native **SwiftUI** app (iOS 17+ / iPadOS, Liquid Glass `.ultraThinMaterial`, `MapLibre` via SwiftPM) consuming `BolognaShared.xcframework`.

### Building Android (Android Studio)
1. Open **`mobile/`** directly in **Android Studio** (Android Studio reads `mobile/gradle/wrapper/gradle-wrapper.properties` and uses Gradle `9.6.0` automatically — or run `gradle wrapper --gradle-version 9.6.0` inside `mobile/` if you want `./gradlew` on the command line).
2. Sync Gradle and run the `:android` configuration on an emulator or physical Android device (or build via `./gradlew :android:assembleDebug`).

### Building iOS, iPadOS & macOS (Xcode)
`mobile/ios/` shares a single SwiftUI target supporting **iPhone**, **iPad**, and **Apple Silicon macOS (`My Mac (Designed for iPad)`)** with an automatic **Desktop layout** on macOS & iPad (floating left Details panel, centered 520pt Bottom Dock, and draggable bottom-right 3D compass).

1. Build the shared KMP Apple framework from `mobile/`:
   ```bash
   cd mobile
   ./gradlew :shared:assembleBolognaSharedDebugXCFramework
   # Or for Release:
   ./gradlew :shared:assembleBolognaSharedReleaseXCFramework
   ```
2. Generate the Xcode project with [XcodeGen](https://github.com/yonaskolb/XcodeGen) (`brew install xcodegen`):
   ```bash
   cd mobile/ios && xcodegen generate
   open BolognaWiFiMap.xcodeproj
   ```
3. In Xcode, select your Apple ID under **Signing & Capabilities → Team**, pick **iPhone**, **iPad**, or **My Mac (Designed for iPad)** in the top destination selector, and press **Cmd + R**!

---

## Roadmap

- **Phase 1 (Complete):** TypeScript + Vue 3 + SCSS + Hono + Cloudflare Workers/D1 + parallel backfill + daily cron + MapLibre GL JS + M3E UI + Helios-inspired TimeMachine & Bottom Dock + interactive Daily & Yearly charts.
- **Phase 2A (Complete):** Self-hosted Bologna vector streets + 3D buildings (`streets.pmtiles`) and 3D terrain DEM (`terrain.pmtiles`) on Cloudflare R2 (`bologna-tiles.valorous.dev`).
- **Phase 2B (Complete):** Self-hosted Regione Emilia-Romagna / AGEA 2023 20 cm/px hybrid satellite orthophotos (`satellite.pmtiles` + `satellite_hd.pmtiles`) with 3D buildings & terrain relief (zero Esri dependencies), plus `bologna-stats.valorous.dev` R2 precompiled yearly rollups (`max` + discrete `00`..`23`), weekday profiles, historical weather/AQI, and automated GitHub Actions historical D1 backfill.
- **Phase 3 (Complete):** English & Italian localization (`en.ts` / `it.ts`) with system-locale auto-detection, multiplatform M3E Date & Time Picker, OSM Street Arteries & Hybrid O-D routing, static legal pages, and removal of `./legacy`.
- **Phase 4 (In Progress):** Native mobile apps in `mobile/` — KMP shared core (`mobile/shared/`) + Jetpack Compose M3E Android app (`mobile/android/`) + Native SwiftUI iOS app (`mobile/ios/`).
