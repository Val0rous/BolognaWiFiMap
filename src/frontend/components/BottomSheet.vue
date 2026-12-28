<script setup lang="ts">
import { computed, ref, watch } from "vue";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
  WeekdayArcsPayload,
  WeekdayZonesPayload,
  YearlyStatsPayload,
  YearlyWeatherPayload,
} from "@shared/types";
import { computeZoneTravelTime, type SelectedMovement } from "@/scripts/polygons";
import IconClose from "@/components/icons/IconClose.vue";
import MetricChart, { type ChartBaseline, type ChartSeries } from "./MetricChart.vue";
import YearlyChart, { type YearlySeries } from "./YearlyChart.vue";
import WeatherBadge from "./WeatherBadge.vue";
import { computeDailyPrecipTotals, type ActiveWeatherSample } from "@/utils/weather";
import View, { type ViewType } from "@/utils/views";
import { isDark } from "@/utils/theme";
import { settings } from "@/utils/settings";
import {
  formatClockTime,
  formatDistanceMeters,
  formatDurationSeconds,
  formatHourClock,
  formatSpeedKmh,
  sampleHourlyMedian,
  sampleHourlyValue,
} from "@/utils/utils";
import { getMovementDistanceMeters, streetRoutes } from "@/scripts/streetRoutes";
import { intlLocale, t } from "@/i18n";

const props = withDefaults(
  defineProps<{
    view: ViewType;
    areas: Area[];
    date: string;
    hour: number;
    minute: number;
    crowding: CrowdingByDate;
    attendance: AttendanceByDate;
    movements: MovementsByDate;
    medians: MediansByDate;
    selectedAreaId: string | null;
    selectedMovement: SelectedMovement | null;
    yearlyStats: YearlyStatsPayload | null;
    yearlySlotMode: "max" | "hour";
    loadingYearly?: boolean;
    weekdayZoneProfiles?: WeekdayZonesPayload | null;
    weekdayArcProfiles?: WeekdayArcsPayload | null;
    weekdayArcProfilesByDow?: Record<number, WeekdayArcsPayload>;
    activeWeather?: ActiveWeatherSample | null;
    yearlyWeather?: YearlyWeatherPayload | null;
  }>(),
  {
    loadingYearly: false,
    weekdayZoneProfiles: null,
    weekdayArcProfiles: null,
    weekdayArcProfilesByDow: () => ({}),
    activeWeather: null,
    yearlyWeather: null,
  }
);

const emit = defineEmits<{
  close: [];
  "update:hour": [hour: number];
  "update:time": [time: { hour: number; minute: number }];
  "update:date": [date: string];
  "update:view": [view: ViewType];
  "update:yearly-slot-mode": [mode: "max" | "hour"];
  "select-movement": [movement: SelectedMovement];
  "select-area": [zoneId: string];
  "open-weather": [];
  "open-hour-picker": [];
  share: [];
}>();

const chartScope = ref<"day" | "year">("day");
const activeYear = computed(() => Number.parseInt(props.date.slice(0, 4), 10) || 2026);
const formattedDate = computed(() => {
  const d = new Date(`${props.date}T12:00:00Z`);
  if (Number.isNaN(d.getTime())) return props.date;
  return new Intl.DateTimeFormat(intlLocale.value, {
    weekday: "short",
    month: "short",
    day: "numeric",
    year: "numeric",
    timeZone: "UTC",
  }).format(d);
});
const yearlyDailyPrecip = computed<number[]>(() =>
  props.yearlyStats ? computeDailyPrecipTotals(props.yearlyWeather, props.yearlyStats.dates) : []
);
const discreteHourLabel = computed(() => formatHourClock(props.hour, settings.use24HourTime));

const isOpen = computed(() => props.selectedAreaId !== null || props.selectedMovement !== null);

// Mobile-only (< 960px) 2-detent expandable sheet state:
// Opens at HALF (min(62dvh, 520px)); swipe UP expands to FULL; swipe DOWN collapses FULL -> HALF, or dismisses HALF.
const isExpanded = ref(false);
const dragHeightPx = ref<number | null>(null);
const dismissOffsetY = ref(0);
const isSheetDragging = ref(false);

watch(isOpen, (open) => {
  if (!open) {
    isExpanded.value = false;
    dragHeightPx.value = null;
    dismissOffsetY.value = 0;
    isSheetDragging.value = false;
  }
});

let sheetTouchStartX = 0;
let sheetTouchStartY = 0;
let sheetTouchStartTime = 0;
let sheetBaseHeight = 0;
let sheetHalfHeight = 0;
let sheetFullHeight = 0;
let sheetTracking = false;
let sheetLocked = false;
let sheetStartedInScroll = false;

function computeSheetDetents() {
  const vh = typeof window !== "undefined" ? window.innerHeight : 800;
  const half = Math.min(vh * 0.62, 520);
  const full = Math.max(half + 120, vh - 14);
  return { half, full };
}

function onSheetTouchStart(e: TouchEvent) {
  if (typeof window === "undefined" || window.innerWidth >= 960) return;
  if (e.touches.length !== 1) return;
  const target = e.target as HTMLElement | null;
  if (target?.closest("svg, select, input[type='range']")) return;

  const surface = e.currentTarget as HTMLElement | null;
  const scrollEl = surface?.querySelector(".sheet-body") as HTMLElement | null;
  sheetStartedInScroll = scrollEl ? scrollEl.contains(target) : false;

  const { half, full } = computeSheetDetents();
  sheetHalfHeight = half;
  sheetFullHeight = full;
  sheetBaseHeight = isExpanded.value ? full : half;

  const touch = e.touches[0]!;
  sheetTouchStartX = touch.clientX;
  sheetTouchStartY = touch.clientY;
  sheetTouchStartTime = performance.now();
  sheetTracking = true;
  sheetLocked = false;
}

function onSheetTouchMove(e: TouchEvent) {
  if (!sheetTracking || e.touches.length !== 1) return;
  const touch = e.touches[0]!;
  const dx = touch.clientX - sheetTouchStartX;
  const dy = touch.clientY - sheetTouchStartY;

  if (!sheetLocked) {
    if (Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy)) {
      sheetTracking = false;
      return;
    }
    if (Math.abs(dy) <= 6) return;

    const surface = e.currentTarget as HTMLElement | null;
    const scrollEl = surface?.querySelector(".sheet-body") as HTMLElement | null;
    const scrollTop = scrollEl?.scrollTop ?? 0;

    if (isExpanded.value) {
      // At FULL: swipe UP scrolls inner content normally; swipe DOWN collapses only when scrolled to top (or outside body)
      if (dy < 0) {
        sheetTracking = false;
        return;
      }
      if (sheetStartedInScroll && scrollTop > 1) {
        sheetTracking = false;
        return;
      }
    } else {
      // At HALF: swipe UP anywhere expands the sheet first; swipe DOWN dismisses when at top of scroll (or handle/header)
      if (dy > 0 && sheetStartedInScroll && scrollTop > 1) {
        sheetTracking = false;
        return;
      }
    }

    sheetLocked = true;
    isSheetDragging.value = true;
  }

  e.preventDefault();
  const rawHeight = sheetBaseHeight - dy;
  if (rawHeight >= sheetHalfHeight) {
    dragHeightPx.value = Math.min(sheetFullHeight, rawHeight);
    dismissOffsetY.value = 0;
  } else {
    dragHeightPx.value = sheetHalfHeight;
    dismissOffsetY.value = sheetHalfHeight - rawHeight;
  }
}

function onSheetTouchEnd() {
  if (!sheetTracking) return;
  const wasLocked = sheetLocked;
  const currentH = dragHeightPx.value ?? sheetBaseHeight;
  const currentDismiss = dismissOffsetY.value;
  const elapsed = Math.max(1, performance.now() - sheetTouchStartTime);
  const deltaFromBase = (sheetBaseHeight - currentH) + currentDismiss; // positive = dragged down, negative = dragged up
  const velocityY = deltaFromBase / elapsed; // px/ms

  sheetTracking = false;
  sheetLocked = false;
  isSheetDragging.value = false;
  dragHeightPx.value = null;
  dismissOffsetY.value = 0;

  if (!wasLocked) return;

  if (!isExpanded.value) {
    // Started at HALF
    if (currentDismiss > 88 || (currentDismiss > 32 && velocityY > 0.45)) {
      emit("close");
    } else if (currentH > sheetHalfHeight + 52 || velocityY < -0.35) {
      isExpanded.value = true;
    }
  } else {
    // Started at FULL
    if (currentDismiss > 96) {
      isExpanded.value = false;
      emit("close");
    } else if (currentH < sheetFullHeight - 52 || velocityY > 0.35) {
      isExpanded.value = false;
    }
  }
}

const sheetDynamicStyle = computed(() => {
  if (isSheetDragging.value) {
    return {
      height: dragHeightPx.value !== null ? `${Math.round(dragHeightPx.value)}px` : undefined,
      maxHeight: dragHeightPx.value !== null ? `${Math.round(dragHeightPx.value)}px` : undefined,
      transform: dismissOffsetY.value > 0 ? `translateY(${Math.round(dismissOffsetY.value)}px)` : undefined,
      transition: "none",
    };
  }
  return undefined;
});

