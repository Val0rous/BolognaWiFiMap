<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch, watchEffect } from "vue";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
  WeekdayArcsPayload,
  WeekdayZonesPayload,
  YearlyStatsCache,
  YearlyStatsSlot,
  YearlyWeatherPayload,
} from "@shared/types";
import TopBar from "@/components/TopBar.vue";
import MapView from "@/components/Map.vue";
import BottomDock, { type DockSnackbar } from "@/components/BottomDock.vue";
import BottomSheet from "@/components/BottomSheet.vue";
import SettingsModal from "@/components/SettingsModal.vue";
import OpenDataModal from "@/components/OpenDataModal.vue";
import WeatherModal from "@/components/WeatherModal.vue";
import ShareModal from "@/components/ShareModal.vue";
import ZoneSearchModal from "@/components/ZoneSearchModal.vue";
import DateTimePickerModal from "@/components/DateTimePickerModal.vue";
import GuideModal from "@/components/GuideModal.vue";
import InstallBanner from "@/components/InstallBanner.vue";
import InstallModal from "@/components/InstallModal.vue";
import LegalModal, { type LegalTab } from "@/components/LegalModal.vue";
import View, { type ViewType } from "@/utils/views";
import Maps, { type MapsType } from "@/utils/maps";
import {
  applyDeepLinkSettingOverride,
  isContinuousTime,
  loadSavedMapCamera,
  settings,
} from "@/utils/settings";
import {
  buildCanonicalShareUrl,
  buildDeepLinkRelativePath,
  parseDeepLink,
  type DeepLinkCamera,
} from "@/utils/deepLink";
import {
  buildSnapshotFilename,
  renderEnhancedSnapshot,
  type SnapshotMeta,
} from "@/utils/snapshot";
import {
  isTimelapseRecordingSupported,
  recordMapTimelapse,
  type TimelapseRangeMode,
} from "@/utils/timelapse";
import type { LoadedDateBounds, NotableMoment } from "@/utils/notableMoments";
import { isBottomSheetSurfaceActive, isDark } from "@/utils/theme";
import { isInstallModalOpen } from "@/utils/pwa";
import {
  calculateDate,
  dateHourToEpochMs,
  formatClockTime,
  formatClockTimeAmPm,
  formatDurationSeconds,
  getCurrentTime,
  getLatestExpectedDate,
  sampleHourlyMedian,
  sampleHourlyValue,
} from "@/utils/utils";
import {
  fetchAreas,
  fetchCrowdingAttendance,
  fetchMetadata,
  fetchMovements,
  fetchWeekdayArcProfiles,
  fetchWeekdayZoneProfiles,
  fetchYearlyStats,
  fetchYearlyWeather,
} from "@/scripts/api";
import { buildDailyWeatherDetail, sampleActiveWeather } from "@/utils/weather";
import { computeZoneTravelTime, type SelectedMovement } from "@/scripts/polygons";
import { AREA_SCALE_REF } from "@/scripts/mapOptionsFactory";
import { intlLocale, t } from "@/i18n";

function legalTabFromPath(pathname: string): LegalTab | null {
  const clean = pathname.replace(/\/+$/, "").toLowerCase();
  if (clean === "/privacy") return "privacy";
  if (clean === "/terms" || clean === "/license") return "terms";
  if (clean === "/thanks" || clean === "/acknowledgements") return "thanks";
  return null;
}

function pathForLegalTab(tab: LegalTab): string {
  return tab === "privacy" ? "/privacy" : tab === "terms" ? "/terms" : "/thanks";
}

const initialLegalTab =
  typeof window !== "undefined" ? legalTabFromPath(window.location.pathname) : null;

const expectedCrowdingLatest = getLatestExpectedDate("crowding");
const expectedMovementsLatest = getLatestExpectedDate("movements");

// Parse incoming Google Maps-style deep link (`/@lat,lon,zoomz?view=...&date=...&time=...`) before initializing refs
const initialDeepLink =
  typeof window !== "undefined" && initialLegalTab === null
    ? parseDeepLink(window.location.pathname, window.location.search, expectedCrowdingLatest)
    : null;

if (initialDeepLink && (initialDeepLink.mapStyle !== undefined || initialDeepLink.skyline3d !== undefined)) {
  applyDeepLinkSettingOverride({
    mapStyle: initialDeepLink.mapStyle,
    skyline3d: initialDeepLink.skyline3d,
  });
}

const initialResolvedView: ViewType =
  initialDeepLink?.view ??
  (initialDeepLink?.fromId && initialDeepLink?.toId ? View.Movements : View.Areas);

const view = ref<ViewType>(initialResolvedView);

// Sync active view onto <html data-view="..."> so M3E accents (Install button, Settings, modals) adapt dynamically
watchEffect(() => {
  document.documentElement.dataset["view"] = view.value.toLowerCase();
});
const GUIDE_SEEN_KEY = "bwfm-guide-seen";
const hasSeenGuide = (): boolean => {
  try {
    return localStorage.getItem(GUIDE_SEEN_KEY) === "1";
  } catch {
    return false;
  }
};

const maps = ref<MapsType>(settings.mapStyle);
watch(maps, (nextStyle) => {
  settings.mapStyle = nextStyle;
});
const isSettingsOpen = ref(false);
const isOpenDataOpen = ref(false);
const isWeatherOpen = ref(false);
const isShareOpen = ref(false);
const isZoneSearchOpen = ref(false);
const isYearlyHourPickerOpen = ref(false);
const isLegalOpen = ref(initialLegalTab !== null);
const legalTab = ref<LegalTab>(initialLegalTab ?? "privacy");
const isGuideOpen = ref(initialLegalTab === null && initialDeepLink === null && !hasSeenGuide());
const guideInitialTab = ref<"guide" | "about">("guide");

const openGuideModal = (tab: "guide" | "about" = "guide") => {
  guideInitialTab.value = tab;
  isGuideOpen.value = true;
};

const handleOpenAboutFromSettings = () => {
  isSettingsOpen.value = false;
  openGuideModal("about");
};

const openLegalModal = (tab: LegalTab) => {
  isGuideOpen.value = false;
  isSettingsOpen.value = false;
  legalTab.value = tab;
  isLegalOpen.value = true;
  if (typeof window !== "undefined") {
    const nextPath = pathForLegalTab(tab);
    if (window.location.pathname !== nextPath) {
      window.history.replaceState({}, "", nextPath);
    }
  }
};

const handleLegalTabChange = (tab: LegalTab) => {
  legalTab.value = tab;
  if (typeof window !== "undefined") {
    const nextPath = pathForLegalTab(tab);
    if (window.location.pathname !== nextPath) {
      window.history.replaceState({}, "", nextPath);
    }
  }
};

const handleCloseLegal = () => {
  isLegalOpen.value = false;
  if (typeof window !== "undefined" && legalTabFromPath(window.location.pathname)) {
    syncUrlNow();
  }
};

const handlePopState = () => {
  const tab = legalTabFromPath(window.location.pathname);
  if (tab) {
    legalTab.value = tab;
    isLegalOpen.value = true;
  } else {
    isLegalOpen.value = false;
  }
};

const handleCloseGuide = () => {
  isGuideOpen.value = false;
  try {
    localStorage.setItem(GUIDE_SEEN_KEY, "1");
  } catch {
    // Ignore storage errors
  }
};

// Respect Bologna's daily publish schedule (Europe/Rome calendar day, published ~09:30–10:00 UTC):
// - Crowding / Attendance: 2 days ago (3 between Rome midnight and publish)
// - Overview / Movements / Travel time: 3 days ago (4 between Rome midnight and publish) so all 4 metrics are populated
const minDate = ref<string>("2021-01-01");
const loadedCrowdingMin = ref<string | null>(null);
const loadedMovementsMin = ref<string | null>(null);
const maxCrowdingDate = ref<string | null>(null);
const maxMovementsDate = ref<string | null>(null);

const loadedDateBounds = computed<LoadedDateBounds>(() => ({
  crowdingMin: loadedCrowdingMin.value,
  crowdingMax: maxCrowdingDate.value,
  movementsMin: loadedMovementsMin.value,
  movementsMax: maxMovementsDate.value,
}));
const hasInitialDeepLinkDate = Boolean(initialDeepLink?.date);
const date = ref<string>(
  initialDeepLink?.date ??
    (initialResolvedView === View.Areas ||
    initialResolvedView === View.Movements ||
    initialResolvedView === View.Medians
      ? expectedMovementsLatest
      : expectedCrowdingLatest)
);

const latestDate = computed<string>(() => {
  if (view.value === View.Areas) {
    if (maxCrowdingDate.value && maxMovementsDate.value) {
      return maxCrowdingDate.value <= maxMovementsDate.value
        ? maxCrowdingDate.value
        : maxMovementsDate.value;
    }
    return maxMovementsDate.value ?? maxCrowdingDate.value ?? expectedMovementsLatest;
  }
  if (view.value === View.Movements || view.value === View.Medians) {
    return maxMovementsDate.value ?? expectedMovementsLatest;
  }
  return maxCrowdingDate.value ?? expectedCrowdingLatest;
});

const maxDate = computed<string>(() => {
  const candidates = [
    expectedCrowdingLatest,
    maxCrowdingDate.value,
    maxMovementsDate.value,
  ].filter((d): d is string => Boolean(d));
  return candidates.sort()[candidates.length - 1] ?? expectedCrowdingLatest;
});

