# Bologna Wi-Fi Map — Release Checklist

Pre-release verification checklist for launching **Bologna Wi-Fi Map v2.0.0** across **Web (Cloudflare Workers)**, **Google Play Store (Android)**, and **Apple App Store (iOS, iPadOS, and Apple Silicon macOS)**.

---

## 1. Backend, Data & Cloudflare Infrastructure

- [ ] **Verify D1 historical backfill completion:** Confirm the daily GitHub Actions workflow (`.github/workflows/d1-backfill.yml`) has loaded the full `2021-01-01` to latest archive in remote D1 (`npm run d1:status`), so all curated Notable Bologna Moments unlock automatically.
- [ ] **Verify R2 datasets & tiles:** Confirm `yearly/{2021..2026}/*.json`, `profiles/weekdays.json`, `weather/{2021..2026}.json`, and vector/satellite PMTiles are live and up to date in R2.
- [ ] **Verify Worker cron & WAF rules:**
  - Confirm daily scheduled Worker refresh updates D1, current-year R2 yearly stats, weekday profiles, and Open-Meteo weather/AQI cleanly without exceeding Cloudflare free-tier quotas.
  - Confirm WAF rules allow `/api/*` with `x-bologna-client` header from Web, Android, and iOS clients, and allow static `/.well-known/*` files with `Content-Type: application/json` and zero redirects.
- [ ] **Deploy latest Web + Worker build:**
  ```bash
  npm run typecheck
  npm run build
  npm run deploy
  ```
- [ ] **Verify Open Graph card & PWA metadata:** Test `https://bolognawifimap.valorous.dev/` in WhatsApp, Telegram, iMessage, LinkedIn, and Open Graph debuggers to confirm `public/og-card.png` (`1200×630`), title, and description render properly.

---

## 2. Verified Deep Links (Android App Links & iOS Universal Links)

Tapping a shared `https://bolognawifimap.valorous.dev/...` link opens the installed native app directly (without a browser chooser) once both domain association files are published under `public/.well-known/`:

### Android App Links (`public/.well-known/assetlinks.json`)
- [ ] Generate or retrieve the **SHA-256 certificate fingerprint** from your Play App Signing key (Google Play Console → *Setup → App signing*) and/or local upload keystore:
  ```bash
  keytool -list -v -keystore /path/to/release.keystore -alias bolognawifimap
  ```
- [ ] Create `public/.well-known/assetlinks.json`:
  ```json
  [
    {
      "relation": ["delegate_permission/common.handle_all_urls"],
      "target": {
        "namespace": "android_app",
        "package_name": "dev.valorous.bolognawifimap",
        "sha256_cert_fingerprints": [
          "REPLACE_WITH_PLAY_APP_SIGNING_SHA256_COLON_SEPARATED"
        ]
      }
    }
  ]
  ```
- [ ] Deploy and verify at `https://bolognawifimap.valorous.dev/.well-known/assetlinks.json` (HTTP 200, `application/json`, no redirect) and test on a real device via:
  ```bash
  adb shell pm get-app-links dev.valorous.bolognawifimap
  ```

### iOS / macOS Universal Links (`public/.well-known/apple-app-site-association`)
- [ ] In Xcode (`mobile/ios/BolognaWiFiMap.xcodeproj`), enable **Signing & Capabilities → + Capability → Associated Domains** and add:
  ```
  applinks:bolognawifimap.valorous.dev
  ```
- [ ] Create `public/.well-known/apple-app-site-association` (no `.json` extension):
  ```json
  {
    "applinks": {
      "details": [
        {
          "appIDs": ["REPLACE_WITH_APPLE_TEAM_ID.dev.valorous.bolognawifimap"],
          "components": [
            { "/": "/*" }
          ]
        }
      ]
    }
  }
  ```
- [ ] Ensure Cloudflare Workers serves `/.well-known/apple-app-site-association` with `Content-Type: application/json` (HTTP 200, no redirect) and verify with Apple's CDN validator (`https://app-site-association.cdn-apple.com/a/v1/bolognawifimap.valorous.dev`).

---

## 3. Direct Distribution via GitHub Releases (Zero Store Fees)

Before paying for Google Play ($25 one-time) or Apple Developer ($99/year), native packages can be published directly on **GitHub Releases** (`https://github.com/Val0rous/BolognaWiFiMap/releases`) and linked from `src/frontend/components/InstallModal.vue`.