const sheetTouchListeners = {
  touchstart: onSheetTouchStart,
  touchmove: onSheetTouchMove,
  touchend: onSheetTouchEnd,
  touchcancel: onSheetTouchEnd,
};

function handleYearlyHourClick() {
  if (props.yearlySlotMode === "hour") {
    emit("open-hour-picker");
  } else {
    emit("update:yearly-slot-mode", "hour");
  }
}
const isPassengerFlowView = computed(() => props.view === View.Movements);
const isTravelTimeView = computed(() => props.view === View.Medians);

const modeButtons = computed(() => [
  { id: View.Crowding, label: t("views.crowding"), cls: "crowding" },
  { id: View.Attendance, label: t("views.attendance"), cls: "attendance" },
  { id: View.Movements, label: t("views.movements"), cls: "movements" },
  { id: View.Medians, label: t("views.medians"), cls: "medians" },
]);

const handleModeSelect = (targetView: ViewType) => {
  if (
    props.selectedMovement &&
    (targetView === View.Crowding || targetView === View.Attendance)
  ) {
    return;
  }
  emit("update:view", targetView);
};

const areaById = computed(() => new Map(props.areas.map((a) => [a.zone_id, a])));

const selectedArea = computed(() =>
  props.selectedAreaId ? (areaById.value.get(props.selectedAreaId) ?? null) : null
);

// Keep the last loaded date visible during brief in-flight fetches so charts & cards never collapse to 0 or wobble
const lastPresenceDate = ref(props.date);
const lastMovDate = ref(props.date);

watch(
  [() => props.date, () => props.crowding, () => props.attendance],
  ([d, c, a]) => {
    if (d in c || d in a) lastPresenceDate.value = d;
  },
  { immediate: true }
);

watch(
  [() => props.date, () => props.movements, () => props.medians],
  ([d, m, med]) => {
    if (d in m || d in med) lastMovDate.value = d;
  },
  { immediate: true }
);

const effectivePresenceDate = computed(() =>
  props.date in props.crowding || props.date in props.attendance ? props.date : lastPresenceDate.value
);

const effectiveMovDate = computed(() =>
  props.date in props.movements || props.date in props.medians ? props.date : lastMovDate.value
);

const areaCrowding = computed<number[]>(() => {
  if (!props.selectedAreaId) return [];
  return props.crowding[effectivePresenceDate.value]?.[props.selectedAreaId] ?? new Array(24).fill(0);
});

const areaAttendance = computed<number[]>(() => {
  if (!props.selectedAreaId) return [];
  return props.attendance[effectivePresenceDate.value]?.[props.selectedAreaId] ?? new Array(24).fill(0);
});

// 24-hour inflow & outflow series for the selected area
const areaHourlyFlow = computed<{ inflow: number[]; outflow: number[] }>(() => {
  const inflow = new Array<number>(24).fill(0);
  const outflow = new Array<number>(24).fill(0);
  if (!props.selectedAreaId) return { inflow, outflow };

  const daily = props.movements[effectiveMovDate.value];
  if (!daily) return { inflow, outflow };

  for (const fromId of Object.keys(daily)) {
    const dests = daily[fromId];
    if (!dests) continue;
    if (fromId === props.selectedAreaId) {
      for (const toId of Object.keys(dests)) {
        if (toId === fromId) continue;
        const arr = dests[toId];
        if (!arr) continue;
        for (let h = 0; h < 24; h++) outflow[h] = (outflow[h] ?? 0) + (arr[h] ?? 0);
      }
    } else if (dests[props.selectedAreaId]) {
      const arr = dests[props.selectedAreaId];
      if (!arr) continue;
      for (let h = 0; h < 24; h++) inflow[h] = (inflow[h] ?? 0) + (arr[h] ?? 0);
    }
  }
  return { inflow, outflow };
});

function computeStats(arr: number[]) {
  if (arr.length === 0) return { peak: 0, avg: 0, total: 0 };
  let peak = 0;
  let total = 0;
  let nonZeroCount = 0;
  for (const v of arr) {
    if (v > peak) peak = v;
    total += v;
    if (v > 0) nonZeroCount++;
  }
  return {
    peak,
    avg: nonZeroCount > 0 ? Math.round(total / nonZeroCount) : 0,
    total,
  };
}

const crowdingStats = computed(() => computeStats(areaCrowding.value));
const attendanceStats = computed(() => computeStats(areaAttendance.value));
const inflowStats = computed(() => computeStats(areaHourlyFlow.value.inflow));
const outflowStats = computed(() => computeStats(areaHourlyFlow.value.outflow));

const areaChartSeries = computed<ChartSeries[]>(() => [
  {
    label: t("sheet.crowding"),
    values: areaCrowding.value,
    color: isDark.value ? "#FFB74D" : "#FB8C00",
    type: "line",
  },
  {
    label: t("sheet.attendance"),
    values: areaAttendance.value,
    color: isDark.value ? "#EF6C6A" : "#E53935",
    type: "line",
  },
]);

const activeDateDow = computed<number>(() => {
  const d = new Date(`${props.date}T12:00:00Z`);
  return Number.isNaN(d.getTime()) ? 0 : (d.getUTCDay() + 6) % 7;
});

const typicalWeekdayLabel = computed<string>(() => {
  const d = new Date(`${props.date}T12:00:00Z`);
  if (Number.isNaN(d.getTime())) return "";
  const raw = new Intl.DateTimeFormat(intlLocale.value, {
    weekday: "short",
    timeZone: "UTC",
  })
    .format(d)
    .replace(/\.$/, "");
  const cap = raw.charAt(0).toUpperCase() + raw.slice(1);
  return t("sheet.typicalWeekday").replace("{day}", cap);
});

function matrixMax(mat: number[][] | undefined): number {
  if (!mat) return 0;
  let m = 0;
  for (const row of mat) {
    for (const v of row) {
      if (v > m) m = v;
    }
  }
  return m;
}

const areaPresenceBaseline = computed<ChartBaseline | null>(() => {
  if (!props.selectedAreaId || !props.weekdayZoneProfiles) return null;
  const zp = props.weekdayZoneProfiles.zones[props.selectedAreaId];
  if (!zp) return null;
  const dow = activeDateDow.value;
  const values = props.view === View.Attendance ? zp.a[dow] : zp.c[dow];
  if (!values || values.length !== 24 || !values.some((v) => v > 0)) return null;
  const weekPeak = Math.max(matrixMax(zp.c), matrixMax(zp.a)) * 1.15;
  return { label: typicalWeekdayLabel.value, values, scaleFloor: weekPeak };
});

const areaFlowBaseline = computed<ChartBaseline | null>(() => {
  if (!props.selectedAreaId || !props.weekdayZoneProfiles) return null;
  const zp = props.weekdayZoneProfiles.zones[props.selectedAreaId];
  if (!zp) return null;
  const values = zp.f[activeDateDow.value];
  if (!values || values.length !== 24 || !values.some((v) => v > 0)) return null;
  const weekPeak = matrixMax(zp.f) * 1.15;
  return { label: typicalWeekdayLabel.value, values, scaleFloor: weekPeak };
});

const movementBaseline = computed<ChartBaseline | null>(() => {
  if (!props.selectedMovement || !props.weekdayArcProfiles) return null;
  const key = `${props.selectedMovement.fromId}|${props.selectedMovement.toId}`;
  const ap = props.weekdayArcProfiles.pairs[key];
  if (!ap) return null;
  const isMedians = props.view === View.Medians;
  const values = isMedians ? ap.m : ap.p;
  if (!values || values.length !== 24 || !values.some((v) => v > 0)) return null;
  let weekPeak = Math.max(...values);
  for (const payload of Object.values(props.weekdayArcProfilesByDow ?? {})) {
    const pair = payload?.pairs?.[key];
    if (!pair) continue;
    const arr = isMedians ? pair.m : pair.p;
    for (const v of arr) {
      if (v > weekPeak) weekPeak = v;
    }
  }
  return {
    label: typicalWeekdayLabel.value,
    values,
    scaleWithIndex: isMedians ? 1 : 0,
    scaleFloor: weekPeak * 1.15,
  };
});