// Default time & reset target = exact current local time when Interpolated + Continuous, else HH:00
const initialTime = getCurrentTime(isContinuousTime.value);
const latestHour = ref<number>(initialTime.hour);
const latestMinute = ref<number>(initialTime.minute);
const hour = ref<number>(initialDeepLink?.hour ?? initialTime.hour);
const minute = ref<number>(
  initialDeepLink?.minute !== undefined
    ? isContinuousTime.value
      ? initialDeepLink.minute
      : 0
    : initialTime.minute
);
const timeMachineRange = ref<"Day" | "Year">(initialDeepLink?.range ?? "Day");

const savedCameraFallback = loadSavedMapCamera();
const initialMapCamera: DeepLinkCamera = initialDeepLink?.camera ?? {
  lat: savedCameraFallback.lat,
  lon: savedCameraFallback.lon,
  zoom: savedCameraFallback.zoom,
  bearing: 0,
};
const currentCamera = ref<DeepLinkCamera>({ ...initialMapCamera });

// Shared reactive data caches (in-memory per session)
const areas = ref<Area[]>([]);
const crowding = ref<CrowdingByDate>({});
const attendance = ref<AttendanceByDate>({});
const movements = ref<MovementsByDate>({});
const medians = ref<MediansByDate>({});
const yearlyStats = ref<YearlyStatsCache>({});
const yearlySlotMode = ref<"max" | "hour">("max");
const isBootLoading = ref(true);
const loadingDates = ref<Set<string>>(new Set());
const loadingYearlyKeys = ref<Set<string>>(new Set());
const failedDates = ref<Set<string>>(new Set());

const activeYear = computed(() => Number.parseInt(date.value.slice(0, 4), 10) || 2026);
// Always discrete integer hour ("00".."23") or "max" — interpolation is never used for yearly rollups
const activeYearlySlot = computed<YearlyStatsSlot>(() =>
  yearlySlotMode.value === "max"
    ? "max"
    : (String(hour.value).padStart(2, "0") as YearlyStatsSlot)
);
const activeYearStats = computed(
  () =>
    yearlyStats.value[`${activeYear.value}:${activeYearlySlot.value}`] ??
    yearlyStats.value[`${activeYear.value}:max`] ??
    null
);
const isActiveYearlyLoading = computed(() =>
  loadingYearlyKeys.value.has(`${activeYear.value}:${activeYearlySlot.value}`)
);
const isAppLoading = computed(
  () =>
    isBootLoading.value ||
    loadingDates.value.has(date.value) ||
    isActiveYearlyLoading.value
);

// Selection state for M3E Bottom Sheet (declared before activity curves so TimeMachine mirrors Details!)
const mapViewRef = ref<InstanceType<typeof MapView> | null>(null);
const selectedAreaId = ref<string | null>(null);
const selectedMovement = ref<SelectedMovement | null>(null);
const hasSelection = computed(
  () => selectedAreaId.value !== null || selectedMovement.value !== null
);

// Keep Android gesture nav pill / system bar matched to open bottom sheets & modals
watchEffect(() => {
  isBottomSheetSurfaceActive.value =
    hasSelection.value ||
    isSettingsOpen.value ||
    isOpenDataOpen.value ||
    isWeatherOpen.value ||
    isShareOpen.value ||
    isZoneSearchOpen.value ||
    isYearlyHourPickerOpen.value ||
    isGuideOpen.value ||
    isLegalOpen.value ||
    isInstallModalOpen.value;
});

const activeViewAccentHex = computed(() => {
  switch (view.value) {
    case View.Crowding:
      return isDark.value ? "#FFB74D" : "#FB8C00";
    case View.Attendance:
      return isDark.value ? "#EF6C6A" : "#E53935";
    case View.Movements:
      return isDark.value ? "#B39DDB" : "#673AB7";
    case View.Medians:
      return isDark.value ? "#F48FB1" : "#D81B60";
    default:
      return isDark.value ? "#64B5F6" : "#1E88E5";
  }
});

// Merged normalized yearly activity points (epochMs -> 0..1) matching the selected area/route (or city-wide).
const yearlyActivity = computed<{ epochMs: number; value: number }[]>(() => {
  const slot = activeYearlySlot.value;
  const suffix = `:${slot}`;
  const loadedYears = Object.keys(yearlyStats.value)
    .filter((k) => k.endsWith(suffix))
    .map((k) => Number.parseInt(k.slice(0, -suffix.length), 10))
    .filter((y) => Number.isInteger(y))
    .sort((a, b) => a - b);

  const selZone = selectedAreaId.value;
  const selMov = selectedMovement.value;
  const rawPoints: { epochMs: number; value: number }[] = [];
  let peak = 0;

  for (const yr of loadedYears) {
    const payload = yearlyStats.value[`${yr}:${slot}`];
    if (!payload) continue;

    if (selMov && payload.pairs) {
      const p = payload.pairs[`${selMov.fromId}|${selMov.toId}`];
      if (!p) continue;
      for (let i = 0; i < payload.dates.length; i++) {
        const v = view.value === View.Medians ? (p.m[i] ?? 0) : (p.p[i] ?? 0);
        if (v <= 0) continue;
        if (v > peak) peak = v;
        rawPoints.push({
          epochMs: Date.parse(`${payload.dates[i]}T12:00:00Z`),
          value: v,
        });
      }
    } else if (selZone) {
      if (view.value === View.Medians && payload.pairs) {
        const n = payload.dates.length;
        const wSum = new Float64Array(n);
        const wTot = new Float64Array(n);
        for (const [key, ps] of Object.entries(payload.pairs)) {
          const sep = key.indexOf("|");
          if (sep <= 0) continue;
          const fId = key.slice(0, sep);
          const tId = key.slice(sep + 1);
          if (fId !== selZone && tId !== selZone) continue;
          const len = Math.min(n, ps.m.length);
          for (let i = 0; i < len; i++) {
            const m = ps.m[i] ?? 0;
            if (m <= 0) continue;
            const p = ps.p[i] ?? 0;
            const w = p > 0 ? p : 1;
            wSum[i] = (wSum[i] ?? 0) + m * w;
            wTot[i] = (wTot[i] ?? 0) + w;
          }
        }
        for (let i = 0; i < n; i++) {
          const wt = wTot[i] ?? 0;
          if (wt <= 0) continue;
          const v = (wSum[i] ?? 0) / wt;
          if (v <= 0) continue;
          if (v > peak) peak = v;
          rawPoints.push({
            epochMs: Date.parse(`${payload.dates[i]}T12:00:00Z`),
            value: v,
          });
        }
      } else {
        const z = payload.zones[selZone];
        if (!z) continue;
        for (let i = 0; i < payload.dates.length; i++) {
          const v =
            view.value === View.Areas
              ? 0.5 * ((z.c[i] ?? 0) / AREA_SCALE_REF.Crowding) +
                0.5 * ((z.a[i] ?? 0) / AREA_SCALE_REF.Attendance)
              : view.value === View.Attendance
                ? (z.a[i] ?? 0)
                : view.value === View.Movements
                  ? (z.in[i] ?? 0) + (z.out[i] ?? 0)
                  : (z.c[i] ?? 0);
          if (v <= 0) continue;
          if (v > peak) peak = v;
          rawPoints.push({
            epochMs: Date.parse(`${payload.dates[i]}T12:00:00Z`),
            value: v,
          });
        }
      }
    } else if (view.value === View.Medians && payload.pairs) {
      const n = payload.dates.length;
      const wSum = new Float64Array(n);
      const wTot = new Float64Array(n);
      for (const ps of Object.values(payload.pairs)) {
        const len = Math.min(n, ps.m.length);
        for (let i = 0; i < len; i++) {
          const m = ps.m[i] ?? 0;
          if (m <= 0) continue;
          const p = ps.p[i] ?? 0;
          const w = p > 0 ? p : 1;
          wSum[i] = (wSum[i] ?? 0) + m * w;
          wTot[i] = (wTot[i] ?? 0) + w;
        }
      }
      for (let i = 0; i < n; i++) {
        const wt = wTot[i] ?? 0;
        if (wt <= 0) continue;
        const v = (wSum[i] ?? 0) / wt;
        if (v <= 0) continue;
        if (v > peak) peak = v;
        rawPoints.push({
          epochMs: Date.parse(`${payload.dates[i]}T12:00:00Z`),
          value: v,
        });
      }
    } else if (view.value === View.Areas) {
      for (let i = 0; i < payload.dates.length; i++) {
        const v =
          0.5 * ((payload.city.crowding[i] ?? 0) / AREA_SCALE_REF.Crowding) +
          0.5 * ((payload.city.attendance[i] ?? 0) / AREA_SCALE_REF.Attendance);
        if (v <= 0) continue;
        if (v > peak) peak = v;
        rawPoints.push({
          epochMs: Date.parse(`${payload.dates[i]}T12:00:00Z`),
          value: v,
        });
      }
    } else {
      const series =
        view.value === View.Attendance
          ? payload.city.attendance
          : view.value === View.Movements
            ? payload.city.movements
            : payload.city.crowding;

      for (let i = 0; i < payload.dates.length; i++) {
        const v = series[i] ?? 0;
        if (v <= 0) continue;
        if (v > peak) peak = v;
        rawPoints.push({
          epochMs: Date.parse(`${payload.dates[i]}T12:00:00Z`),
          value: v,
        });
      }
    }
  }

  if (peak <= 0) return [];
  rawPoints.sort((a, b) => a.epochMs - b.epochMs);
  return rawPoints.map((p) => ({ epochMs: p.epochMs, value: p.value / peak }));
});

