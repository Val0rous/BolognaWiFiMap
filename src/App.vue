<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch, watchEffect } from "vue";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
  YearlyStatsCache,
  YearlyStatsSlot,
} from "@shared/types";
import TopBar from "@/components/TopBar.vue";
import MapView from "@/components/Map.vue";
import BottomDock, { type DockSnackbar } from "@/components/BottomDock.vue";
import BottomSheet from "@/components/BottomSheet.vue";
import SettingsModal from "@/components/SettingsModal.vue";
import OpenDataModal from "@/components/OpenDataModal.vue";
import GuideModal from "@/components/GuideModal.vue";
import InstallBanner from "@/components/InstallBanner.vue";
import InstallModal from "@/components/InstallModal.vue";
import LegalModal, { type LegalTab } from "@/components/LegalModal.vue";
import View, { type ViewType } from "@/utils/views";
import Maps, { type MapsType } from "@/utils/maps";
import { isContinuousTime, settings } from "@/utils/settings";
import { isBottomSheetSurfaceActive } from "@/utils/theme";
import { isInstallModalOpen } from "@/utils/pwa";
import { calculateDate, getCurrentTime, getLatestExpectedDate } from "@/utils/utils";
import {
  fetchAreas,
  fetchCrowdingAttendance,
  fetchMetadata,
  fetchMovements,
  fetchYearlyStats,
} from "@/scripts/api";
import type { SelectedMovement } from "@/scripts/polygons";
import { t } from "@/i18n";

const view = ref<ViewType>(View.Areas);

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

const maps = ref<MapsType>(Maps.Default);
const isSettingsOpen = ref(false);
const isOpenDataOpen = ref(false);
const isLegalOpen = ref(initialLegalTab !== null);
const legalTab = ref<LegalTab>(initialLegalTab ?? "privacy");
const isGuideOpen = ref(initialLegalTab === null && !hasSeenGuide());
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
    window.history.replaceState({}, "", "/");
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

// Respect Bologna's daily publish schedule: 3 days ago, or 4 days ago before daily updates publish (<10:00 UTC)
const expectedLatest = getLatestExpectedDate();
const minDate = ref<string>("2021-01-01");
const maxDate = ref<string>(expectedLatest);
const latestDate = ref<string>(expectedLatest);
const maxCrowdingDate = ref<string | null>(null);
const maxMovementsDate = ref<string | null>(null);
const date = ref<string>(expectedLatest);

// Default time & reset target = exact current local time when Interpolated + Continuous, else HH:00
const initialTime = getCurrentTime(isContinuousTime.value);
const latestHour = ref<number>(initialTime.hour);
const latestMinute = ref<number>(initialTime.minute);
const hour = ref<number>(initialTime.hour);
const minute = ref<number>(initialTime.minute);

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
    isGuideOpen.value ||
    isLegalOpen.value ||
    isInstallModalOpen.value;
});

// Merged normalized yearly activity points (epochMs -> 0..1) matching the selected area (or city-wide when none selected).
// Returns [] in Areas mode (static coverage zones have no temporal metric curve).
const yearlyActivity = computed<{ epochMs: number; value: number }[]>(() => {
  if (view.value === View.Areas) return [];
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
        if (v > peak) peak = v;
        rawPoints.push({
          epochMs: Date.parse(`${payload.dates[i]}T12:00:00Z`),
          value: v,
        });
      }
    } else if (selZone) {
      const z = payload.zones[selZone];
      if (!z) continue;
      for (let i = 0; i < payload.dates.length; i++) {
        const v =
          view.value === View.Attendance
            ? (z.a[i] ?? 0)
            : view.value === View.Movements || view.value === View.Medians
              ? (z.in[i] ?? 0) + (z.out[i] ?? 0)
              : (z.c[i] ?? 0);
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
          : view.value === View.Movements || view.value === View.Medians
            ? payload.city.movements
            : payload.city.crowding;

      for (let i = 0; i < payload.dates.length; i++) {
        const v = series[i] ?? 0;
        if (v > peak) peak = v;
        rawPoints.push({
          epochMs: Date.parse(`${payload.dates[i]}T12:00:00Z`),
          value: v,
        });
      }
    }
  }

  if (peak <= 0) return [];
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