// 24-hour passenger-weighted avg incoming & outgoing travel times (seconds) for the selected area
const areaHourlyTravelTime = computed<{ incoming: number[]; outgoing: number[] }>(() => {
  const inSum = new Array<number>(24).fill(0);
  const inW = new Array<number>(24).fill(0);
  const outSum = new Array<number>(24).fill(0);
  const outW = new Array<number>(24).fill(0);
  if (!props.selectedAreaId) return { incoming: inSum, outgoing: outSum };

  const dailyMed = props.medians[effectiveMovDate.value];
  const dailyPass = props.movements[effectiveMovDate.value];
  if (!dailyMed) return { incoming: inSum, outgoing: outSum };

  for (const fromId of Object.keys(dailyMed)) {
    const dests = dailyMed[fromId];
    if (!dests) continue;
    if (fromId === props.selectedAreaId) {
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
          outSum[h] = (outSum[h] ?? 0) + m * w;
          outW[h] = (outW[h] ?? 0) + w;
        }
      }
    } else if (dests[props.selectedAreaId]) {
      const medArr = dests[props.selectedAreaId];
      if (!medArr) continue;
      const passArr = dailyPass?.[fromId]?.[props.selectedAreaId];
      for (let h = 0; h < 24; h++) {
        const m = medArr[h] ?? 0;
        if (m <= 0) continue;
        const p = passArr?.[h] ?? 0;
        const w = p > 0 ? p : 1;
        inSum[h] = (inSum[h] ?? 0) + m * w;
        inW[h] = (inW[h] ?? 0) + w;
      }
    }
  }

  return {
    incoming: inSum.map((s, h) => ((inW[h] ?? 0) > 0 ? Math.round(s / (inW[h] ?? 1)) : 0)),
    outgoing: outSum.map((s, h) => ((outW[h] ?? 0) > 0 ? Math.round(s / (outW[h] ?? 1)) : 0)),
  };
});

const areaTravelTimeNow = computed(() => {
  if (!props.selectedAreaId) {
    return { avgIncomingSec: 0, avgOutgoingSec: 0, avgOverallSec: 0, avgSpeedKmh: 0, hasData: false };
  }
  // Touch streetRoutes.value so estimated speed updates once street-routes.json loads
  void streetRoutes.value;
  return computeZoneTravelTime({
    zoneId: props.selectedAreaId,
    areas: props.areas,
    date: effectiveMovDate.value,
    hour: props.hour,
    minute: props.minute,
    interpolated: settings.dataMode === "interpolated",
    movements: props.movements,
    medians: props.medians,
    useStreetDistance: settings.movementPathMode !== "arcs",
  });
});

const areaTravelTimeSpeedLabel = computed<string>(() => {
  const spd = areaTravelTimeNow.value.avgSpeedKmh;
  if (!Number.isFinite(spd) || spd <= 0) return t("sheet.noData");
  return spd < 10 ? `${spd.toFixed(1)} km/h` : `${Math.round(spd)} km/h`;
});

const incomingTimeStats = computed(() => computeStats(areaHourlyTravelTime.value.incoming));
const outgoingTimeStats = computed(() => computeStats(areaHourlyTravelTime.value.outgoing));

const areaFlowChartSeries = computed<ChartSeries[]>(() => [
  {
    label: t("sheet.inflow"),
    values: areaHourlyFlow.value.inflow,
    color: isDark.value ? "#B39DDB" : "#673AB7",
    type: "line",
  },
  {
    label: t("sheet.outflow"),
    values: areaHourlyFlow.value.outflow,
    color: isDark.value ? "#9FA8DA" : "#3F51B5",
    type: "line",
  },
]);

const areaTravelTimeChartSeries = computed<ChartSeries[]>(() => [
  {
    label: t("sheet.incomingTime"),
    values: areaHourlyTravelTime.value.incoming,
    color: isDark.value ? "#F48FB1" : "#D81B60",
    type: "line",
  },
  {
    label: t("sheet.outgoingTime"),
    values: areaHourlyTravelTime.value.outgoing,
    color: isDark.value ? "#CE93D8" : "#9C27B0",
    type: "line",
  },
]);

const selectedAreaYearly = computed(() => {
  if (!props.selectedAreaId || !props.yearlyStats) return null;
  return props.yearlyStats.zones[props.selectedAreaId] ?? null;
});

const hasYearlyData = computed(
  () => Boolean(props.yearlyStats && props.yearlyStats.dates.length > 0 && selectedAreaYearly.value)
);

const areaYearlyPresenceSeries = computed<YearlySeries[]>(() => {
  const z = selectedAreaYearly.value;
  if (!z) return [];
  return [
    {
      label: t("sheet.crowding"),
      values: z.c,
      color: isDark.value ? "#FFB74D" : "#FB8C00",
    },
    {
      label: t("sheet.attendance"),
      values: z.a,
      color: isDark.value ? "#EF6C6A" : "#E53935",
    },
  ];
});

const areaYearlyFlowSeries = computed<YearlySeries[]>(() => {
  const z = selectedAreaYearly.value;
  if (!z) return [];
  return [
    {
      label: t("sheet.inflow"),
      values: z.in,
      color: isDark.value ? "#B39DDB" : "#673AB7",
    },
    {
      label: t("sheet.outflow"),
      values: z.out,
      color: isDark.value ? "#9FA8DA" : "#3F51B5",
    },
  ];
});

const areaYearlyTravelTimeSeries = computed<YearlySeries[]>(() => {
  if (!props.selectedAreaId || !props.yearlyStats || !props.yearlyStats.pairs) return [];
  const n = props.yearlyStats.dates.length;
  if (n === 0) return [];
  const inSum = new Float64Array(n);
  const inW = new Float64Array(n);
  const outSum = new Float64Array(n);
  const outW = new Float64Array(n);

  for (const [key, ps] of Object.entries(props.yearlyStats.pairs)) {
    const sep = key.indexOf("|");
    if (sep <= 0) continue;
    const fromId = key.slice(0, sep);
    const toId = key.slice(sep + 1);
    if (fromId !== props.selectedAreaId && toId !== props.selectedAreaId) continue;
    const len = Math.min(n, ps.m.length);
    const isOut = fromId === props.selectedAreaId;
    for (let i = 0; i < len; i++) {
      const m = ps.m[i] ?? 0;
      if (m <= 0) continue;
      const p = ps.p[i] ?? 0;
      const w = p > 0 ? p : 1;
      if (isOut) {
        outSum[i] = (outSum[i] ?? 0) + m * w;
        outW[i] = (outW[i] ?? 0) + w;
      } else {
        inSum[i] = (inSum[i] ?? 0) + m * w;
        inW[i] = (inW[i] ?? 0) + w;
      }
    }
  }

  const incoming = Array.from({ length: n }, (_, i) =>
    (inW[i] ?? 0) > 0 ? Math.round((inSum[i] ?? 0) / (inW[i] ?? 1)) : 0
  );
  const outgoing = Array.from({ length: n }, (_, i) =>
    (outW[i] ?? 0) > 0 ? Math.round((outSum[i] ?? 0) / (outW[i] ?? 1)) : 0
  );
  const fmt = (v: number) => (v > 0 ? formatDurationSeconds(v) : t("sheet.noData"));

  return [
    {
      label: t("sheet.incomingTime"),
      values: incoming,
      color: isDark.value ? "#F48FB1" : "#D81B60",
      formatValue: fmt,
    },
    {
      label: t("sheet.outgoingTime"),
      values: outgoing,
      color: isDark.value ? "#CE93D8" : "#9C27B0",
      formatValue: fmt,
    },
  ];
});

const selectedMovementYearly = computed(() => {
  if (!props.selectedMovement || !props.yearlyStats) return null;
  const key = `${props.selectedMovement.fromId}|${props.selectedMovement.toId}`;
  const existing = props.yearlyStats.pairs?.[key];
  if (existing) return existing;
  // Keep Day|Year toggle stable even at quiet discrete hours (e.g. 03:00) where this pair had 0 trips
  const n = props.yearlyStats.dates.length;
  return n > 0 ? { p: new Array<number>(n).fill(0), m: new Array<number>(n).fill(0) } : null;
});

const hasMovementYearlyData = computed(() =>
  Boolean(props.yearlyStats && props.yearlyStats.dates.length > 0)
);

const movementYearlySeries = computed<YearlySeries[]>(() => {
  const p = selectedMovementYearly.value;
  if (!p) return [];
  return [
    {
      label: t("sheet.passengers"),
      values: p.p,
      color: isDark.value ? "#B39DDB" : "#673AB7",
    },
    {
      label: t("sheet.medianTime"),
      values: p.m,
      color: isDark.value ? "#F48FB1" : "#D81B60",
      formatValue: (v: number) => (v > 0 ? formatDurationSeconds(v) : t("sheet.noData")),
    },
  ];
});

const isInterpolated = computed(() => settings.dataMode === "interpolated");

// Current hourly (or interpolated) inflow/outflow/net flow for the selected area
const areaFlow = computed(() => {
  const inf = sampleHourlyValue(
    areaHourlyFlow.value.inflow,
    props.hour,
    props.minute,
    isInterpolated.value
  );
  const outf = sampleHourlyValue(
    areaHourlyFlow.value.outflow,
    props.hour,
    props.minute,
    isInterpolated.value
  );
  const inflow = Number.isFinite(inf) ? Math.round(inf) : 0;
  const outflow = Number.isFinite(outf) ? Math.round(outf) : 0;
  return { inflow, outflow, net: inflow - outflow, hasFlow: inflow > 0 || outflow > 0 };
});