const loadDateData = async (targetDate: string) => {
  const nextSet = new Set(loadingDates.value);
  nextSet.add(targetDate);
  loadingDates.value = nextSet;

  if (failedDates.value.has(targetDate)) {
    const cleared = new Set(failedDates.value);
    cleared.delete(targetDate);
    failedDates.value = cleared;
  }

  try {
    const [okCrowd, okMov] = await Promise.all([
      fetchCrowdingAttendance(targetDate, crowding, attendance),
      fetchMovements(targetDate, movements, medians),
    ]);
    if (!okCrowd && !okMov) {
      const nextFailed = new Set(failedDates.value);
      nextFailed.add(targetDate);
      failedDates.value = nextFailed;
    }
  } finally {
    const doneSet = new Set(loadingDates.value);
    doneSet.delete(targetDate);
    loadingDates.value = doneSet;
  }
};

const loadYearlySlice = async (yr: number, slot: YearlyStatsSlot) => {
  const key = `${yr}:${slot}`;
  if (yearlyStats.value[key] || loadingYearlyKeys.value.has(key)) return;
  const nextSet = new Set(loadingYearlyKeys.value);
  nextSet.add(key);
  loadingYearlyKeys.value = nextSet;
  try {
    await fetchYearlyStats(yr, slot, yearlyStats);
  } finally {
    const doneSet = new Set(loadingYearlyKeys.value);
    doneSet.delete(key);
    loadingYearlyKeys.value = doneSet;
  }
};

// Historical hourly weather cache (1 tiny ~13 KB gzipped JSON per year from R2 edge cache)
const weatherByYear = ref<Record<number, YearlyWeatherPayload>>({});
const attemptedWeatherYears = new Set<number>();

const ensureWeatherYear = async (yr: number) => {
  if (weatherByYear.value[yr] || attemptedWeatherYears.has(yr)) return;
  attemptedWeatherYears.add(yr);
  const payload = await fetchYearlyWeather(yr);
  if (payload) {
    weatherByYear.value = { ...weatherByYear.value, [yr]: payload };
  }
};

watch(
  activeYear,
  (yr) => {
    void ensureWeatherYear(yr);
  },
  { immediate: true }
);

const activeYearWeather = computed<YearlyWeatherPayload | null>(
  () => weatherByYear.value[activeYear.value] ?? null
);

const activeWeather = computed(() =>
  sampleActiveWeather(
    weatherByYear.value,
    date.value,
    hour.value,
    minute.value,
    settings.dataMode === "interpolated",
    settings.useFeelsLikeTemp
  )
);

const activeWeatherDetail = computed(() =>
  buildDailyWeatherDetail(
    weatherByYear.value,
    date.value,
    hour.value,
    minute.value,
    settings.dataMode === "interpolated",
    settings.useFeelsLikeTemp
  )
);

// Typical weekday 24-hour baseline histograms (lazily loaded once per session & cached 7d)
const weekdayZoneProfiles = ref<WeekdayZonesPayload | null>(null);
const weekdayArcProfilesByDow = ref<Record<number, WeekdayArcsPayload>>({});
let attemptedZoneProfiles = false;
const attemptedArcProfileDows = new Set<number>();

const activeDateDow = computed<number>(() => {
  const d = new Date(`${date.value}T12:00:00Z`);
  return Number.isNaN(d.getTime()) ? 0 : (d.getUTCDay() + 6) % 7;
});

const activeWeekdayArcProfiles = computed<WeekdayArcsPayload | null>(
  () => weekdayArcProfilesByDow.value[activeDateDow.value] ?? null
);

const ensureWeekdayZoneProfiles = async () => {
  if (weekdayZoneProfiles.value || attemptedZoneProfiles) return;
  attemptedZoneProfiles = true;
  const payload = await fetchWeekdayZoneProfiles();
  if (payload) weekdayZoneProfiles.value = payload;
};

const ensureWeekdayArcProfiles = async (dow: number) => {
  if (weekdayArcProfilesByDow.value[dow] || attemptedArcProfileDows.has(dow)) return;
  attemptedArcProfileDows.add(dow);
  const payload = await fetchWeekdayArcProfiles(dow);
  if (payload) {
    weekdayArcProfilesByDow.value = { ...weekdayArcProfilesByDow.value, [dow]: payload };
  }
};

watch(
  [view, selectedAreaId, selectedMovement, activeDateDow],
  ([activeView, _areaId, mov, dow]) => {
    void ensureWeekdayZoneProfiles();
    if (mov) void ensureWeekdayArcProfiles(dow);
    if (activeView === View.Crowding || activeView === View.Attendance) {
      if (selectedMovement.value) selectedMovement.value = null;
    }
  },
  { immediate: true }
);

// Transient share toast (e.g. "Link copied to clipboard") takes priority over status snackbars
const shareToast = ref<DockSnackbar | null>(null);
let shareToastTimer: ReturnType<typeof setTimeout> | null = null;

function showShareToast(message: string, isError = false) {
  if (shareToastTimer) clearTimeout(shareToastTimer);
  shareToast.value = {
    message,
    isPending: false,
    jumpDate: null,
    isError,
    isSuccess: !isError,
  };
  shareToastTimer = setTimeout(() => {
    shareToast.value = null;
    shareToastTimer = null;
  }, 2600);
}

function getSerializeInput() {
  const liveCam = mapViewRef.value?.getCamera() ?? currentCamera.value;
  return {
    view: view.value,
    date: date.value,
    hour: hour.value,
    minute: minute.value,
    range: timeMachineRange.value,
    selectedAreaId: selectedAreaId.value,
    selectedMovement: selectedMovement.value,
    mapStyle: maps.value,
    skyline3d: settings.skyline3d,
    camera: liveCam,
  };
}

let urlSyncTimer: ReturnType<typeof setTimeout> | null = null;
function syncUrlNow() {
  if (typeof window === "undefined" || isLegalOpen.value) return;
  const next = buildDeepLinkRelativePath(getSerializeInput());
  const current = `${window.location.pathname}${window.location.search}`;
  if (next !== current) {
    window.history.replaceState(null, "", next);
  }
}

function scheduleUrlSync() {
  if (typeof window === "undefined" || isLegalOpen.value || isBootLoading.value) return;
  if (urlSyncTimer) clearTimeout(urlSyncTimer);
  urlSyncTimer = setTimeout(() => {
    urlSyncTimer = null;
    syncUrlNow();
  }, 400);
}

watch(
  [
    view,
    date,
    hour,
    minute,
    timeMachineRange,
    selectedAreaId,
    selectedMovement,
    maps,
    () => settings.skyline3d,
    currentCamera,
  ],
  () => {
    scheduleUrlSync();
  },
  { deep: false }
);

function buildShareTitle(): string {
  const viewTitle = (() => {
    switch (view.value) {
      case View.Crowding:
        return t("views.crowding");
      case View.Attendance:
        return t("views.attendance");
      case View.Movements:
        return t("views.movements");
      case View.Medians:
        return t("views.medians");
      default:
        return t("views.areas");
    }
  })();

  const dObj = new Date(`${date.value}T12:00:00Z`);
  const dateFmt = Number.isNaN(dObj.getTime())
    ? date.value
    : new Intl.DateTimeFormat(intlLocale.value, {
        month: "short",
        day: "numeric",
        year: "numeric",
        timeZone: "UTC",
      }).format(dObj);
  const timeFmt = formatClockTime(hour.value, minute.value, settings.use24HourTime);

  if (selectedMovement.value) {
    const fromName =
      areas.value.find((a) => a.zone_id === selectedMovement.value?.fromId)?.zone_name ??
      selectedMovement.value.fromId;
    const toName =
      areas.value.find((a) => a.zone_id === selectedMovement.value?.toId)?.zone_name ??
      selectedMovement.value.toId;
    return `${fromName} → ${toName} · ${viewTitle} (${dateFmt}, ${timeFmt})`;
  }
  if (selectedAreaId.value) {
    const areaName =
      areas.value.find((a) => a.zone_id === selectedAreaId.value)?.zone_name ??
      selectedAreaId.value;
    return `${areaName} · ${viewTitle} (${dateFmt}, ${timeFmt})`;
  }
  return `${t("app.title")} · ${viewTitle} (${dateFmt}, ${timeFmt})`;
}

const shareModalUrl = ref("");
const shareModalTitle = ref("");
const sharePreviewDataUrl = ref<string | null>(null);
const shareSnapshotBlob = ref<Blob | null>(null);
const shareShowPlaceLabels = ref<boolean>(settings.showPlaceLabels);
const isRenderingSnapshot = ref(false);
let shareRenderSeq = 0;

const canNativeShareLink = computed(() => {
  if (typeof window === "undefined" || typeof navigator === "undefined") return false;
  const isTouchDevice =
    window.matchMedia("(pointer: coarse)").matches || window.innerWidth < 960;
  return isTouchDevice && typeof navigator.share === "function";
});

const canNativeShareImage = computed(() => {
  if (!canNativeShareLink.value || typeof navigator.canShare !== "function") return false;
  try {
    const probe = new File([new Uint8Array(1)], "preview.png", { type: "image/png" });
    return navigator.canShare({ files: [probe] });
  } catch {
    return false;
  }
});

const canCopyImage = computed(
  () =>
    typeof navigator !== "undefined" &&
    typeof navigator.clipboard?.write === "function" &&
    typeof ClipboardItem !== "undefined"
);

const canExportTimelapse = computed(() => isTimelapseRecordingSupported());

const timelapseState = ref<{
  active: boolean;
  progress: number;
  clockLabel: string;
}>({
  active: false,
  progress: 0,
  clockLabel: "",
});
let timelapseAbort: AbortController | null = null;

function handleSelectMoment(moment: NotableMoment) {
  selectedAreaId.value = null;
  selectedMovement.value = null;
  view.value = moment.view;
  date.value = moment.date;
  hour.value = moment.hour;
  minute.value = 0;
}

