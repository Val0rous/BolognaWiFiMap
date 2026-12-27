# Bologna Wi-Fi Map — Agent Guidelines

## Multi-Platform UI Parity (Mandatory)
This repository hosts **Web** (`src/frontend/`), **Android** (`mobile/android/`, Jetpack Compose M3E), **iOS** (`mobile/ios/`, native SwiftUI), and shared **Kotlin Multiplatform** non-UI logic (`mobile/shared/`), all backed by a single Cloudflare Worker (`src/backend/`).

- **Any UI or user-facing feature change MUST be kept in sync across all three frontends: Web, Android, and iOS.**
- Shared domain models, API client, caching, interpolation, Haversine/street-route math, and state logic belong in `mobile/shared/` (never duplicated across Android and iOS).

## Copy & Branding Standards
- Always spell **Wi-Fi** with a hyphen in all user-facing text (never `WiFi` outside URLs, repo names, or technical identifiers).
- Keep all user-facing text bilingual (**English** and **Italian**).
- Avoid em-dashes (`—`) and semicolons (`;`) in user-facing copy — use natural periods, commas, or colons.
- Copyright & License: **© 2025–2026 Francesco Valentini — All Rights Reserved (source-available)**. Never label the project "open-source".

## Operational Boundaries
- Never read `secrets.properties`.
- Never run remote Cloudflare mutations/deploys (`wrangler deploy`, `wrangler r2 ... --remote`, `wrangler d1 ... --remote`, `wrangler login`) or `git push` directly — always verify locally (`npm run typecheck`, `npm run build`, Gradle/Xcode builds) and provide exact commands for the user to run.

## Cloudflare Free-Tier & SQLite Guardrails
Proactively audit and flag these constraints whenever modifying D1 queries, Worker routes, cron jobs, client caches, or GitHub Actions:
- **Avoid SQLite `MIN` + `MAX` planner traps:** Never combine `MIN(col)` and `MAX(col)` in the same `SELECT ... FROM table` — SQLite disables its B-tree index boundary shortcut and performs a full table scan. Always split them into separate scalar subqueries (`SELECT (SELECT MIN(col) FROM t), (SELECT MAX(col) FROM t)`) and check query plans (`EXPLAIN QUERY PLAN`) on large tables.
- **Enforce actual edge caching + `Cache-Control` on every read-only GET route:** Setting `Cache-Control: s-maxage=...` on a Custom Domain Worker has no edge effect unless `hono/cache` (or a Cache Rule) is wired onto the route. Never stamp long `s-maxage` values onto empty/pre-publish/pre-backfill responses.
- **Protect D1 Free-tier quotas & Worker 10ms CPU budget:** Keep daily D1 reads well below 5M/day and writes below 100k/day (remember 1 row insert with a `UNIQUE` index + `AUTOINCREMENT` = ~3 D1 writes). Consolidate cron scans into single-pass queries, skip redundant area/rollup refreshes unless new data landed or on weekly windows, and deduplicate concurrent in-flight API calls across Web and KMP with sync-window-aligned client cache TTLs (`06:15` / `09:45 UTC`).
- **Keep GitHub Actions runners current:** Avoid deprecated Node.js runtimes and outdated `actions/*` major versions when authoring or updating workflows.