// Top outgoing movement connections for the selected area at the current hour
const areaConnections = computed(() => {
  if (!props.selectedAreaId) return [];
  const outgoing = props.movements[effectiveMovDate.value]?.[props.selectedAreaId];
  const outgoingMedians = props.medians[effectiveMovDate.value]?.[props.selectedAreaId];
  if (!outgoing && !outgoingMedians) return [];

  const toIds = new Set<string>([
    ...Object.keys(outgoing ?? {}),
    ...Object.keys(outgoingMedians ?? {}),
  ]);
  const list: { toId: string; toName: string; passengers: number; medianSec: number }[] = [];
  for (const toId of toIds) {
    if (toId === props.selectedAreaId) continue;
    const pass = outgoing?.[toId]?.[props.hour] ?? 0;
    const med = outgoingMedians?.[toId]?.[props.hour] ?? 0;
    if (props.view === View.Medians ? med <= 0 : pass <= 0) continue;
    const toArea = areaById.value.get(toId);
    list.push({
      toId,
      toName: toArea?.zone_name ?? toId,
      passengers: pass,
      medianSec: med,
    });
  }

  return list
    .sort((a, b) =>
      props.view === View.Medians
        ? b.medianSec - a.medianSec || b.passengers - a.passengers
        : b.passengers - a.passengers
    )
    .slice(0, 6);
});

// Movement detail data
const fromArea = computed(() =>
  props.selectedMovement ? (areaById.value.get(props.selectedMovement.fromId) ?? null) : null
);
const toArea = computed(() =>
  props.selectedMovement ? (areaById.value.get(props.selectedMovement.toId) ?? null) : null
);

const movementPassengers = computed<number[]>(() => {
  if (!props.selectedMovement) return [];
  return (
    props.movements[effectiveMovDate.value]?.[props.selectedMovement.fromId]?.[props.selectedMovement.toId] ??
    new Array(24).fill(0)
  );
});

const movementMedians = computed<number[]>(() => {
  if (!props.selectedMovement) return [];
  return (
    props.medians[effectiveMovDate.value]?.[props.selectedMovement.fromId]?.[props.selectedMovement.toId] ??
    new Array(24).fill(0)
  );
});

const passengersStats = computed(() => computeStats(movementPassengers.value));
const mediansStats = computed(() => computeStats(movementMedians.value));

const movementDistanceInfo = computed<{ meters: number; isStreet: boolean }>(() => {
  if (!fromArea.value || !toArea.value) return { meters: 0, isStreet: false };
  // Touch streetRoutes.value so distance reactively upgrades once street-routes.json loads
  void streetRoutes.value;
  return getMovementDistanceMeters(
    fromArea.value.zone_id,
    toArea.value.zone_id,
    fromArea.value.latitude,
    fromArea.value.longitude,
    toArea.value.latitude,
    toArea.value.longitude,
    settings.movementPathMode !== "arcs"
  );
});

const movementDistanceMeters = computed<number>(() => movementDistanceInfo.value.meters);

const currentAreaCrowding = computed(() => {
  const v = sampleHourlyValue(areaCrowding.value, props.hour, props.minute, isInterpolated.value);
  return Number.isFinite(v) ? Math.round(v) : 0;
});

const currentAreaAttendance = computed(() => {
  const v = sampleHourlyValue(areaAttendance.value, props.hour, props.minute, isInterpolated.value);
  return Number.isFinite(v) ? Math.round(v) : 0;
});

const currentMovementPassengers = computed(() => {
  const v = sampleHourlyValue(
    movementPassengers.value,
    props.hour,
    props.minute,
    isInterpolated.value
  );
  return Number.isFinite(v) ? Math.round(v) : 0;
});

const currentMovementMedian = computed(() => {
  const v = sampleHourlyMedian(
    movementMedians.value,
    props.hour,
    props.minute,
    isInterpolated.value
  );
  return Number.isFinite(v) ? Math.round(v) : 0;
});

const movementSpeedLabel = computed<string>(() => {
  return formatSpeedKmh(movementDistanceMeters.value, currentMovementMedian.value) ?? t("sheet.noData");
});

const hasReverseMovement = computed(() => {
  if (!props.selectedMovement) return false;
  const rev = props.movements[props.date]?.[props.selectedMovement.toId]?.[props.selectedMovement.fromId];
  return Boolean(rev && rev.some((v) => v > 0));
});

const movementChartSeries = computed<ChartSeries[]>(() => [
  {
    label: t("sheet.passengers"),
    values: movementPassengers.value,
    color: isDark.value ? "#B39DDB" : "#673AB7",
    type: "line",
  },
  {
    label: t("sheet.medianTime"),
    values: movementMedians.value,
    color: isDark.value ? "#F48FB1" : "#D81B60",
    type: "line",
  },
]);

const hourLabel = computed(() =>
  formatClockTime(props.hour, props.minute, settings.use24HourTime)
);
</script>