function buildSnapshotMeta(url: string, shareTitle: string): SnapshotMeta {
  const viewLabel = (() => {
    switch (view.value) {
      case View.Crowding:
        return t("views.crowding");
      case View.Attendance:
        return t("views.attendance");
      case View.Movements:
        return t("views.movements");
      case View.Medians:
        return t("views.medians");
      default:
        return t("views.areas");
    }
  })();

  const dObj = new Date(`${date.value}T12:00:00Z`);
  const dateFmt = Number.isNaN(dObj.getTime())
    ? date.value
    : new Intl.DateTimeFormat(intlLocale.value, {
        weekday: "short",
        month: "short",
        day: "numeric",
        year: "numeric",
        timeZone: "UTC",
      }).format(dObj);
  const timeFmt = formatClockTimeAmPm(hour.value, minute.value, settings.use24HourTime);
  const fullDateTime = `${dateFmt} · ${timeFmt}`;
  const interp = settings.dataMode === "interpolated";
  const nextDate = hour.value === 23 && interp && minute.value > 0 ? calculateDate(date.value, 1) : null;

  let headline = "";
  let kpiLine: string | null = null;
  let dateTimeLine = "";

  if (selectedMovement.value) {
    const { fromId, toId } = selectedMovement.value;
    const fromName = areas.value.find((a) => a.zone_id === fromId)?.zone_name ?? fromId;
    const toName = areas.value.find((a) => a.zone_id === toId)?.zone_name ?? toId;
    headline = `${fromName} → ${toName}`;

    const passVal = sampleHourlyValue(
      movements.value[date.value]?.[fromId]?.[toId],
      hour.value,
      minute.value,
      interp,
      nextDate ? movements.value[nextDate]?.[fromId]?.[toId]?.[0] : undefined
    );
    const medVal = sampleHourlyMedian(
      medians.value[date.value]?.[fromId]?.[toId],
      hour.value,
      minute.value,
      interp,
      nextDate ? medians.value[nextDate]?.[fromId]?.[toId]?.[0] : undefined
    );
    const pass = Number.isFinite(passVal) && passVal > 0 ? Math.round(passVal) : 0;
    const med = Number.isFinite(medVal) && medVal > 0 ? Math.round(medVal) : 0;
    if (pass > 0 && med > 0) {
      kpiLine = `${pass} ${t("sheet.passengers").toLowerCase()} · ${formatDurationSeconds(med)}`;
    } else if (pass > 0) {
      kpiLine = `${pass} ${t("sheet.passengers").toLowerCase()}`;
    } else if (med > 0) {
      kpiLine = formatDurationSeconds(med);
    }
    dateTimeLine = fullDateTime;
  } else if (selectedAreaId.value) {
    const zId = selectedAreaId.value;
    headline = areas.value.find((a) => a.zone_id === zId)?.zone_name ?? zId;

    const crowdVal = sampleHourlyValue(
      crowding.value[date.value]?.[zId],
      hour.value,
      minute.value,
      interp,
      nextDate ? crowding.value[nextDate]?.[zId]?.[0] : undefined
    );
    const attVal = sampleHourlyValue(
      attendance.value[date.value]?.[zId],
      hour.value,
      minute.value,
      interp,
      nextDate ? attendance.value[nextDate]?.[zId]?.[0] : undefined
    );
    const crowd = Number.isFinite(crowdVal) && crowdVal > 0 ? Math.round(crowdVal) : 0;
    const att = Number.isFinite(attVal) && attVal > 0 ? Math.round(attVal) : 0;

    if (view.value === View.Crowding) {
      if (crowd > 0 && att > 0) {
        kpiLine = `${crowd} ${t("sheet.crowding").toLowerCase()} · ${att} ${t("sheet.attendance").toLowerCase()}`;
      } else if (crowd > 0) {
        kpiLine = `${crowd} ${t("sheet.crowding").toLowerCase()}`;
      }
    } else if (view.value === View.Attendance) {
      if (att > 0 && crowd > 0) {
        kpiLine = `${att} ${t("sheet.attendance").toLowerCase()} · ${crowd} ${t("sheet.crowding").toLowerCase()}`;
      } else if (att > 0) {
        kpiLine = `${att} ${t("sheet.attendance").toLowerCase()}`;
      }
    } else if (view.value === View.Movements) {
      const daily = movements.value[date.value];
      const nextDay = nextDate ? movements.value[nextDate] : undefined;
      let inflow = 0;
      let outflow = 0;
      if (daily) {
        for (const fId of Object.keys(daily)) {
          const dests = daily[fId];
          if (!dests) continue;
          if (fId === zId) {
            for (const tId of Object.keys(dests)) {
              if (tId === fId) continue;
              const v = sampleHourlyValue(
                dests[tId],
                hour.value,
                minute.value,
                interp,
                nextDay?.[fId]?.[tId]?.[0]
              );
              if (Number.isFinite(v) && v > 0) outflow += v;
            }
          } else if (dests[zId]) {
            const v = sampleHourlyValue(
              dests[zId],
              hour.value,
              minute.value,
              interp,
              nextDay?.[fId]?.[zId]?.[0]
            );
            if (Number.isFinite(v) && v > 0) inflow += v;
          }
        }
      }
      if (inflow + outflow > 0) {
        const net = Math.round(inflow - outflow);
        const netStr = net > 0 ? `+${net}` : `${net}`;
        kpiLine = `${t("sheet.netFlow")} ${netStr} · ${Math.round(inflow)} ${t("sheet.inflow").toLowerCase()} / ${Math.round(outflow)} ${t("sheet.outflow").toLowerCase()}`;
      }
    } else if (view.value === View.Medians) {
      const tt = computeZoneTravelTime({
        zoneId: zId,
        areas: areas.value,
        date: date.value,
        hour: hour.value,
        minute: minute.value,
        interpolated: interp,
        movements: movements.value,
        medians: medians.value,
        useStreetDistance: settings.movementPathMode !== "arcs",
      });
      if (tt.hasData && tt.avgOverallSec > 0) {
        const spd =
          tt.avgSpeedKmh > 0
            ? tt.avgSpeedKmh < 10
              ? `${tt.avgSpeedKmh.toFixed(1)} km/h`
              : `${Math.round(tt.avgSpeedKmh)} km/h`
            : "";
        kpiLine = spd
          ? `${t("sheet.avgTrip")} ${formatDurationSeconds(Math.round(tt.avgOverallSec))} · ${spd}`
          : `${t("sheet.avgTrip")} ${formatDurationSeconds(Math.round(tt.avgOverallSec))}`;
      }
    } else {
      if (crowd > 0 && att > 0) {
        kpiLine = `${crowd} ${t("sheet.crowding").toLowerCase()} · ${att} ${t("sheet.attendance").toLowerCase()}`;
      } else if (crowd > 0) {
        kpiLine = `${crowd} ${t("sheet.crowding").toLowerCase()}`;
      } else if (att > 0) {
        kpiLine = `${att} ${t("sheet.attendance").toLowerCase()}`;
      }
    }
    dateTimeLine = fullDateTime;
  } else {
    headline = fullDateTime;
    kpiLine = null;
    dateTimeLine = "Bologna";
  }

  const w = activeWeather.value;
  return {
    url,
    shareTitle,
    view: view.value,
    viewLabel,
    headline,
    kpiLine,
    dateTimeLine,
    weatherTemp: w?.tempLabel ?? null,
    weatherCondition: w ? t(`weather.${w.labelKey}`) : null,
    aqiValue: w?.aqi ?? null,
    aqiColorHex: w?.aqiColorHex ?? null,
  };
}

async function renderSharePreview(clearExisting = false) {
  if (clearExisting) {
    sharePreviewDataUrl.value = null;
    shareSnapshotBlob.value = null;
  }
  isRenderingSnapshot.value = true;
  const seq = ++shareRenderSeq;
  try {
    const rawCanvas = await mapViewRef.value?.captureMapCanvas({
      showPlaceLabels: shareShowPlaceLabels.value,
    });
    if (seq !== shareRenderSeq || !rawCanvas) return;
    const meta = buildSnapshotMeta(shareModalUrl.value, shareModalTitle.value);
    const rendered = await renderEnhancedSnapshot(rawCanvas, meta);
    if (seq !== shareRenderSeq) return;
    sharePreviewDataUrl.value = rendered.dataUrl;
    shareSnapshotBlob.value = rendered.blob;
  } catch {
    // Preview stays unavailable; user can still share or copy the deep link
  } finally {
    if (seq === shareRenderSeq) {
      isRenderingSnapshot.value = false;
    }
  }
}

async function handleShare() {
  const url = buildCanonicalShareUrl(getSerializeInput());
  const title = buildShareTitle();
  syncUrlNow();

  shareModalUrl.value = url;
  shareModalTitle.value = title;
  shareShowPlaceLabels.value = settings.showPlaceLabels;
  isShareOpen.value = true;
  await renderSharePreview(true);
}

function handleToggleSharePlaceLabels(next: boolean) {
  shareShowPlaceLabels.value = next;
  void renderSharePreview(false);
}

async function handleCopyShareLink() {
  const url = shareModalUrl.value || buildCanonicalShareUrl(getSerializeInput());
  try {
    if (typeof navigator !== "undefined" && navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(url);
      isShareOpen.value = false;
      showShareToast(t("share.copied"));
      return;
    }
  } catch {
    // Fall through to legacy execCommand fallback
  }

  try {
    const ta = document.createElement("textarea");
    ta.value = url;
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    document.execCommand("copy");
    document.body.removeChild(ta);
    isShareOpen.value = false;
    showShareToast(t("share.copied"));
  } catch {
    showShareToast(t("share.copyFailed"), true);
  }
}

