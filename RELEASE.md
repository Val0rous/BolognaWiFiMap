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

## 3. Android Release (Google Play Store)

- [ ] **Release signing config:** Configure upload keystore properties outside Git (never commit `.jks`/`.keystore` or passwords; keep secrets out of `git status`).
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

## 4. iOS, iPadOS & Apple Silicon macOS Release (Apple App Store)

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

## 5. Pre-Launch Functional Smoke Tests (Web, Android, iOS)

- [ ] **Cold start & persistence:** Fresh install starts on `Areas` view at Bologna center; changing settings (theme, 12/24h, movement mode, place labels, camera position) persists cleanly across restart.
- [ ] **All 5 views & 3D mode:** Verify `Areas`, `Crowding`, `Attendance`, `Movements`, and `Medians` in Light/Dark themes and Streets/Terrain/Satellite styles, plus 2D/3D toggle and 3D prism tap hit-testing.
- [ ] **Date Picker & Notable Moments:** Switch between `Calendar` and `Moments`, confirm available moments jump cleanly to `(view, date, hour)`, and verify moments outside loaded D1 dates appear grayed out and untappable.
- [ ] **Weather & AQI sheet:** Tap the weather/AQI chip, tap hourly tiles and AQI bars, confirm interpolation and 12h/24h labels match settings.
- [ ] **Deep links & Sharing:**
  - Open a shared `/@lat,lon,zoom?...` link cold and warm on Web, Android, and iOS; verify view, date, time, selection, style, and `&3d=true` restore accurately.
  - Export an enhanced **PNG snapshot** (both with and without place labels) and verify WhatsApp/Telegram/Files sharing.
  - Export a **Timelapse video** in both **Full day** and **Custom hour interval** modes (both Raw hourly and Interpolated) and verify playback in Photos/Files and social apps.
- [ ] **Offline & error resilience:** Toggle airplane mode and verify cached days/weather still display and missing dates show the styled snackbar cleanly without crashes.