<template>
  <Transition name="sheet-slide">
    <aside
      v-if="isOpen"
      class="m3e-sheet"
      :class="{ expanded: isExpanded }"
      aria-live="polite"
      :style="sheetDynamicStyle"
      v-on="sheetTouchListeners"
    >
      <div class="sheet-handle-row" @click="isExpanded = !isExpanded">
        <span class="sheet-handle" />
      </div>

      <!-- AREA DETAIL VIEW -->
      <template v-if="selectedArea">
        <div class="sheet-header">
          <div class="sheet-title-wrap">
            <h2 class="sheet-title">{{ selectedArea.zone_name }}</h2>
          </div>
          <div class="header-actions">
            <button
              class="share-btn"
              :title="t('share.detailsTooltip')"
              :aria-label="t('share.detailsTooltip')"
              @click="emit('share')"
            >
              <svg width="16" height="16" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                <path
                  d="M720-80q-50 0-85-35t-35-85q0-7 1-14.5t3-13.5L322-392q-17 15-38 23.5t-44 8.5q-50 0-85-35t-35-85q0-50 35-85t85-35q23 0 44 8.5t38 23.5l282-164q-2-6-3-13.5t-1-14.5q0-50 35-85t85-35q50 0 85 35t35 85q0 50-35 85t-85 35q-23 0-44-8.5T638-672L356-508q2 6 3 13.5t1 14.5q0 7-1 14.5t-3 13.5l282 164q17-15 38-23.5t44-8.5q50 0 85 35t35 85q0 50-35 85t-85 35Zm0-640q17 0 28.5-11.5T760-760q0-17-11.5-28.5T720-800q-17 0-28.5 11.5T680-760q0 17 11.5 28.5T720-720ZM240-440q17 0 28.5-11.5T280-480q0-17-11.5-28.5T240-520q-17 0-28.5 11.5T200-480q0 17 11.5 28.5T240-440Zm480 280q17 0 28.5-11.5T760-200q0-17-11.5-28.5T720-240q-17 0-28.5 11.5T680-200q0 17 11.5 28.5T720-160Z"
                />
              </svg>
            </button>
            <button class="sheet-close" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>
        </div>

        <div class="sheet-meta-row">
          <span class="sheet-subtitle">{{ formattedDate }} · {{ hourLabel }}</span>
          <WeatherBadge
            v-if="activeWeather"
            :weather="activeWeather"
            compact
            @open="emit('open-weather')"
          />
        </div>

        <!-- Quick mode switcher: alternate between Crowding/Attendance and Passengers/Medians -->
        <div class="sheet-mode-bar" role="tablist">
          <button
            v-for="btn in modeButtons"
            :key="btn.id"
            role="tab"
            :aria-selected="view === btn.id"
            class="mode-pill"
            :class="[btn.cls, { active: view === btn.id }]"
            @click="handleModeSelect(btn.id)"
          >
            {{ btn.label }}
          </button>
        </div>

        <div class="sheet-body">
          <!-- Presence metrics (Crowding / Attendance / Areas) -->
          <template v-if="!isPassengerFlowView && !isTravelTimeView">
            <div class="stat-grid">
              <div class="stat-card crowding" :class="{ focused: view === View.Crowding }">
                <span class="stat-label">{{ t("sheet.crowding") }}</span>
                <span class="stat-value">{{ currentAreaCrowding }}</span>
                <span class="stat-meta">
                  {{ t("sheet.peak") }} {{ crowdingStats.peak }} · {{ t("sheet.average") }}
                  {{ crowdingStats.avg }}
                </span>
              </div>

              <div class="stat-card attendance" :class="{ focused: view === View.Attendance }">
                <span class="stat-label">{{ t("sheet.attendance") }}</span>
                <span class="stat-value">{{ currentAreaAttendance }}</span>
                <span class="stat-meta">
                  {{ t("sheet.peak") }} {{ attendanceStats.peak }} · {{ t("sheet.average") }}
                  {{ attendanceStats.avg }}
                </span>
              </div>
            </div>

            <!-- Always shown (even when empty) to keep sheet layout rock-solid -->
            <div class="flow-strip">
              <span class="flow-title">{{ t("sheet.netFlow") }}</span>
              <span class="flow-pills">
                <span class="flow-detail">{{ t("sheet.inflow") }} {{ areaFlow.inflow }}</span>
                <span class="flow-detail">{{ t("sheet.outflow") }} {{ areaFlow.outflow }}</span>
                <span
                  class="flow-badge"
                  :class="{
                    filling: areaFlow.hasFlow && areaFlow.net > 0,
                    emptying: areaFlow.hasFlow && areaFlow.net < 0,
                  }"
                >
                  <template v-if="areaFlow.hasFlow">
                    {{ areaFlow.net > 0 ? `+${areaFlow.net}` : areaFlow.net }} ·
                    {{
                      areaFlow.net > 0
                        ? t("sheet.filling")
                        : areaFlow.net < 0
                          ? t("sheet.emptying")
                          : t("sheet.balanced")
                    }}
                  </template>
                  <template v-else>
                    0 · {{ t("sheet.noData") }}
                  </template>
                </span>
              </span>
            </div>

            <div class="chart-card">
              <div class="chart-header">
                <div class="chart-heading-col">
                  <span class="section-label">
                    {{
                      chartScope === "year"
                        ? `${t("sheet.yearlyProfile")} · ${activeYear}`
                        : t("sheet.hourlyProfile")
                    }}
                  </span>
                  <span class="section-hint">
                    {{ chartScope === "year" ? t("sheet.tapDateHint") : t("sheet.tapHourHint") }}
                  </span>
                </div>
                <div v-if="hasYearlyData || loadingYearly" class="scope-toggle" role="tablist">
                  <button
                    role="tab"
                    :aria-selected="chartScope === 'day'"
                    class="scope-btn"
                    :class="{ active: chartScope === 'day' }"
                    @click="chartScope = 'day'"
                  >
                    {{ t("sheet.chartDay") }}
                  </button>
                  <button
                    role="tab"
                    :aria-selected="chartScope === 'year'"
                    class="scope-btn"
                    :class="{ active: chartScope === 'year' }"
                    @click="chartScope = 'year'"
                  >
                    {{ t("sheet.chartYear") }}
                  </button>
                </div>
              </div>
              <div v-if="chartScope === 'year' && hasYearlyData" class="slot-filter-row">
                <div class="slot-toggle" role="radiogroup">
                  <button
                    role="radio"
                    :aria-checked="yearlySlotMode === 'max'"
                    class="slot-btn"
                    :class="{ active: yearlySlotMode === 'max' }"
                    @click="emit('update:yearly-slot-mode', 'max')"
                  >
                    {{ t("sheet.yearlyMax") }}
                  </button>
                  <button
                    role="radio"
                    :aria-checked="yearlySlotMode === 'hour'"
                    class="slot-btn"
                    :class="{ active: yearlySlotMode === 'hour' }"
                    :title="yearlySlotMode === 'hour' ? t('timeMachine.selectHour') : undefined"
                    @click="handleYearlyHourClick"
                  >
                    {{ discreteHourLabel }}
                  </button>
                </div>
              </div>
              <div
                v-if="chartScope === 'year' && loadingYearly && !yearlyStats"
                class="chart-skeleton"
                role="status"
                aria-live="polite"
              >
                <span>{{ t("loading.chartLoading") }}</span>
              </div>
              <YearlyChart
                v-else-if="chartScope === 'year' && hasYearlyData && yearlyStats"
                :year="yearlyStats.year"
                :dates="yearlyStats.dates"
                :series="areaYearlyPresenceSeries"
                :daily-precip-mm="yearlyDailyPrecip"
                :selected-date="date"
                @update:date="emit('update:date', $event)"
              />
              <MetricChart
                v-else
                :series="areaChartSeries"
                :baseline="areaPresenceBaseline"
                :selected-hour="hour"
                :selected-minute="minute"
                @update:time="emit('update:time', $event)"
              />
            </div>

            <div v-if="areaConnections.length > 0" class="connections-card">
              <span class="section-label">
                {{ t("sheet.topConnections") }} {{ hourLabel }}
              </span>
              <div class="connection-list">
                <button
                  v-for="conn in areaConnections"
                  :key="conn.toId"
                  class="connection-row"
                  @click="
                    emit('select-movement', {
                      fromId: selectedArea.zone_id,
                      toId: conn.toId,
                    })
                  "
                >
                  <span class="conn-name">→ {{ conn.toName }}</span>
                  <span class="conn-metrics">
                    <span class="pill passengers">{{ conn.passengers }}</span>
                    <span v-if="conn.medianSec > 0" class="pill median">
                      {{ formatDurationSeconds(conn.medianSec) }}
                    </span>
                  </span>
                </button>
              </div>
            </div>
          </template>

          <!-- Zone passenger flow metrics (Passengers mode on an area) -->
          <template v-else-if="isPassengerFlowView">
            <div class="stat-grid">
              <div class="stat-card movements focused">
                <span class="stat-label">{{ t("sheet.inflow") }}</span>
                <span class="stat-value">{{ areaFlow.inflow }}</span>
                <span class="stat-meta">
                  {{ t("sheet.dailyTotal") }} {{ inflowStats.total.toLocaleString() }} ·
                  {{ t("sheet.peak") }} {{ inflowStats.peak }}
                </span>
              </div>

              <div class="stat-card outflow">
                <span class="stat-label">{{ t("sheet.outflow") }}</span>
                <span class="stat-value">{{ areaFlow.outflow }}</span>
                <span class="stat-meta">
                  {{ t("sheet.dailyTotal") }} {{ outflowStats.total.toLocaleString() }} ·
                  {{ t("sheet.peak") }} {{ outflowStats.peak }}
                </span>
              </div>
            </div>

            <div class="flow-strip">
              <span class="flow-title">{{ t("sheet.netFlow") }}</span>
              <span class="flow-pills">
                <span class="flow-detail">{{ t("sheet.inflow") }} {{ areaFlow.inflow }}</span>
                <span class="flow-detail">{{ t("sheet.outflow") }} {{ areaFlow.outflow }}</span>
                <span
                  class="flow-badge"
                  :class="{
                    filling: areaFlow.hasFlow && areaFlow.net > 0,
                    emptying: areaFlow.hasFlow && areaFlow.net < 0,
                  }"
                >
                  <template v-if="areaFlow.hasFlow">
                    {{ areaFlow.net > 0 ? `+${areaFlow.net}` : areaFlow.net }} ·
                    {{
                      areaFlow.net > 0
                        ? t("sheet.filling")
                        : areaFlow.net < 0
                          ? t("sheet.emptying")
                          : t("sheet.balanced")
                    }}
                  </template>
                  <template v-else>
                    0 · {{ t("sheet.noData") }}
                  </template>
                </span>
              </span>
            </div>

            <div class="chart-card">
              <div class="chart-header">
                <div class="chart-heading-col">
                  <span class="section-label">
                    {{
                      chartScope === "year"
                        ? `${t("sheet.yearlyFlow")} · ${activeYear}`
                        : t("sheet.hourlyFlow")
                    }}
                  </span>
                  <span class="section-hint">
                    {{ chartScope === "year" ? t("sheet.tapDateHint") : t("sheet.tapHourHint") }}
                  </span>
                </div>
                <div v-if="hasYearlyData || loadingYearly" class="scope-toggle" role="tablist">
                  <button
                    role="tab"
                    :aria-selected="chartScope === 'day'"
                    class="scope-btn"
                    :class="{ active: chartScope === 'day' }"
                    @click="chartScope = 'day'"
                  >
                    {{ t("sheet.chartDay") }}
                  </button>
                  <button
                    role="tab"
                    :aria-selected="chartScope === 'year'"
                    class="scope-btn"
                    :class="{ active: chartScope === 'year' }"
                    @click="chartScope = 'year'"
                  >
                    {{ t("sheet.chartYear") }}
                  </button>
                </div>
              </div>
              <div v-if="chartScope === 'year' && hasYearlyData" class="slot-filter-row">
                <div class="slot-toggle" role="radiogroup">
                  <button
                    role="radio"
                    :aria-checked="yearlySlotMode === 'max'"
                    class="slot-btn"
                    :class="{ active: yearlySlotMode === 'max' }"
                    @click="emit('update:yearly-slot-mode', 'max')"
                  >
                    {{ t("sheet.yearlyMax") }}
                  </button>
                  <button
                    role="radio"
                    :aria-checked="yearlySlotMode === 'hour'"
                    class="slot-btn"
                    :class="{ active: yearlySlotMode === 'hour' }"
                    :title="yearlySlotMode === 'hour' ? t('timeMachine.selectHour') : undefined"
                    @click="handleYearlyHourClick"
                  >
                    {{ discreteHourLabel }}
                  </button>
                </div>
              </div>
              <div
                v-if="chartScope === 'year' && loadingYearly && !yearlyStats"
                class="chart-skeleton"
                role="status"
                aria-live="polite"
              >
                <span>{{ t("loading.chartLoading") }}</span>
              </div>
              <YearlyChart
                v-else-if="chartScope === 'year' && hasYearlyData && yearlyStats"
                :year="yearlyStats.year"
                :dates="yearlyStats.dates"
                :series="areaYearlyFlowSeries"
                :daily-precip-mm="yearlyDailyPrecip"
                :selected-date="date"
                @update:date="emit('update:date', $event)"
              />
              <MetricChart
                v-else
                :series="areaFlowChartSeries"
                :baseline="areaFlowBaseline"
                :selected-hour="hour"
                :selected-minute="minute"
                @update:time="emit('update:time', $event)"
              />
            </div>

            <div class="connections-card">
              <span class="section-label">
                {{ t("sheet.topConnections") }} {{ hourLabel }}
              </span>
              <div v-if="areaConnections.length > 0" class="connection-list">
                <button
                  v-for="conn in areaConnections"
                  :key="conn.toId"
                  class="connection-row"
                  @click="
                    emit('select-movement', {
                      fromId: selectedArea.zone_id,
                      toId: conn.toId,
                    })
                  "
                >
                  <span class="conn-name">→ {{ conn.toName }}</span>
                  <span class="conn-metrics">
                    <span class="pill passengers">{{ conn.passengers }}</span>
                    <span v-if="conn.medianSec > 0" class="pill median">
                      {{ formatDurationSeconds(conn.medianSec) }}
                    </span>
                  </span>
                </button>
              </div>
              <p v-else class="empty-connections">{{ t("sheet.noConnections") }}</p>
            </div>
          </template>

          <!-- Zone travel time metrics (Travel time / Medians mode on an area) -->
          <template v-else>
            <div class="stat-grid">
              <div class="stat-card medians focused">
                <span class="stat-label">{{ t("sheet.incomingTime") }}</span>
                <span class="stat-value">
                  {{
                    areaTravelTimeNow.avgIncomingSec > 0
                      ? formatDurationSeconds(Math.round(areaTravelTimeNow.avgIncomingSec))
                      : t("sheet.noData")
                  }}
                </span>
                <span class="stat-meta">
                  {{ t("sheet.average") }}
                  {{
                    incomingTimeStats.avg > 0
                      ? formatDurationSeconds(incomingTimeStats.avg)
                      : t("sheet.noData")
                  }}
                  · {{ t("sheet.peak") }}
                  {{
                    incomingTimeStats.peak > 0
                      ? formatDurationSeconds(incomingTimeStats.peak)
                      : t("sheet.noData")
                  }}
                </span>
              </div>

              <div class="stat-card outgoing-time">
                <span class="stat-label">{{ t("sheet.outgoingTime") }}</span>
                <span class="stat-value">
                  {{
                    areaTravelTimeNow.avgOutgoingSec > 0
                      ? formatDurationSeconds(Math.round(areaTravelTimeNow.avgOutgoingSec))
                      : t("sheet.noData")
                  }}
                </span>
                <span class="stat-meta">
                  {{ t("sheet.average") }}
                  {{
                    outgoingTimeStats.avg > 0
                      ? formatDurationSeconds(outgoingTimeStats.avg)
                      : t("sheet.noData")
                  }}
                  · {{ t("sheet.peak") }}
                  {{
                    outgoingTimeStats.peak > 0
                      ? formatDurationSeconds(outgoingTimeStats.peak)
                      : t("sheet.noData")
                  }}
                </span>
              </div>
            </div>

            <div class="flow-strip">
              <span class="flow-title">
                {{ t("sheet.avgTrip") }}:
                <strong>
                  {{
                    areaTravelTimeNow.avgOverallSec > 0
                      ? formatDurationSeconds(Math.round(areaTravelTimeNow.avgOverallSec))
                      : t("sheet.noData")
                  }}
                </strong>
              </span>
              <span class="flow-pills">
                <span class="flow-detail">{{ t("sheet.avgSpeed") }}</span>
                <span class="flow-badge travel-speed">{{ areaTravelTimeSpeedLabel }}</span>
              </span>
            </div>

            <div class="chart-card">
              <div class="chart-header">
                <div class="chart-heading-col">
                  <span class="section-label">
                    {{
                      chartScope === "year"
                        ? `${t("sheet.yearlyTravelTime")} · ${activeYear}`
                        : t("sheet.hourlyTravelTime")
                    }}
                  </span>
                  <span class="section-hint">
                    {{ chartScope === "year" ? t("sheet.tapDateHint") : t("sheet.tapHourHint") }}
                  </span>
                </div>
                <div v-if="hasYearlyData || loadingYearly" class="scope-toggle" role="tablist">
                  <button
                    role="tab"
                    :aria-selected="chartScope === 'day'"
                    class="scope-btn"
                    :class="{ active: chartScope === 'day' }"
                    @click="chartScope = 'day'"
                  >
                    {{ t("sheet.chartDay") }}
                  </button>
                  <button
                    role="tab"
                    :aria-selected="chartScope === 'year'"
                    class="scope-btn"
                    :class="{ active: chartScope === 'year' }"
                    @click="chartScope = 'year'"
                  >
                    {{ t("sheet.chartYear") }}
                  </button>
                </div>
              </div>
              <div v-if="chartScope === 'year' && hasYearlyData" class="slot-filter-row">
                <div class="slot-toggle" role="radiogroup">
                  <button
                    role="radio"
                    :aria-checked="yearlySlotMode === 'max'"
                    class="slot-btn"
                    :class="{ active: yearlySlotMode === 'max' }"
                    @click="emit('update:yearly-slot-mode', 'max')"
                  >
                    {{ t("sheet.yearlyMax") }}
                  </button>
                  <button
                    role="radio"
                    :aria-checked="yearlySlotMode === 'hour'"
                    class="slot-btn"
                    :class="{ active: yearlySlotMode === 'hour' }"
                    :title="yearlySlotMode === 'hour' ? t('timeMachine.selectHour') : undefined"
                    @click="handleYearlyHourClick"
                  >
                    {{ discreteHourLabel }}
                  </button>
                </div>
              </div>
              <div
                v-if="chartScope === 'year' && loadingYearly && !yearlyStats"
                class="chart-skeleton"
                role="status"
                aria-live="polite"
              >
                <span>{{ t("loading.chartLoading") }}</span>
              </div>
              <YearlyChart
                v-else-if="chartScope === 'year' && hasYearlyData && yearlyStats"
                :year="yearlyStats.year"
                :dates="yearlyStats.dates"
                :series="areaYearlyTravelTimeSeries"
                :daily-precip-mm="yearlyDailyPrecip"
                :selected-date="date"
                @update:date="emit('update:date', $event)"
              />
              <MetricChart
                v-else
                :series="areaTravelTimeChartSeries"
                :selected-hour="hour"
                :selected-minute="minute"
                :primary-format-as-duration="true"
                @update:time="emit('update:time', $event)"
              />
            </div>

            <div class="connections-card">
              <span class="section-label">
                {{ t("sheet.topConnections") }} {{ hourLabel }}
              </span>
              <div v-if="areaConnections.length > 0" class="connection-list">
                <button
                  v-for="conn in areaConnections"
                  :key="conn.toId"
                  class="connection-row"
                  @click="
                    emit('select-movement', {
                      fromId: selectedArea.zone_id,
                      toId: conn.toId,
                    })
                  "
                >
                  <span class="conn-name">→ {{ conn.toName }}</span>
                  <span class="conn-metrics">
                    <span v-if="conn.medianSec > 0" class="pill median">
                      {{ formatDurationSeconds(conn.medianSec) }}
                    </span>
                    <span v-if="conn.passengers > 0" class="pill passengers">{{ conn.passengers }}</span>
                  </span>
                </button>
              </div>
              <p v-else class="empty-connections">{{ t("sheet.noConnections") }}</p>
            </div>
          </template>
        </div>
      </template>

      <!-- MOVEMENT DETAIL VIEW -->
      <template v-else-if="selectedMovement">
        <div class="sheet-header">
          <div class="sheet-title-wrap">
            <h2 class="sheet-title movement-title">
              <span class="route-endpoint">
                <span class="endpoint-chip from">{{ t("sheet.fromBadge") }}</span>
                <span class="endpoint-text">{{ fromArea?.zone_name ?? selectedMovement.fromId }}</span>
              </span>
              <span class="route-arrow-row" aria-hidden="true">
                <svg width="13" height="13" viewBox="0 -960 960 960" fill="currentColor">
                  <path d="M440-800v487L216-537l-56 57 320 320 320-320-56-57-224 224v-487h-80Z" />
                </svg>
              </span>
              <span class="route-endpoint">
                <span class="endpoint-chip to">{{ t("sheet.toBadge") }}</span>
                <span class="endpoint-text">{{ toArea?.zone_name ?? selectedMovement.toId }}</span>
              </span>
            </h2>
          </div>
          <div class="header-actions">
            <button
              v-if="hasReverseMovement"
              class="swap-btn"
              :title="t('sheet.swapDirection')"
              @click="
                emit('select-movement', {
                  fromId: selectedMovement.toId,
                  toId: selectedMovement.fromId,
                })
              "
            >
              ⇄
            </button>
            <button
              class="share-btn"
              :title="t('share.detailsTooltip')"
              :aria-label="t('share.detailsTooltip')"
              @click="emit('share')"
            >
              <svg width="16" height="16" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                <path
                  d="M720-80q-50 0-85-35t-35-85q0-7 1-14.5t3-13.5L322-392q-17 15-38 23.5t-44 8.5q-50 0-85-35t-35-85q0-50 35-85t85-35q23 0 44 8.5t38 23.5l282-164q-2-6-3-13.5t-1-14.5q0-50 35-85t85-35q50 0 85 35t35 85q0 50-35 85t-85 35q-23 0-44-8.5T638-672L356-508q2 6 3 13.5t1 14.5q0 7-1 14.5t-3 13.5l282 164q17-15 38-23.5t44-8.5q50 0 85 35t35 85q0 50-35 85t-85 35Zm0-640q17 0 28.5-11.5T760-760q0-17-11.5-28.5T720-800q-17 0-28.5 11.5T680-760q0 17 11.5 28.5T720-720ZM240-440q17 0 28.5-11.5T280-480q0-17-11.5-28.5T240-520q-17 0-28.5 11.5T200-480q0 17 11.5 28.5T240-440Zm480 280q17 0 28.5-11.5T760-200q0-17-11.5-28.5T720-240q-17 0-28.5 11.5T680-200q0 17 11.5 28.5T720-160Z"
                />
              </svg>
            </button>
            <button class="sheet-close" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>
        </div>

        <div class="sheet-meta-row">
          <span class="sheet-subtitle">{{ formattedDate }} · {{ hourLabel }}</span>
          <WeatherBadge
            v-if="activeWeather"
            :weather="activeWeather"
            compact
            @open="emit('open-weather')"
          />
        </div>

        <div class="sheet-mode-bar" role="tablist">
          <button
            v-for="btn in modeButtons"
            :key="btn.id"
            role="tab"
            :aria-selected="view === btn.id"
            :disabled="btn.id === View.Crowding || btn.id === View.Attendance"
            :aria-disabled="btn.id === View.Crowding || btn.id === View.Attendance"
            class="mode-pill"
            :class="[btn.cls, { active: view === btn.id }]"
            @click="handleModeSelect(btn.id)"
          >
            {{ btn.label }}
          </button>
        </div>

        <div class="sheet-body">
          <div class="stat-grid">
            <div class="stat-card movements" :class="{ focused: view === View.Movements }">
              <span class="stat-label">{{ t("sheet.passengers") }}</span>
              <span class="stat-value">{{ currentMovementPassengers }}</span>
              <span class="stat-meta">
                {{ t("sheet.dailyTotal") }} {{ passengersStats.total.toLocaleString() }} ·
                {{ t("sheet.peak") }} {{ passengersStats.peak }}
              </span>
            </div>

            <div class="stat-card medians" :class="{ focused: view === View.Medians }">
              <span class="stat-label">{{ t("sheet.medianTime") }}</span>
              <span class="stat-value">
                {{
                  currentMovementMedian > 0
                    ? formatDurationSeconds(currentMovementMedian)
                    : t("sheet.noData")
                }}
              </span>
              <span class="stat-meta">
                {{ t("sheet.average") }} {{ formatDurationSeconds(mediansStats.avg) }} ·
                {{ t("sheet.peak") }} {{ formatDurationSeconds(mediansStats.peak) }}
              </span>
            </div>
          </div>

          <div v-if="movementDistanceMeters > 0" class="flow-strip">
            <span class="flow-title">
              {{
                movementDistanceInfo.isStreet
                  ? t("sheet.streetDistance")
                  : t("sheet.directDistance")
              }}:
              <strong>{{ formatDistanceMeters(movementDistanceMeters) }}</strong>
            </span>
            <span class="flow-pills">
              <span class="flow-detail">{{ t("sheet.avgSpeed") }}</span>
              <span class="flow-badge filling">{{ movementSpeedLabel }}</span>
            </span>
          </div>

          <div class="chart-card">
            <div class="chart-header">
              <div class="chart-heading-col">
                <span class="section-label">
                  {{
                    chartScope === "year"
                      ? `${t("sheet.yearlyFlow")} · ${activeYear}`
                      : t("sheet.hourlyProfile")
                  }}
                </span>
                <span class="section-hint">
                  {{ chartScope === "year" ? t("sheet.tapDateHint") : t("sheet.tapHourHint") }}
                </span>
              </div>
              <div v-if="hasMovementYearlyData || loadingYearly" class="scope-toggle" role="tablist">
                <button
                  role="tab"
                  :aria-selected="chartScope === 'day'"
                  class="scope-btn"
                  :class="{ active: chartScope === 'day' }"
                  @click="chartScope = 'day'"
                >
                  {{ t("sheet.chartDay") }}
                </button>
                <button
                  role="tab"
                  :aria-selected="chartScope === 'year'"
                  class="scope-btn"
                  :class="{ active: chartScope === 'year' }"
                  @click="chartScope = 'year'"
                >
                  {{ t("sheet.chartYear") }}
                </button>
              </div>
            </div>
            <div v-if="chartScope === 'year' && hasMovementYearlyData" class="slot-filter-row">
              <div class="slot-toggle" role="radiogroup">
                <button
                  role="radio"
                  :aria-checked="yearlySlotMode === 'max'"
                  class="slot-btn"
                  :class="{ active: yearlySlotMode === 'max' }"
                  @click="emit('update:yearly-slot-mode', 'max')"
                >
                  {{ t("sheet.yearlyMax") }}
                </button>
                <button
                  role="radio"
                  :aria-checked="yearlySlotMode === 'hour'"
                  class="slot-btn"
                  :class="{ active: yearlySlotMode === 'hour' }"
                  :title="yearlySlotMode === 'hour' ? t('timeMachine.selectHour') : undefined"
                  @click="handleYearlyHourClick"
                >
                  {{ discreteHourLabel }}
                </button>
              </div>
            </div>
            <div
              v-if="chartScope === 'year' && loadingYearly && !yearlyStats"
              class="chart-skeleton"
              role="status"
              aria-live="polite"
            >
              <span>{{ t("loading.chartLoading") }}</span>
            </div>
            <YearlyChart
              v-else-if="chartScope === 'year' && hasMovementYearlyData && yearlyStats"
              :year="yearlyStats.year"
              :dates="yearlyStats.dates"
              :series="movementYearlySeries"
              :daily-precip-mm="yearlyDailyPrecip"
              :selected-date="date"
              :independent-scales="true"
              @update:date="emit('update:date', $event)"
            />
            <MetricChart
              v-else
              :series="movementChartSeries"
              :baseline="movementBaseline"
              :selected-hour="hour"
              :selected-minute="minute"
              :independent-scales="true"
              :secondary-format-as-duration="true"
              @update:time="emit('update:time', $event)"
            />
          </div>
        </div>
      </template>
    </aside>
  </Transition>