async function handleNativeShareLink() {
  const url = shareModalUrl.value || buildCanonicalShareUrl(getSerializeInput());
  const title = shareModalTitle.value || buildShareTitle();
  if (typeof navigator !== "undefined" && typeof navigator.share === "function") {
    try {
      await navigator.share({ title, url });
      isShareOpen.value = false;
      return;
    } catch (err) {
      if ((err as DOMException)?.name === "AbortError") return;
    }
  }
  await handleCopyShareLink();
}

async function handleShareSnapshotImage() {
  const blob = shareSnapshotBlob.value;
  if (!blob) return;
  const filename = buildSnapshotFilename(view.value, date.value);
  const file = new File([blob], filename, { type: "image/png" });
  if (
    typeof navigator !== "undefined" &&
    typeof navigator.share === "function" &&
    typeof navigator.canShare === "function" &&
    navigator.canShare({ files: [file] })
  ) {
    try {
      await navigator.share({
        title: shareModalTitle.value,
        text: shareModalUrl.value,
        files: [file],
      });
      isShareOpen.value = false;
      return;
    } catch (err) {
      if ((err as DOMException)?.name === "AbortError") return;
    }
  }
  handleSaveSnapshotImage();
}

function handleSaveSnapshotImage() {
  const blob = shareSnapshotBlob.value;
  if (!blob) return;
  const objectUrl = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = objectUrl;
  a.download = buildSnapshotFilename(view.value, date.value);
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1500);
  isShareOpen.value = false;
  showShareToast(t("share.imageSaved"));
}

async function handleCopySnapshotImage() {
  const blob = shareSnapshotBlob.value;
  if (!blob) return;
  try {
    if (
      typeof navigator !== "undefined" &&
      typeof navigator.clipboard?.write === "function" &&
      typeof ClipboardItem !== "undefined"
    ) {
      await navigator.clipboard.write([new ClipboardItem({ "image/png": blob })]);
      isShareOpen.value = false;
      showShareToast(t("share.imageCopied"));
      return;
    }
  } catch {
    // Fall back to direct file save if browser blocks image clipboard
  }
  handleSaveSnapshotImage();
}

function cancelTimelapseExport() {
  timelapseAbort?.abort();
  timelapseAbort = null;
}

async function handleExportTimelapse(payload: {
  mode: TimelapseRangeMode;
  startHour: number;
  endHour: number;
}) {
  if (timelapseState.value.active) return;
  const mapRef = mapViewRef.value;
  if (!mapRef) return;

  const savedHour = hour.value;
  const savedMinute = minute.value;
  const interp = settings.dataMode === "interpolated";

  isShareOpen.value = false;
  const controller = new AbortController();
  timelapseAbort = controller;
  timelapseState.value = {
    active: true,
    progress: 0,
    clockLabel: formatClockTimeAmPm(payload.startHour, 0, settings.use24HourTime),
  };

  try {
    const result = await recordMapTimelapse({
      view: view.value,
      date: date.value,
      mode: payload.mode,
      startHour: payload.startHour,
      endHour: payload.endHour,
      interpolated: interp,
      showPlaceLabels: shareShowPlaceLabels.value,
      signal: controller.signal,
      getMapCanvas: () => mapRef.getRawMapCanvas(),
      setPoiOverride: (show) => mapRef.setPoiVisibilityOverride(show),
      subscribeRender: (cb) => mapRef.subscribeMapRender(cb),
      triggerRepaint: () => mapRef.triggerMapRepaint(),
      stepTime: (h, m) => {
        hour.value = h;
        minute.value = interp ? m : 0;
      },
      getMeta: () => buildSnapshotMeta(shareModalUrl.value, shareModalTitle.value),
      onProgress: (p, h, m) => {
        timelapseState.value = {
          active: true,
          progress: p,
          clockLabel: formatClockTimeAmPm(h, interp ? m : 0, settings.use24HourTime),
        };
      },
    });

    // Restore original timestamp immediately before sharing/downloading
    hour.value = savedHour;
    minute.value = savedMinute;
    timelapseState.value.active = false;
    timelapseAbort = null;

    const file = new File([result.blob], result.filename, { type: result.mimeType });
    if (
      canNativeShareLink.value &&
      typeof navigator !== "undefined" &&
      typeof navigator.share === "function" &&
      typeof navigator.canShare === "function" &&
      navigator.canShare({ files: [file] })
    ) {
      try {
        await navigator.share({
          title: shareModalTitle.value,
          text: shareModalUrl.value,
          files: [file],
        });
        return;
      } catch (err) {
        if ((err as DOMException)?.name === "AbortError") return;
      }
    }

    const objectUrl = URL.createObjectURL(result.blob);
    const a = document.createElement("a");
    a.href = objectUrl;
    a.download = result.filename;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    window.setTimeout(() => URL.revokeObjectURL(objectUrl), 2500);
    showShareToast(t("share.timelapseSaved"));
  } catch (err) {
    hour.value = savedHour;
    minute.value = savedMinute;
    timelapseState.value.active = false;
    timelapseAbort = null;
    if ((err as DOMException)?.name !== "AbortError") {
      showShareToast(t("share.timelapseFailed"), true);
    }
  }
}

// Detect if the active date failed to load or has no data for the active view (or hasn't been published yet)
const dataDockSnackbar = computed<DockSnackbar | null>(() => {
  const d = date.value;
  if (loadingDates.value.has(d)) return null;

  if (failedDates.value.has(d)) {
    return {
      message: t("snackbar.fetchError"),
      isPending: false,
      jumpDate: null,
      isError: true,
    };
  }

  if (view.value === View.Areas) {
    if (!(d in crowding.value) && !(d in attendance.value) && !(d in movements.value)) return null;
    const hasZoneActivity = (dayMap: Record<string, number[]> | undefined) => {
      if (!dayMap) return false;
      for (const z of Object.keys(dayMap)) {
        const arr = dayMap[z];
        if (arr?.some((v) => v > 0)) return true;
      }
      return false;
    };
    const hasMovActivity = (dayMap: Record<string, Record<string, number[]>> | undefined) => {
      if (!dayMap) return false;
      for (const f of Object.keys(dayMap)) {
        const dests = dayMap[f];
        if (!dests) continue;
        for (const to of Object.keys(dests)) {
          if (dests[to]?.some((v) => v > 0)) return true;
        }
      }
      return false;
    };
    if (
      hasZoneActivity(crowding.value[d]) ||
      hasZoneActivity(attendance.value[d]) ||
      hasMovActivity(movements.value[d])
    ) {
      return null;
    }
    const isPending =
      Boolean(maxCrowdingDate.value && d > maxCrowdingDate.value) || d > expectedCrowdingLatest;
    const template = isPending ? t("snackbar.notPublishedYet") : t("snackbar.noData");
    const jumpTarget = isPending ? latestDate.value : null;
    return {
      message: template.replace("{metric}", t("views.areas")),
      isPending,
      jumpDate: jumpTarget && jumpTarget !== d ? jumpTarget : null,
    };
  }

  if (view.value === View.Crowding || view.value === View.Attendance) {
    const cache = view.value === View.Crowding ? crowding.value : attendance.value;
    if (!(d in cache)) return null;
    const dayMap = cache[d];
    let hasAny = false;
    if (dayMap) {
      outer: for (const zoneId of Object.keys(dayMap)) {
        const arr = dayMap[zoneId];
        if (!arr) continue;
        for (let h = 0; h < 24; h++) {
          if ((arr[h] ?? 0) > 0) {
            hasAny = true;
            break outer;
          }
        }
      }
    }
    if (hasAny) return null;

    const metric = view.value === View.Crowding ? t("views.crowding") : t("views.attendance");
    const isPending =
      Boolean(maxCrowdingDate.value && d > maxCrowdingDate.value) || d > expectedCrowdingLatest;
    const template = isPending ? t("snackbar.notPublishedYet") : t("snackbar.noData");
    const jumpTarget = isPending ? (maxCrowdingDate.value ?? expectedCrowdingLatest) : null;

    return {
      message: template.replace("{metric}", metric),
      isPending,
      jumpDate: jumpTarget && jumpTarget !== d ? jumpTarget : null,
    };
  }

  if (view.value === View.Movements || view.value === View.Medians) {
    const cache = view.value === View.Movements ? movements.value : medians.value;
    if (!(d in cache)) return null;
    const dayMap = cache[d];
    let hasAny = false;
    if (dayMap) {
      outer: for (const fromId of Object.keys(dayMap)) {
        const dests = dayMap[fromId];
        if (!dests) continue;
        for (const toId of Object.keys(dests)) {
          const arr = dests[toId];
          if (!arr) continue;
          for (let h = 0; h < 24; h++) {
            if ((arr[h] ?? 0) > 0) {
              hasAny = true;
              break outer;
            }
          }
        }
      }
    }
    if (hasAny) return null;

    const metric = view.value === View.Movements ? t("views.movements") : t("views.medians");
    const isPending =
      Boolean(maxMovementsDate.value && d > maxMovementsDate.value) || d > expectedMovementsLatest;
    const template = isPending ? t("snackbar.notPublishedYet") : t("snackbar.noData");
    const jumpTarget = isPending ? (maxMovementsDate.value ?? expectedMovementsLatest) : null;

    return {
      message: template.replace("{metric}", metric),
      isPending,
      jumpDate: jumpTarget && jumpTarget !== d ? jumpTarget : null,
    };
  }

  return null;
});

const dockSnackbar = computed<DockSnackbar | null>(
  () => shareToast.value ?? dataDockSnackbar.value
);

