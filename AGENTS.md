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