</template>

<style lang="scss" scoped>
.m3e-sheet {
  position: fixed;
  z-index: 40; // Mobile: above BottomDock (20) and floating map buttons (15), below modals (60)
  left: 0;
  right: 0;
  bottom: 0;
  height: min(62dvh, 520px);
  max-height: min(62dvh, 520px);
  display: flex;
  flex-direction: column;
  border-radius: 28px 28px 0 0;
  background: var(--md-surface-container-low);
  backdrop-filter: blur(22px) saturate(1.45);
  -webkit-backdrop-filter: blur(22px) saturate(1.45);
  border: none;
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  overflow: hidden;
  padding-bottom: env(safe-area-inset-bottom);
  transition: height 280ms var(--md-spring), max-height 280ms var(--md-spring), transform 240ms var(--md-spring);

  &.expanded {
    height: calc(100dvh - max(14px, env(safe-area-inset-top)));
    max-height: calc(100dvh - max(14px, env(safe-area-inset-top)));
  }

  // Desktop: sleek floating side panel anchored to the top at the same level as the right-side controls
  @media (min-width: 960px) {
    z-index: 25;
    left: 16px;
    right: auto;
    top: calc(var(--topbar-height) + env(safe-area-inset-top) + 18px);
    bottom: auto;
    transform: none;
    width: 392px;
    height: auto;
    max-height: calc(100dvh - var(--topbar-height) - env(safe-area-inset-top) - 196px);
    border-radius: var(--md-shape-sheet);
    border: 1px solid var(--md-outline-variant);
    padding-bottom: 0;
    transition: none;

    &.expanded {
      height: auto;
      max-height: calc(100dvh - var(--topbar-height) - env(safe-area-inset-top) - 196px);
    }
  }

  // Wide desktop: left panel (16..408px) is completely clear of the centered 620px BottomDock
  @media (min-width: 1480px) {
    max-height: calc(100dvh - var(--topbar-height) - env(safe-area-inset-top) - 40px);

    &.expanded {
      max-height: calc(100dvh - var(--topbar-height) - env(safe-area-inset-top) - 40px);
    }
  }
}