// Compute continuous multi-day normalized hourly activity points (epochMs -> 0..1)
// AND the 7x24 typical-weekday background histogram normalized to the exact same shared peak.
// Uses strictly cached dates & loaded weekday profiles (zero extra API requests!).
// Empty/unloaded days are omitted from points while weekday bars still provide context across gaps.
const hourlyRibbonData = computed<{
  points: { epochMs: number; value: number }[];
  weekdayBaseline: (number[] | null)[];
}>(() => {
  const selZone = selectedAreaId.value;
  const selMov = selectedMovement.value;
  const isMov = view.value === View.Movements || view.value === View.Medians;

  const sourceCache = selMov
    ? view.value === View.Medians
      ? medians.value
      : movements.value
    : isMov
      ? view.value === View.Medians
        ? medians.value
        : movements.value
      : view.value === View.Attendance
        ? attendance.value
        : crowding.value;

  const cachedDates =
    !selMov && view.value === View.Areas
      ? Array.from(new Set([...Object.keys(crowding.value), ...Object.keys(attendance.value)])).sort()
      : Object.keys(sourceCache).sort();
  const rawPoints: { epochMs: number; value: number }[] = [];
  let peak = 0;

  for (const d of cachedDates) {
    const totals = new Array<number>(24).fill(0);

    if (selMov) {
      const arr =
        view.value === View.Medians
          ? medians.value[d]?.[selMov.fromId]?.[selMov.toId]
          : movements.value[d]?.[selMov.fromId]?.[selMov.toId];
      if (arr) {
        for (let h = 0; h < 24; h++) totals[h] = arr[h] ?? 0;
      }
    } else if (selZone) {
      if (view.value === View.Areas) {
        const cArr = crowding.value[d]?.[selZone];
        const aArr = attendance.value[d]?.[selZone];
        for (let h = 0; h < 24; h++) {
          totals[h] =
            0.5 * ((cArr?.[h] ?? 0) / AREA_SCALE_REF.Crowding) +
            0.5 * ((aArr?.[h] ?? 0) / AREA_SCALE_REF.Attendance);
        }
      } else if (view.value === View.Crowding) {
        const arr = crowding.value[d]?.[selZone];
        if (arr) {
          for (let h = 0; h < 24; h++) totals[h] = arr[h] ?? 0;
        }
      } else if (view.value === View.Attendance) {
        const arr = attendance.value[d]?.[selZone];
        if (arr) {
          for (let h = 0; h < 24; h++) totals[h] = arr[h] ?? 0;
        }
      } else if (view.value === View.Movements) {
        const daily = movements.value[d];
        if (daily) {
          for (const fromId of Object.keys(daily)) {
            const dests = daily[fromId];
            if (!dests) continue;
            if (fromId === selZone) {
              for (const toId of Object.keys(dests)) {
                if (toId === fromId) continue;
                const arr = dests[toId];
                if (!arr) continue;
                for (let h = 0; h < 24; h++) totals[h] = (totals[h] ?? 0) + (arr[h] ?? 0);
              }
            } else if (dests[selZone]) {
              const arr = dests[selZone];
              if (!arr) continue;
              for (let h = 0; h < 24; h++) totals[h] = (totals[h] ?? 0) + (arr[h] ?? 0);
            }
          }
        }
      } else if (view.value === View.Medians) {
        const dailyMed = medians.value[d];
        const dailyPass = movements.value[d];
        if (dailyMed) {
          const wSums = new Float64Array(24);
          const wTots = new Float64Array(24);
          for (const fromId of Object.keys(dailyMed)) {
            const dests = dailyMed[fromId];
            if (!dests) continue;
            if (fromId === selZone) {
              for (const toId of Object.keys(dests)) {
                if (toId === fromId) continue;
                const medArr = dests[toId];
                if (!medArr) continue;
                const passArr = dailyPass?.[fromId]?.[toId];
                for (let h = 0; h < 24; h++) {
                  const m = medArr[h] ?? 0;
                  if (m <= 0) continue;
                  const p = passArr?.[h] ?? 0;
                  const w = p > 0 ? p : 1;
                  wSums[h] = (wSums[h] ?? 0) + m * w;
                  wTots[h] = (wTots[h] ?? 0) + w;
                }
              }
            } else if (dests[selZone]) {
              const medArr = dests[selZone];
              if (!medArr) continue;
              const passArr = dailyPass?.[fromId]?.[selZone];
              for (let h = 0; h < 24; h++) {
                const m = medArr[h] ?? 0;
                if (m <= 0) continue;
                const p = passArr?.[h] ?? 0;
                const w = p > 0 ? p : 1;
                wSums[h] = (wSums[h] ?? 0) + m * w;
                wTots[h] = (wTots[h] ?? 0) + w;
              }
            }
          }
          for (let h = 0; h < 24; h++) {
            const wt = wTots[h] ?? 0;
            totals[h] = wt > 0 ? (wSums[h] ?? 0) / wt : 0;
          }
        }
      }
    } else if (view.value === View.Areas) {
      const cDay = crowding.value[d];
      const aDay = attendance.value[d];
      if (cDay) {
        for (const zoneId of Object.keys(cDay)) {
          const arr = cDay[zoneId];
          if (!arr) continue;
          for (let h = 0; h < 24; h++) {
            totals[h] = (totals[h] ?? 0) + 0.5 * ((arr[h] ?? 0) / AREA_SCALE_REF.Crowding);
          }
        }
      }
      if (aDay) {
        for (const zoneId of Object.keys(aDay)) {
          const arr = aDay[zoneId];
          if (!arr) continue;
          for (let h = 0; h < 24; h++) {
            totals[h] = (totals[h] ?? 0) + 0.5 * ((arr[h] ?? 0) / AREA_SCALE_REF.Attendance);
          }
        }
      }
    } else if (view.value === View.Crowding) {
      const dayMap = crowding.value[d];
      if (dayMap) {
        for (const zoneId of Object.keys(dayMap)) {
          const arr = dayMap[zoneId];
          if (!arr) continue;
          for (let h = 0; h < 24; h++) totals[h] = (totals[h] ?? 0) + (arr[h] ?? 0);
        }
      }
    } else if (view.value === View.Attendance) {
      const dayMap = attendance.value[d];
      if (dayMap) {
        for (const zoneId of Object.keys(dayMap)) {
          const arr = dayMap[zoneId];
          if (!arr) continue;
          for (let h = 0; h < 24; h++) totals[h] = (totals[h] ?? 0) + (arr[h] ?? 0);
        }
      }
    } else if (view.value === View.Movements) {
      const dayMap = movements.value[d];
      if (dayMap) {
        for (const fromId of Object.keys(dayMap)) {
          const dests = dayMap[fromId];
          if (!dests) continue;
          for (const toId of Object.keys(dests)) {
            const arr = dests[toId];
            if (!arr) continue;
            for (let h = 0; h < 24; h++) totals[h] = (totals[h] ?? 0) + (arr[h] ?? 0);
          }
        }
      }
    } else if (view.value === View.Medians) {
      const dayMap = medians.value[d];
      if (dayMap) {
        const counts = new Array<number>(24).fill(0);
        for (const fromId of Object.keys(dayMap)) {
          const dests = dayMap[fromId];
          if (!dests) continue;
          for (const toId of Object.keys(dests)) {
            const arr = dests[toId];
            if (!arr) continue;
            for (let h = 0; h < 24; h++) {
              const v = arr[h] ?? 0;
              if (v > 0) {
                totals[h] = (totals[h] ?? 0) + v;
                counts[h] = (counts[h] ?? 0) + 1;
              }
            }
          }
        }
        for (let h = 0; h < 24; h++) {
          const c = counts[h] ?? 0;
          totals[h] = c > 0 ? (totals[h] ?? 0) / c : 0;
        }
      }
    }

    let dayPeak = 0;
    for (let h = 0; h < 24; h++) {
      if ((totals[h] ?? 0) > dayPeak) dayPeak = totals[h] ?? 0;
    }
    if (dayPeak <= 0) continue;
    if (dayPeak > peak) peak = dayPeak;

    const baseMs = dateHourToEpochMs(d, 0, 0);
    for (let h = 0; h < 24; h++) {
      rawPoints.push({
        epochMs: baseMs + h * 3_600_000,
        value: totals[h] ?? 0,
      });
    }
  }

  // Resolve 7x24 raw weekday baseline matching the exact same scope & unit as rawPoints
  const rawBaseline: (number[] | null)[] = Array.from({ length: 7 }, () => null);
  let hasBaseline = false;

  if (selMov) {
    const pairKey = `${selMov.fromId}|${selMov.toId}`;
    for (let dow = 0; dow < 7; dow++) {
      const pair = weekdayArcProfilesByDow.value[dow]?.pairs[pairKey];
      if (!pair) continue;
      const arr = view.value === View.Medians ? pair.m : pair.p;
      if (arr && arr.length === 24) {
        rawBaseline[dow] = arr;
        for (let h = 0; h < 24; h++) {
          const v = arr[h] ?? 0;
          if (v > 0) hasBaseline = true;
          if (v > peak) peak = v;
        }
      }
    }
  } else if (selZone && view.value !== View.Medians) {
    const zp = weekdayZoneProfiles.value?.zones[selZone];
    if (zp) {
      if (view.value === View.Areas) {
        for (let dow = 0; dow < 7; dow++) {
          const cRow = zp.c[dow];
          const aRow = zp.a[dow];
          if (!cRow && !aRow) continue;
          const blended = new Array<number>(24).fill(0);
          for (let h = 0; h < 24; h++) {
            const v =
              0.5 * ((cRow?.[h] ?? 0) / AREA_SCALE_REF.Crowding) +
              0.5 * ((aRow?.[h] ?? 0) / AREA_SCALE_REF.Attendance);
            blended[h] = v;
            if (v > 0) hasBaseline = true;
            if (v > peak) peak = v;
          }
          rawBaseline[dow] = blended;
        }
      } else {
        const mat =
          view.value === View.Attendance
            ? zp.a
            : view.value === View.Movements
              ? zp.f
              : zp.c;
        const scale = view.value === View.Movements ? 2 : 1; // zp.f stores (in + out) / 2 while rawPoints sums in + out
        for (let dow = 0; dow < 7; dow++) {
          const row = mat[dow];
          if (!row || row.length !== 24) continue;
          const scaled = scale === 1 ? row : row.map((v) => v * scale);
          rawBaseline[dow] = scaled;
          for (let h = 0; h < 24; h++) {
            const v = scaled[h] ?? 0;
            if (v > 0) hasBaseline = true;
            if (v > peak) peak = v;
          }
        }
      }
    }
  } else if (!selZone && weekdayZoneProfiles.value) {
    const city = weekdayZoneProfiles.value.city;
    if (city) {
      if (view.value === View.Areas) {
        for (let dow = 0; dow < 7; dow++) {
          const cRow = city.c[dow];
          const aRow = city.a[dow];
          if (!cRow && !aRow) continue;
          const blended = new Array<number>(24).fill(0);
          for (let h = 0; h < 24; h++) {
            const v =
              0.5 * ((cRow?.[h] ?? 0) / AREA_SCALE_REF.Crowding) +
              0.5 * ((aRow?.[h] ?? 0) / AREA_SCALE_REF.Attendance);
            blended[h] = v;
            if (v > 0) hasBaseline = true;
            if (v > peak) peak = v;
          }
          rawBaseline[dow] = blended;
        }
      } else {
        const mat =
          view.value === View.Attendance
            ? city.a
            : view.value === View.Movements
              ? city.m
              : view.value === View.Medians
                ? city.med
                : city.c;
        for (let dow = 0; dow < 7; dow++) {
          const row = mat[dow];
          if (!row || row.length !== 24) continue;
          rawBaseline[dow] = row;
          for (let h = 0; h < 24; h++) {
            const v = row[h] ?? 0;
            if (v > 0) hasBaseline = true;
            if (v > peak) peak = v;
          }
        }
      }
    } else if (view.value !== View.Medians) {
      // Fallback for older cached weekday_zones.json before `city` was added
      const zones = Object.values(weekdayZoneProfiles.value.zones);
      for (let dow = 0; dow < 7; dow++) {
        const sums = new Array<number>(24).fill(0);
        for (const zp of zones) {
          if (view.value === View.Areas) {
            const cRow = zp.c[dow];
            const aRow = zp.a[dow];
            for (let h = 0; h < 24; h++) {
              sums[h] =
                (sums[h] ?? 0) +
                0.5 * ((cRow?.[h] ?? 0) / AREA_SCALE_REF.Crowding) +
                0.5 * ((aRow?.[h] ?? 0) / AREA_SCALE_REF.Attendance);
            }
          } else {
            const row =
              view.value === View.Attendance
                ? zp.a[dow]
                : view.value === View.Movements
                  ? zp.f[dow]
                  : zp.c[dow];
            if (!row) continue;
            for (let h = 0; h < 24; h++) sums[h] = (sums[h] ?? 0) + (row[h] ?? 0);
          }
        }
        rawBaseline[dow] = sums;
        for (let h = 0; h < 24; h++) {
          const v = sums[h] ?? 0;
          if (v > 0) hasBaseline = true;
          if (v > peak) peak = v;
        }
      }
    }
  }

  if (peak <= 0) return { points: [], weekdayBaseline: [] };
  return {
    points: rawPoints.map((p) => ({ epochMs: p.epochMs, value: p.value / peak })),
    weekdayBaseline: hasBaseline
      ? rawBaseline.map((row) => (row ? row.map((v) => Math.max(0, Math.min(1, v / peak))) : null))
      : [],
  };
});