### Android Direct `.apk` (Works Out of the Box)
- [ ] **Create & back up a release keystore:** Generate a release `.keystore` outside Git (never commit `.jks`/`.keystore` or passwords) and back it up safely in a password manager / encrypted backup. Keeping this key lets you push in-place updates for GitHub users and eases a future Google Play Store transition (you can reuse or import the same signing key later).
- [ ] **Wire release signing in `mobile/android/build.gradle.kts`:** Read keystore path/alias/passwords from an untracked local `keystore.properties` file or CI environment variables (GitHub Actions Secrets).
- [ ] **Build & smoke-test a release-signed `.apk`:**
  ```bash
  cd mobile && ./gradlew :android:assembleRelease
  ```
  Install the resulting signed `.apk` on a physical Android device to verify R8/ProGuard (`isMinifyEnabled = true`, `isShrinkResources = true`), MapLibre, Ktor, `kotlinx.serialization`, `MediaCodec`/`MediaMuxer`, and `FileProvider`.
- [ ] **Attach `.apk` to GitHub Releases:** Upload the signed `.apk` (e.g. `BolognaWiFiMap-android.apk` for stable `/releases/latest/download/` links, or versioned filenames) to the `Val0rous/BolognaWiFiMap` GitHub Release. Any Android user can download it from the Install dialog, allow browser installs, and run the full native app immediately.
- [ ] **Enable Android App Links even without Play Store:** Add your release keystore's SHA-256 fingerprint to `public/.well-known/assetlinks.json` (see Section 2 above). Shared `https://bolognawifimap.valorous.dev/...` URLs will then open directly into the GitHub-installed `.apk`.

### iOS Direct `.ipa` (Unsigned — Sideload Only)
- [ ] **Understand Apple's distribution limits:** Regular iPhones/iPads cannot install a `.ipa` tapped in Safari (Safari only saves it to the Files app). Even EU direct web distribution and AltStore PAL require a paid $99/year Apple Developer Program membership plus Apple notarization.
- [ ] **Build & attach an unsigned `.ipa` for sideloaders:** Archive with `CODE_SIGNING_ALLOWED=NO` (linking the Release XCFramework from `./gradlew :shared:assembleBolognaSharedReleaseXCFramework`), package `Payload/BolognaWiFiMap.app` into `BolognaWiFiMap-ios-unsigned.ipa`, and upload it to GitHub Releases for users who sideload via **AltStore, SideStore, Sideloadly, or TrollStore**.
- [ ] **Keep PWA as the primary iOS path:** For regular iOS users without sideloading tools, **Web App (PWA — Add to Home Screen)** remains the smoothest zero-cost install option.
- [ ] **macOS / Apple Silicon note:** Because `mobile/ios/BolognaWiFiMap.xcodeproj` currently uses `SUPPORTS_MAC_DESIGNED_FOR_IPHONE_IPAD = YES` (App Store iPad compatibility), an unsigned iOS `.ipa` will **not** launch directly on macOS either. A sideloading store is *not* needed on macOS if you later ship a native **macOS / Mac Catalyst `.dmg`** (unsigned Mac apps only need a one-time Gatekeeper *System Settings → Privacy & Security → Open Anyway* click, with no 7-day re-signing). Until a standalone Mac `.dmg` or App Store build exists, macOS users should install the **Web App (PWA)** (Safari *File → Add to Dock* or Chrome/Edge).

### Publishing Options & Automation
- [ ] **Choose link style in `InstallModal.vue`:**
  - **Direct 1-tap download:** Keep stable asset filenames across releases (`BolognaWiFiMap-android.apk` and `BolognaWiFiMap-ios-unsigned.ipa`) so the buttons can link directly to `https://github.com/Val0rous/BolognaWiFiMap/releases/latest/download/BolognaWiFiMap-android.apk` and `.../BolognaWiFiMap-ios-unsigned.ipa`.
  - **Release page link:** Link to `https://github.com/Val0rous/BolognaWiFiMap/releases/latest` if you prefer showing changelog notes, SHA-256 checksums, and both files on GitHub.