.sheet-handle-row {
  display: flex;
  justify-content: center;
  padding: 8px 0 2px;
  flex-shrink: 0;

  @media (min-width: 960px) {
    display: none;
  }

  .sheet-handle {
    width: 36px;
    height: 4px;
    border-radius: var(--md-shape-pill);
    background: var(--md-outline-variant);
  }
}

.sheet-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 16px 8px;
  flex-shrink: 0;

  @media (min-width: 960px) {
    padding-top: 16px;
  }
}

.sheet-mode-bar {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 4px;
  margin: 0 14px 10px;
  padding: 4px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  flex-shrink: 0;

  .mode-pill {
    height: 30px;
    padding: 0 6px;
    border: none;
    border-radius: var(--md-shape-pill);
    background: transparent;
    color: var(--md-on-surface-variant);
    font-size: 11.5px;
    font-weight: 700;
    cursor: pointer;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    transition: background-color 150ms var(--md-emphasized),
      color 150ms var(--md-emphasized),
      transform 140ms var(--md-spring);

    &:hover:not(.active):not(:disabled) {
      background: var(--md-surface-container-high);
      color: var(--md-on-surface);
    }

    &:active:not(:disabled) {
      transform: scale(0.95);
    }

    &:disabled {
      opacity: 0.36;
      cursor: not-allowed;
      pointer-events: none;
    }

    &.active {
      &.crowding {
        background: var(--view-crowding-container);
        color: var(--view-crowding-on-container);
      }

      &.attendance {
        background: var(--view-attendance-container);
        color: var(--view-attendance-on-container);
      }

      &.movements {
        background: var(--view-movements-container);
        color: var(--view-movements-on-container);
      }

      &.medians {
        background: var(--view-medians-container);
        color: var(--view-medians-on-container);
      }
    }
  }
}