const hourlyActivity = computed(() => hourlyRibbonData.value.points);
const hourlyWeekdayBaseline = computed(() => hourlyRibbonData.value.weekdayBaseline);

const handleResetToLatest = () => {
  const nowTime = getCurrentTime(isContinuousTime.value);
  latestHour.value = nowTime.hour;
  latestMinute.value = nowTime.minute;
  date.value = latestDate.value;
  hour.value = nowTime.hour;
  minute.value = nowTime.minute;
};

const handleJumpToDate = (targetDate: string) => {
  date.value = targetDate;
};

const handleHourFromChart = (newHour: number) => {
  hour.value = newHour;
  minute.value = 0;
};

const handleTimeFromChart = (time: { hour: number; minute: number }) => {
  hour.value = time.hour;
  minute.value = isContinuousTime.value ? time.minute : 0;
};

const handleSelectMovementFromSheet = (movement: SelectedMovement) => {
  selectedAreaId.value = null;
  selectedMovement.value = movement;
  if (view.value === View.Crowding || view.value === View.Attendance) {
    view.value = View.Movements;
  }
};

const handleSelectAreaFromSheet = (zoneId: string) => {
  selectedMovement.value = null;
  selectedAreaId.value = zoneId;
};

const clearSelection = () => {
  selectedAreaId.value = null;
  selectedMovement.value = null;
  mapViewRef.value?.restorePreviousCamera();
};

// Fetch data automatically when user scrubs to a new date (debounced slightly for smooth fling)
let dateFetchTimer: ReturnType<typeof setTimeout> | null = null;
watch(date, (newDate) => {
  if (dateFetchTimer) clearTimeout(dateFetchTimer);
  if (crowding.value[newDate] && movements.value[newDate]) {
    return;
  }
  dateFetchTimer = setTimeout(() => {
    void loadDateData(newDate);
  }, 120);
});

// Load precompiled yearly slice JSON for active year & slot only (no speculative extra-year requests)
let yearlyFetchTimer: ReturnType<typeof setTimeout> | null = null;
watch([activeYear, activeYearlySlot], ([yr, slot]) => {
  if (yearlyFetchTimer) clearTimeout(yearlyFetchTimer);
  const key = `${yr}:${slot}`;
  const run = () => {
    void loadYearlySlice(yr, slot);
  };
  if (yearlyStats.value[key]) {
    run();
  } else {
    // Light debounce when rapidly scrubbing hours in "hour" yearly slot mode
    yearlyFetchTimer = setTimeout(run, 100);
  }
});

// Sync latestMinute (and current minute if sitting at "latest") when toggling Raw/Interpolated or Continuous/Discrete
watch(isContinuousTime, (continuous) => {
  const wasAtLatest =
    date.value === latestDate.value &&
    hour.value === latestHour.value &&
    minute.value === latestMinute.value;
  const nowTime = getCurrentTime(continuous);
  latestHour.value = nowTime.hour;
  latestMinute.value = nowTime.minute;
  if (wasAtLatest) {
    hour.value = nowTime.hour;
    minute.value = nowTime.minute;
  } else if (!continuous && minute.value !== 0) {
    minute.value = 0;
  }
});

// Quietly prefetch next day when approaching 23:00 in Interpolated mode for seamless midnight blending
watch([date, hour, () => settings.dataMode], ([d, h, dataMode]) => {
  if (dataMode === "interpolated" && h >= 22 && d < maxDate.value) {
    const next = calculateDate(d, 1);
    if (!crowding.value[next]) {
      void loadDateData(next);
    }
  }
});

const handleGlobalKeydown = (e: KeyboardEvent) => {
  const target = e.target as HTMLElement | null;
  const inField =
    target &&
    (target.tagName === "INPUT" ||
      target.tagName === "TEXTAREA" ||
      target.tagName === "SELECT" ||
      target.isContentEditable);
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
    e.preventDefault();
    isZoneSearchOpen.value = !isZoneSearchOpen.value;
    return;
  }
  if (!inField && e.key === "/" && !e.metaKey && !e.ctrlKey && !e.altKey) {
    e.preventDefault();
    isZoneSearchOpen.value = true;
  }
};

onMounted(async () => {
  window.addEventListener("popstate", handlePopState);
  window.addEventListener("keydown", handleGlobalKeydown);
  try {
    const [metadata] = await Promise.all([fetchMetadata(), fetchAreas(areas)]);

    if (metadata) {
      const earliest = metadata.crowding_attendance.min_date ?? metadata.movements.min_date;
      const dbMaxCrowd = metadata.crowding_attendance.max_date;
      const dbMaxMov = metadata.movements.max_date;

      loadedCrowdingMin.value = metadata.crowding_attendance.min_date;
      loadedMovementsMin.value = metadata.movements.min_date;
      maxCrowdingDate.value = dbMaxCrowd;
      maxMovementsDate.value = dbMaxMov;

      // Keep full 2021-01-01 archive start date available in TimeMachine & date picker
      if (earliest && earliest < minDate.value) minDate.value = earliest;

      // Sync initial boot date to actual published latest date if no deep-link date was provided
      const bootDefaultDate =
        initialResolvedView === View.Areas ||
        initialResolvedView === View.Movements ||
        initialResolvedView === View.Medians
          ? expectedMovementsLatest
          : expectedCrowdingLatest;
      if (!hasInitialDeepLinkDate && date.value === bootDefaultDate) {
        date.value = latestDate.value;
      } else if (hasInitialDeepLinkDate && date.value > maxDate.value) {
        date.value = maxDate.value;
      }
    }

    // Apply deep-link area or O-D selection once areas are loaded and validated
    if (initialDeepLink && areas.value.length > 0) {
      const validIds = new Set(areas.value.map((a) => a.zone_id));
      if (
        initialDeepLink.fromId &&
        initialDeepLink.toId &&
        validIds.has(initialDeepLink.fromId) &&
        validIds.has(initialDeepLink.toId)
      ) {
        selectedMovement.value = {
          fromId: initialDeepLink.fromId,
          toId: initialDeepLink.toId,
        };
      } else if (initialDeepLink.areaId && validIds.has(initialDeepLink.areaId)) {
        selectedAreaId.value = initialDeepLink.areaId;
      }
    }

    await Promise.all([
      loadDateData(date.value),
      loadYearlySlice(activeYear.value, activeYearlySlot.value),
    ]);
  } finally {
    isBootLoading.value = false;
    scheduleUrlSync();
  }
});