// Detect if the active date failed to load or has no data for the active view (or hasn't been published yet)
const dockSnackbar = computed<DockSnackbar | null>(() => {
  if (view.value === View.Areas) return null;
  const d = date.value;
  if (loadingDates.value.has(d)) return null;

  if (failedDates.value.has(d)) {
    return {
      message: t("snackbar.fetchError").replace("{date}", d),
      isPending: false,
      jumpDate: null,
      isError: true,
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
      Boolean(maxCrowdingDate.value && d > maxCrowdingDate.value) || d > expectedLatest;
    const template = isPending ? t("snackbar.notPublishedYet") : t("snackbar.noData");
    const jumpTarget = isPending ? (maxCrowdingDate.value ?? latestDate.value) : null;

    return {
      message: template.replace("{metric}", metric).replace("{date}", d),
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
      Boolean(maxMovementsDate.value && d > maxMovementsDate.value) || d > expectedLatest;
    const template = isPending ? t("snackbar.notPublishedYet") : t("snackbar.noData");
    const jumpTarget = isPending ? (maxMovementsDate.value ?? latestDate.value) : null;

    return {
      message: template.replace("{metric}", metric).replace("{date}", d),
      isPending,
      jumpDate: jumpTarget && jumpTarget !== d ? jumpTarget : null,
    };
  }

  return null;
});

// Compute normalized 24-hour activity curve (0..1) for TimeMachine ribbon,
// matching the selected Area or Movement in Details (or city-wide when nothing is selected).
// Returns [] in Areas mode (static coverage polygons have no time-series metric).
const hourlyActivity = computed<number[]>(() => {
  if (view.value === View.Areas) return [];
  const totals = new Array<number>(24).fill(0);
  const d = date.value;
  const selZone = selectedAreaId.value;
  const selMov = selectedMovement.value;

  if (selMov) {
    const arr =
      view.value === View.Medians
        ? medians.value[d]?.[selMov.fromId]?.[selMov.toId]
        : movements.value[d]?.[selMov.fromId]?.[selMov.toId];
    if (arr) {
      for (let h = 0; h < 24; h++) totals[h] = arr[h] ?? 0;
    }
  } else if (selZone) {
    if (view.value === View.Crowding) {
      const arr = crowding.value[d]?.[selZone];
      if (arr) {
        for (let h = 0; h < 24; h++) totals[h] = arr[h] ?? 0;
      }
    } else if (view.value === View.Attendance) {
      const arr = attendance.value[d]?.[selZone];
      if (arr) {
        for (let h = 0; h < 24; h++) totals[h] = arr[h] ?? 0;
      }
    } else if (view.value === View.Movements || view.value === View.Medians) {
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
  } else if (view.value === View.Movements || view.value === View.Medians) {
    const dayMap = view.value === View.Movements ? movements.value[d] : medians.value[d];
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
  }

  let peak = 0;
  for (const v of totals) {
    if (v > peak) peak = v;
  }
  if (peak <= 0) return totals;
  return totals.map((v) => v / peak);
});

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
  if (view.value !== View.Movements && view.value !== View.Medians) {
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

// Load precompiled yearly slice JSON for active year & slot (plus previous year for Year-mode boundary continuity)
let yearlyFetchTimer: ReturnType<typeof setTimeout> | null = null;
watch([activeYear, activeYearlySlot], ([yr, slot]) => {
  if (yearlyFetchTimer) clearTimeout(yearlyFetchTimer);
  const key = `${yr}:${slot}`;
  const minYr = Number.parseInt(minDate.value.slice(0, 4), 10) || 2021;
  const run = () => {
    void loadYearlySlice(yr, slot);
    if (yr - 1 >= minYr && !yearlyStats.value[`${yr - 1}:${slot}`]) {
      void loadYearlySlice(yr - 1, slot);
    }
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

onMounted(async () => {
  window.addEventListener("popstate", handlePopState);
  try {
    const [metadata] = await Promise.all([fetchMetadata(), fetchAreas(areas)]);

    if (metadata) {
      const earliest = metadata.crowding_attendance.min_date ?? metadata.movements.min_date;
      const dbMaxCrowd = metadata.crowding_attendance.max_date;
      const dbMaxMov = metadata.movements.max_date;

      maxCrowdingDate.value = dbMaxCrowd;
      maxMovementsDate.value = dbMaxMov;

      if (earliest) minDate.value = earliest;

      const dbLatest = dbMaxCrowd ?? dbMaxMov;
      if (dbLatest) {
        // Allow scrubbing up to the newest available DB date, while default/reset stays at 3/4 days ago
        maxDate.value = dbLatest > expectedLatest ? dbLatest : expectedLatest;
        const defaultDate = dbLatest < expectedLatest ? dbLatest : expectedLatest;
        latestDate.value = defaultDate;
        date.value = defaultDate;
      }
    }

    await Promise.all([
      loadDateData(date.value),
      loadYearlySlice(activeYear.value, activeYearlySlot.value),
    ]);
    const minYr = Number.parseInt(minDate.value.slice(0, 4), 10) || 2021;
    if (activeYear.value - 1 >= minYr) {
      void loadYearlySlice(activeYear.value - 1, activeYearlySlot.value);
    }
  } finally {
    isBootLoading.value = false;
  }
});

onBeforeUnmount(() => {
  window.removeEventListener("popstate", handlePopState);
});
</script>

<template>
  <TopBar
    :view="view"
    :loading="isAppLoading"
    @open-guide="openGuideModal('guide')"
    @open-settings="isSettingsOpen = true"
    @open-opendata="isOpenDataOpen = true"
  />

  <InstallBanner
    :suppressed="isGuideOpen || isSettingsOpen || isOpenDataOpen || isLegalOpen || hasSelection"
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
      @update:maps="maps = $event"
      @select-area="selectedAreaId = $event"
      @select-movement="selectedMovement = $event"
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
      @close="clearSelection"
      @update:hour="handleHourFromChart"
      @update:time="handleTimeFromChart"
      @update:date="date = $event"
      @update:view="view = $event"
      @update:yearly-slot-mode="yearlySlotMode = $event"
      @select-movement="handleSelectMovementFromSheet"
      @select-area="handleSelectAreaFromSheet"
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
      :hourly-activity="hourlyActivity"
      :yearly-activity="yearlyActivity"
      :snackbar="dockSnackbar"
      @update:date="date = $event"
      @update:hour="hour = $event"
      @update:minute="minute = $event"
      @update:view="view = $event"
      @reset="handleResetToLatest"
      @jump-date="handleJumpToDate"
      @retry="loadDateData(date)"
    />

    <SettingsModal
      :open="isSettingsOpen"
      @close="isSettingsOpen = false"
      @open-about="handleOpenAboutFromSettings"
    />
    <OpenDataModal :open="isOpenDataOpen" @close="isOpenDataOpen = false" />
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