.sheet-title-wrap {
  min-width: 0;
}

.sheet-title {
  margin: 0;
  font-family: var(--font-display);
  font-size: 16.5px;
  font-weight: 700;
  line-height: 1.25;
  color: var(--md-on-surface);

  &.movement-title {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 2px;
    font-size: 14.5px;

    .route-endpoint {
      display: flex;
      align-items: center;
      gap: 7px;
      min-width: 0;
      width: 100%;
    }

    .endpoint-text {
      min-width: 0;
      line-height: 1.25;
      color: var(--md-on-surface);
    }

    .route-arrow-row {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      width: 44px;
      height: 14px;
      color: var(--view-movements);
    }

    .endpoint-chip {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      box-sizing: border-box;
      width: 44px;
      height: 21px;
      padding: 0 5px;
      border-radius: var(--md-shape-pill);
      font-size: 9.5px;
      font-weight: 800;
      line-height: 1;
      letter-spacing: 0.04em;
      color: #ffffff;
      flex-shrink: 0;

      &.from {
        background: #16a34a;
      }

      &.to {
        background: #e11d48;
      }
    }
  }
}

.sheet-meta-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 0 18px 8px;
}

.sheet-subtitle {
  display: block;
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--md-on-surface-variant);
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.swap-btn,
.share-btn,
.sheet-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 50%;
  border: none;
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
  font-size: 15px;
  cursor: pointer;
  flex-shrink: 0;
  transition: background-color 150ms ease, transform 160ms var(--md-spring);

  &:hover {
    background: var(--md-surface-container-highest);
  }

  &:active {
    transform: scale(0.92);
  }
}

.sheet-body {
  padding: 0 14px 14px;
  overflow-y: auto;
  min-height: 0;
  flex: 1 1 auto;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
}

.stat-card {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  border-radius: 18px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  transition: border-color 160ms ease, box-shadow 160ms ease;

  .stat-label {
    font-size: 11.5px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.03em;
  }

  .stat-value {
    font-family: var(--font-display);
    font-size: 22px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    line-height: 1.15;
    color: var(--md-on-surface);
  }

  .stat-meta {
    font-size: 11px;
    color: var(--md-on-surface-variant);
    font-variant-numeric: tabular-nums;
  }

  &.crowding {
    .stat-label {
      color: var(--view-crowding);
    }
    &.focused {
      border-color: color-mix(in srgb, var(--view-crowding) 55%, transparent);
    }
  }

  &.attendance {
    .stat-label {
      color: var(--view-attendance);
    }
    &.focused {
      border-color: color-mix(in srgb, var(--view-attendance) 55%, transparent);
    }
  }

  &.movements {
    .stat-label {
      color: var(--view-movements);
    }
    &.focused {
      border-color: color-mix(in srgb, var(--view-movements) 55%, transparent);
    }
  }

  &.outflow {
    .stat-label {
      color: #3f51b5;
    }
    :root[data-theme="dark"] & .stat-label {
      color: #9fa8da;
    }
  }

  &.medians {
    .stat-label {
      color: var(--view-medians);
    }
    &.focused {
      border-color: color-mix(in srgb, var(--view-medians) 55%, transparent);
    }
  }

  &.outgoing-time {
    .stat-label {
      color: #9c27b0;
    }
    :root[data-theme="dark"] & .stat-label {
      color: #ce93d8;
    }
  }
}

.chart-card,
.connections-card {
  padding: 10px 12px;
  border-radius: 18px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
}

.empty-connections {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--md-on-surface-variant);
}

.flow-strip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 12px;
  border-radius: 16px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  font-size: 12px;

  .flow-title {
    font-weight: 700;
    color: var(--md-on-surface);
    white-space: nowrap;
  }

  .flow-pills {
    display: inline-flex;
    align-items: center;
    gap: 8px;
    font-variant-numeric: tabular-nums;
  }

  .flow-detail {
    color: var(--md-on-surface-variant);
    font-weight: 600;
  }

  .flow-badge {
    padding: 2px 8px;
    border-radius: var(--md-shape-pill);
    font-size: 11px;
    font-weight: 700;
    background: var(--md-surface-container-highest);
    color: var(--md-on-surface-variant);
    white-space: nowrap;

    &.filling {
      background: var(--view-movements-container);
      color: var(--view-movements-on-container);
    }

    &.travel-speed {
      background: var(--view-medians-container);
      color: var(--view-medians-on-container);
    }

    &.emptying {
      background: var(--md-surface-container-high);
      color: var(--md-on-surface);
    }
  }
}

.chart-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
}

.chart-heading-col {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}

.scope-toggle {
  display: inline-flex;
  gap: 2px;
  padding: 2px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container-high);
  border: 1px solid var(--md-outline-variant);
  flex-shrink: 0;

  .scope-btn {
    height: 24px;
    padding: 0 9px;
    border: none;
    border-radius: var(--md-shape-pill);
    background: transparent;
    color: var(--md-on-surface-variant);
    font-size: 11px;
    font-weight: 700;
    cursor: pointer;
    transition: background-color 140ms ease, color 140ms ease;

    &.active {
      background: var(--md-primary-container);
      color: var(--md-on-primary-container);
    }
  }
}

.slot-filter-row {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 6px;
}

.slot-toggle {
  display: inline-flex;
  gap: 2px;
  padding: 2px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container-high);
  border: 1px solid var(--md-outline-variant);

  .slot-btn {
    height: 22px;
    padding: 0 9px;
    border: none;
    border-radius: var(--md-shape-pill);
    background: transparent;
    color: var(--md-on-surface-variant);
    font-size: 10.5px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    cursor: pointer;
    transition: background-color 140ms ease, color 140ms ease;

    &.active {
      background: var(--md-secondary-container);
      color: var(--md-on-secondary-container);
    }
  }
}

.section-label {
  display: block;
  font-size: 12px;
  font-weight: 700;
  color: var(--md-on-surface);
}

.section-hint {
  font-size: 11px;
  color: var(--md-on-surface-variant);
}

.connection-list {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-top: 8px;
}

.connection-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  width: 100%;
  padding: 7px 10px;
  border-radius: 12px;
  border: none;
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  text-align: left;
  transition: background-color 140ms ease, transform 140ms var(--md-spring);

  &:hover {
    background: var(--md-surface-container-highest);
  }

  &:active {
    transform: scale(0.98);
  }

  .conn-name {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .conn-metrics {
    display: inline-flex;
    align-items: center;
    gap: 5px;
    flex-shrink: 0;
  }

  .pill {
    padding: 2px 7px;
    border-radius: var(--md-shape-pill);
    font-size: 11px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;

    &.passengers {
      background: var(--view-movements-container);
      color: var(--view-movements-on-container);
    }

    &.median {
      background: var(--view-medians-container);
      color: var(--view-medians-on-container);
    }
  }
}

.chart-skeleton {
  height: 136px;
  border-radius: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
  color: var(--md-on-surface-variant);
  background: linear-gradient(
    110deg,
    var(--md-surface-container-high) 25%,
    var(--md-surface-container-highest) 50%,
    var(--md-surface-container-high) 75%
  );
  background-size: 220% 100%;
  animation: chart-shimmer 1.35s ease-in-out infinite;
}

@keyframes chart-shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: -100% 0;
  }
}

.sheet-slide-enter-active,
.sheet-slide-leave-active {
  transition: opacity 200ms var(--md-emphasized), transform 280ms var(--md-spring);
}

.sheet-slide-enter-from,
.sheet-slide-leave-to {
  opacity: 0;
  transform: translateY(100%);

  @media (min-width: 960px) {
    transform: translateX(-18px) scale(0.98);
  }
}
</style>