onBeforeUnmount(() => {
  if (urlSyncTimer) clearTimeout(urlSyncTimer);
  if (shareToastTimer) clearTimeout(shareToastTimer);
  window.removeEventListener("popstate", handlePopState);
  window.removeEventListener("keydown", handleGlobalKeydown);
});
</script>

<template>
  <TopBar
    :view="view"
    :loading="isAppLoading"
    @open-guide="openGuideModal('guide')"
    @open-search="isZoneSearchOpen = true"
    @open-settings="isSettingsOpen = true"
    @open-opendata="isOpenDataOpen = true"
    @share="handleShare"
  />

  <InstallBanner
    :suppressed="isGuideOpen || isSettingsOpen || isOpenDataOpen || isWeatherOpen || isShareOpen || isZoneSearchOpen || isYearlyHourPickerOpen || isLegalOpen || hasSelection"
  />

  <main>
    <MapView
      ref="mapViewRef"
      :view="view"
      :maps="maps"
      :date="date"
      :hour="hour"
      :minute="minute"
      :areas="areas"
      :crowding="crowding"
      :attendance="attendance"
      :movements="movements"
      :medians="medians"
      :selected-area-id="selectedAreaId"
      :selected-movement="selectedMovement"
      :initial-camera="initialMapCamera"
      :suppress-initial-camera-save="Boolean(initialDeepLink?.camera)"
      @update:maps="maps = $event"
      @select-area="selectedAreaId = $event"
      @select-movement="selectedMovement = $event"
      @camera-change="currentCamera = $event"
      @share="handleShare"
    />

    <BottomSheet
      :view="view"
      :areas="areas"
      :date="date"
      :hour="hour"
      :minute="minute"
      :crowding="crowding"
      :attendance="attendance"
      :movements="movements"
      :medians="medians"
      :selected-area-id="selectedAreaId"
      :selected-movement="selectedMovement"
      :yearly-stats="activeYearStats"
      :yearly-slot-mode="yearlySlotMode"
      :loading-yearly="isActiveYearlyLoading"
      :weekday-zone-profiles="weekdayZoneProfiles"
      :weekday-arc-profiles="activeWeekdayArcProfiles"
      :weekday-arc-profiles-by-dow="weekdayArcProfilesByDow"
      :active-weather="activeWeather"
      :yearly-weather="activeYearWeather"
      @close="clearSelection"
      @update:hour="handleHourFromChart"
      @update:time="handleTimeFromChart"
      @update:date="date = $event"
      @update:view="view = $event"
      @update:yearly-slot-mode="yearlySlotMode = $event"
      @select-movement="handleSelectMovementFromSheet"
      @select-area="handleSelectAreaFromSheet"
      @open-weather="isWeatherOpen = true"
      @open-hour-picker="isYearlyHourPickerOpen = true"
      @share="handleShare"
    />

    <BottomDock
      :date="date"
      :hour="hour"
      :minute="minute"
      :min-date="minDate"
      :max-date="maxDate"
      :latest-date="latestDate"
      :latest-hour="latestHour"
      :latest-minute="latestMinute"
      :view="view"
      :range="timeMachineRange"
      :hourly-activity="hourlyActivity"
      :weekday-baseline="hourlyWeekdayBaseline"
      :yearly-activity="yearlyActivity"
      :weather="activeWeather"
      :snackbar="dockSnackbar"
      :loaded-bounds="loadedDateBounds"
      @update:date="date = $event"
      @update:hour="hour = $event"
      @update:minute="minute = $event"
      @update:view="view = $event"
      @update:range="timeMachineRange = $event"
      @select-moment="handleSelectMoment"
      @reset="handleResetToLatest"
      @jump-date="handleJumpToDate"
      @retry="loadDateData(date)"
      @open-weather="isWeatherOpen = true"
    />

    <SettingsModal
      :open="isSettingsOpen"
      @close="isSettingsOpen = false"
      @open-about="handleOpenAboutFromSettings"
    />
    <OpenDataModal :open="isOpenDataOpen" @close="isOpenDataOpen = false" />
    <ZoneSearchModal
      :open="isZoneSearchOpen"
      :view="view"
      :areas="areas"
      :date="date"
      :hour="hour"
      :minute="minute"
      :crowding="crowding"
      :attendance="attendance"
      :movements="movements"
      :medians="medians"
      @close="isZoneSearchOpen = false"
      @select-area="handleSelectAreaFromSheet"
      @select-movement="handleSelectMovementFromSheet"
    />
    <WeatherModal
      :open="isWeatherOpen"
      :detail="activeWeatherDetail"
      :selected-hour="hour"
      :selected-minute="minute"
      @close="isWeatherOpen = false"
      @select-hour="handleHourFromChart"
    />
    <DateTimePickerModal
      :open="isYearlyHourPickerOpen"
      initial-tab="time"
      :hour-only="true"
      :date="date"
      :hour="hour"
      :minute="0"
      :min-date="minDate"
      :max-date="maxDate"
      :latest-date="latestDate"
      :accent-hex="activeViewAccentHex"
      :hourly-activity="[]"
      @close="isYearlyHourPickerOpen = false"
      @update:hour="handleHourFromChart"
      @update:minute="() => {}"
    />
    <ShareModal
      :open="isShareOpen"
      :url="shareModalUrl"
      :title="shareModalTitle"
      :preview-data-url="sharePreviewDataUrl"
      :is-rendering="isRenderingSnapshot"
      :show-place-labels="shareShowPlaceLabels"
      :can-native-share-image="canNativeShareImage"
      :can-native-share-link="canNativeShareLink"
      :can-copy-image="canCopyImage"
      :can-export-timelapse="canExportTimelapse"
      @close="isShareOpen = false"
      @share-image="handleShareSnapshotImage"
      @save-image="handleSaveSnapshotImage"
      @copy-image="handleCopySnapshotImage"
      @share-link="handleNativeShareLink"
      @copy-link="handleCopyShareLink"
      @update:show-place-labels="handleToggleSharePlaceLabels"
      @export-timelapse="handleExportTimelapse"
    />

    <!-- Floating timelapse recording progress pill -->
    <Teleport to="body">
      <div v-if="timelapseState.active" class="timelapse-hud" role="status" aria-live="polite">
        <span class="tl-rec-dot" aria-hidden="true" />
        <div class="tl-rec-body">
          <div class="tl-rec-row">
            <span class="tl-rec-label">{{ t("share.recordingTimelapse") }}</span>
            <span class="tl-rec-clock">{{ timelapseState.clockLabel }}</span>
          </div>
          <div class="tl-rec-track">
            <div
              class="tl-rec-fill"
              :style="{ width: `${Math.round(timelapseState.progress * 100)}%` }"
            />
          </div>
        </div>
        <button type="button" class="tl-rec-cancel" @click="cancelTimelapseExport">
          {{ t("share.timelapseCancel") }}
        </button>
      </div>
    </Teleport>
    <GuideModal
      :open="isGuideOpen"
      :initial-tab="guideInitialTab"
      @close="handleCloseGuide"
      @open-legal="openLegalModal"
    />
    <LegalModal
      :open="isLegalOpen"
      :tab="legalTab"
      @close="handleCloseLegal"
      @update:tab="handleLegalTabChange"
    />
    <InstallModal />
  </main>
</template>

<style lang="scss">
.timelapse-hud {
  position: fixed;
  top: max(18px, env(safe-area-inset-top));
  left: 50%;
  transform: translateX(-50%);
  z-index: 80;
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 270px;
  max-width: calc(100vw - 24px);
  padding: 10px 12px 10px 14px;
  border-radius: 999px;
  background: var(--md-surface-container-low);
  backdrop-filter: blur(22px) saturate(1.45);
  -webkit-backdrop-filter: blur(22px) saturate(1.45);
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);

  .tl-rec-dot {
    width: 10px;
    height: 10px;
    border-radius: 50%;
    background: #ef4444;
    flex-shrink: 0;
    animation: tl-rec-pulse 1.1s ease-in-out infinite;
  }

  .tl-rec-body {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 5px;
  }

  .tl-rec-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    font-size: 12.5px;
    font-weight: 700;
  }

  .tl-rec-label {
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .tl-rec-clock {
    font-variant-numeric: tabular-nums;
    color: var(--md-primary);
    flex-shrink: 0;
  }

  .tl-rec-track {
    width: 100%;
    height: 4px;
    border-radius: 999px;
    background: var(--md-surface-container-highest);
    overflow: hidden;
  }

  .tl-rec-fill {
    height: 100%;
    border-radius: 999px;
    background: var(--md-primary);
    transition: width 90ms linear;
  }

  .tl-rec-cancel {
    height: 30px;
    padding: 0 12px;
    border-radius: 999px;
    border: 1px solid var(--md-outline-variant);
    background: var(--md-surface-container-high);
    color: var(--md-on-surface);
    font-family: var(--font-sans);
    font-size: 12px;
    font-weight: 700;
    cursor: pointer;
    flex-shrink: 0;
  }
}

@keyframes tl-rec-pulse {
  0%,
  100% {
    opacity: 1;
    transform: scale(1);
  }
  50% {
    opacity: 0.4;
    transform: scale(0.84);
  }
}
</style>