- [ ] **Choose packaging workflow (GitHub Actions vs. local Mac build):**
  - **GitHub Actions (`.github/workflows/release-mobile.yml`):**
    - **Trigger:** Runs **only** when pushing a version tag (`on: push: tags: ['v*']`, e.g. `git tag v2.0.0 && git push origin v2.0.0`) or manually via `workflow_dispatch` — never on normal commits/pushes to `main`.
    - **Parallel jobs:**
      1. `android` (`ubuntu-latest`): decodes the base64-encoded release keystore from GitHub Secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`), runs `./gradlew :android:assembleRelease`, and uploads `BolognaWiFiMap-android.apk` as a workflow artifact.
      2. `ios` (`macos-latest`): builds the Release XCFramework (`./gradlew :shared:assembleBolognaSharedReleaseXCFramework`), builds the app with `xcodebuild ... CODE_SIGNING_ALLOWED=NO`, zips `Payload/BolognaWiFiMap.app` into `BolognaWiFiMap-ios-unsigned.ipa`, and uploads it as a workflow artifact.
      3. `release`: creates/updates the GitHub Release for the pushed tag and attaches both assets (with auto-generated release notes). Keep all `actions/*` on current major versions.
    - **Runner cost note (Public vs. Private repo):** On a **public** repository, both `ubuntu-latest` and `macos-latest` runners are **100% free** with unlimited minutes. On a **private** repository, `macos-latest` counts at a **10× minute multiplier** against GitHub's 2,000 free monthly minutes (e.g. a 12-minute macOS build uses 120 minutes), so if the repo stays private it is cheaper to build the `.ipa` locally on your Mac and upload it manually.
  - **Local scripts on Mac:** Build both packages locally if you prefer keeping your Android release keystore strictly off GitHub Secrets (or while the repo is private), then attach the `.apk` and `.ipa` to the GitHub Release manually (or via `gh release create`).
- [ ] **Tag-driven versioning (no unintended auto-bumps):**
  - Nothing increments automatically on normal pushes.
  - When cutting a release tag `vX.Y.Z` (e.g. `v2.0.0`, `v2.0.1`, `v2.1.0`), CI strips the leading `v` to derive `X.Y.Z` and computes a strictly increasing integer build code `X * 10000 + Y * 100 + Z` (`v2.0.0` → `20000`, `v2.0.1` → `20001`, `v2.1.0` → `21000`).
  - Pass those values into Gradle (`-PappVersionName=X.Y.Z -PappVersionCode=20001` read in `mobile/android/build.gradle.kts`, falling back to the hardcoded defaults for local dev builds) and into `xcodebuild` (`MARKETING_VERSION=X.Y.Z CURRENT_PROJECT_VERSION=20001`) so Android always treats each new GitHub `.apk` as a clean in-place upgrade over the previous release without needing a manual bump commit first.

### Web Install Dialog (`InstallModal.vue`) Rollout
Once the first GitHub Release assets are live:
- [ ] Keep **Web App (PWA)** first as the primary recommended option (especially on iOS and desktop).
- [ ] Add an **Android (`.apk`)** direct download `.option-card` in `src/frontend/components/InstallModal.vue` linking to the GitHub Release `.apk` (and ensure non-Chromium Android browsers like Firefox can still open the Install dialog).
- [ ] Add an **iOS (`.ipa`)** `.option-card` clearly badged for sideloading (**AltStore / SideStore**), **hidden on iOS behind an opt-in checkbox** (e.g. *"I'm using a sideloading store (AltStore / SideStore)"* with EN & IT copy) so regular iOS visitors are not confused by a `.ipa` file Safari cannot install. (This checkbox gating is not needed if a native macOS `.dmg` download is added later.)

---

## 4. Android Release (Google Play Store — Future)

- [ ] **Release signing config:** Configure upload keystore properties outside Git (never commit `.jks`/`.keystore` or passwords; keep secrets out of `git status`). If migrating from GitHub Releases `.apk`, reuse the same release keystore as your Play App Signing key if you want seamless continuity, or document that Play Store installs use a separate signature.
- [ ] **Version bump:** Update `versionCode` and `versionName` in `mobile/android/build.gradle.kts` (`applicationId = "dev.valorous.bolognawifimap"`).
- [ ] **R8 / ProGuard verification:** Build and install a real minified release APK/AAB on a physical Android device to verify MapLibre, Ktor, `kotlinx.serialization`, `MediaCodec`/`MediaMuxer`, and `FileProvider` survive `isMinifyEnabled = true` and `isShrinkResources = true`:
  ```bash
  cd mobile && ./gradlew :android:bundleRelease
  ```
- [ ] **Google Play Console metadata (EN & IT):**
  - App name: **Bologna Wi-Fi Map** (always hyphenated **Wi-Fi**).
  - Short & full descriptions in English and Italian; clearly note that data is aggregated, anonymous municipal open data published with a multi-day delay (not live surveillance).
  - Privacy Policy URL: `https://bolognawifimap.valorous.dev/privacy.html`.
  - Data Safety form: **No personal data collected, no tracking, no third-party ads/SDKs** (only anonymous network requests to `bolognawifimap.valorous.dev` and map tile servers).
  - Upload phone + 7"/10" tablet screenshots (Light & Dark themes, 2D + 3D Skyline, Street Arteries, Weather/AQI, Share Snapshot) and feature graphic (`1024×500`).
  - Complete Content Rating questionnaire & target audience declarations.

---

## 5. iOS, iPadOS & Apple Silicon macOS Release (Apple App Store — Future)

- [ ] **Build release XCFramework:**
  ```bash
  cd mobile && ./gradlew :shared:assembleBolognaSharedReleaseXCFramework
  ```
  Verify `mobile/ios/BolognaWiFiMap.xcodeproj` links the **Release** XCFramework for Archive/Release configurations (not Debug).
- [ ] **Bundle ID, signing & version:** Verify `PRODUCT_BUNDLE_IDENTIFIER = dev.valorous.bolognawifimap`, `MARKETING_VERSION`, `CURRENT_PROJECT_VERSION`, Automatic/Release provisioning, and `applinks:bolognawifimap.valorous.dev` entitlement.
- [ ] **Info.plist & Privacy Manifest (`PrivacyInfo.xcprivacy`):**
  - Confirm `PrivacyInfo.xcprivacy` declares required-reason APIs used by the app/Ktor/MapLibre (e.g. `UserDefaults` `CA92.1` for persisted settings/camera).
  - Verify `NSPhotoLibraryAddUsageDescription` if saving exported PNG snapshots or MP4 timelapses to Photos via the system Share Sheet.
  - Verify `ITSAppUsesNonExemptEncryption = false` (standard HTTPS only) to avoid export-compliance prompts on every TestFlight build.
- [ ] **Archive & TestFlight:** Archive in Xcode (`Product → Archive`), upload to App Store Connect, and smoke-test on physical iPhone, iPad, and Apple Silicon Mac via TestFlight.
- [ ] **App Store Connect metadata (EN & IT):**
  - Bilingual English & Italian titles, subtitles, keywords, and descriptions (always hyphenated **Wi-Fi**, copyright **© 2025–2026 Francesco Valentini — All Rights Reserved**, source-available — never "open-source").
  - Privacy Policy URL (`https://bolognawifimap.valorous.dev/privacy.html`) and Support URL.
  - App Privacy nutrition label: **Data Not Collected**.
  - Upload 6.9"/6.5" iPhone, 13" iPad, and macOS screenshots.

---

## 6. Pre-Launch Functional Smoke Tests (Web, Android, iOS)

- [ ] **Cold start & persistence:** Fresh install starts on `Areas` view at Bologna center; changing settings (theme, 12/24h, movement mode, place labels, camera position) persists cleanly across restart.
- [ ] **All 5 views & 3D mode:** Verify `Areas`, `Crowding`, `Attendance`, `Movements`, and `Medians` in Light/Dark themes and Streets/Terrain/Satellite styles, plus 2D/3D toggle and 3D prism tap hit-testing.
- [ ] **Date Picker & Notable Moments:** Switch between `Calendar` and `Moments`, confirm available moments jump cleanly to `(view, date, hour)`, and verify moments outside loaded D1 dates appear grayed out and untappable.
- [ ] **Weather & AQI sheet:** Tap the weather/AQI chip, tap hourly tiles and AQI bars, confirm interpolation and 12h/24h labels match settings.
- [ ] **Deep links & Sharing:**
  - Open a shared `/@lat,lon,zoom?...` link cold and warm on Web, Android, and iOS; verify view, date, time, selection, style, and `&3d=true` restore accurately.
  - Export an enhanced **PNG snapshot** (both with and without place labels) and verify WhatsApp/Telegram/Files sharing.
  - Export a **Timelapse video** in both **Full day** and **Custom hour interval** modes (both Raw hourly and Interpolated) and verify playback in Photos/Files and social apps.
- [ ] **Offline & error resilience:** Toggle airplane mode and verify cached days/weather still display and missing dates show the styled snackbar cleanly without crashes.
