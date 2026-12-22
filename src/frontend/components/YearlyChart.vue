<script setup lang="ts">
import { computed, ref } from "vue";
import { intlLocale } from "@/i18n";

export interface YearlySeries {
  label: string;
  values: number[];
  color: string;
  formatValue?: (val: number) => string;
}

const props = withDefaults(
  defineProps<{
    year: number;
    dates: string[];
    series: YearlySeries[];
    selectedDate: string;
    independentScales?: boolean;
    dailyPrecipMm?: number[];
  }>(),
  { independentScales: false, dailyPrecipMm: () => [] }
);

const emit = defineEmits<{
  "update:date": [date: string];
}>();

const svgRef = ref<SVGSVGElement | null>(null);
let isScrubbing = false;

const VB_W = 340;
const VB_H = 128;
const PAD_L = 30;
const padR = computed(() => (props.independentScales && props.series.length > 1 ? 30 : 10));
const PAD_T = 12;
const PAD_B = 22;
const plotW = computed(() => VB_W - PAD_L - padR.value);
const PLOT_H = VB_H - PAD_T - PAD_B;

const yearStartMs = computed(() => Date.UTC(props.year, 0, 1));
const yearEndMs = computed(() => Date.UTC(props.year, 11, 31));
const yearSpanMs = computed(() => Math.max(1, yearEndMs.value - yearStartMs.value));

function xForDate(iso: string): number {
  const ms = Date.parse(`${iso}T00:00:00Z`);
  if (Number.isNaN(ms)) return PAD_L;
  const frac = Math.max(0, Math.min(1, (ms - yearStartMs.value) / yearSpanMs.value));
  return PAD_L + frac * plotW.value;
}

function formatYAxisTick(val: number, isDuration: boolean): string {
  if (!Number.isFinite(val) || val <= 0) return "";
  if (isDuration) {
    if (val < 60) return `${Math.round(val)}s`;
    const mins = Math.round(val / 60);
    if (mins < 60) return `${mins}m`;
    const hrs = Math.floor(mins / 60);
    const rem = mins % 60;
    return rem > 0 ? `${hrs}h${rem}m` : `${hrs}h`;
  }
  if (val < 1000) return `${Math.round(val)}`;
  const k = Math.round((val / 1000) * 10) / 10;
  return Number.isInteger(k) ? `${k}k` : `${k.toFixed(1)}k`;
}

const sharedMax = computed(() => {
  let max = 0;
  for (const s of props.series) {
    for (const v of s.values) {
      if (v > max) max = v;
    }
  }
  return max || 1;
});

const datePoints = computed(() =>
  props.dates.map((iso, idx) => ({
    iso,
    idx,
    x: xForDate(iso),
  }))
);

const rainTicks = computed(() => {
  const precip = props.dailyPrecipMm;
  if (!precip || precip.length === 0) return [];
  const pts = datePoints.value;
  const out: { x: number; h: number; opacity: number }[] = [];
  for (let i = 0; i < pts.length; i++) {
    const mm = precip[i] ?? 0;
    if (mm < 5) continue;
    const intensity = Math.min(1, (mm - 5) / 25);
    out.push({
      x: pts[i]!.x,
      h: 2.5 + intensity * 4.5,
      opacity: 0.45 + intensity * 0.4,
    });
  }
  return out;
});

function buildPolylinePath(values: number[], maxVal: number): { line: string; area: string } {
  const pts = datePoints.value;
  if (pts.length === 0) return { line: "", area: "" };

  const coords: { x: number; y: number }[] = [];
  for (let i = 0; i < pts.length; i++) {
    const p = pts[i]!;
    const v = values[p.idx] ?? 0;
    coords.push({
      x: p.x,
      y: PAD_T + PLOT_H - (Math.max(0, v) / maxVal) * PLOT_H,
    });
  }

  let line = `M ${coords[0]!.x.toFixed(1)} ${coords[0]!.y.toFixed(1)}`;
  for (let i = 1; i < coords.length; i++) {
    line += ` L ${coords[i]!.x.toFixed(1)} ${coords[i]!.y.toFixed(1)}`;
  }

  const baseY = (PAD_T + PLOT_H).toFixed(1);
  const firstX = coords[0]!.x.toFixed(1);
  const lastX = coords[coords.length - 1]!.x.toFixed(1);
  const area = `${line} L ${lastX} ${baseY} L ${firstX} ${baseY} Z`;
  return { line, area };
}

const activeIndex = computed(() => {
  const exact = props.dates.indexOf(props.selectedDate);
  if (exact >= 0) return exact;
  if (props.dates.length === 0) return -1;
  // Find nearest date in the active year
  const targetMs = Date.parse(`${props.selectedDate}T00:00:00Z`);
  let bestIdx = 0;
  let bestDiff = Infinity;
  for (let i = 0; i < props.dates.length; i++) {
    const diff = Math.abs(Date.parse(`${props.dates[i]}T00:00:00Z`) - targetMs);
    if (diff < bestDiff) {
      bestDiff = diff;
      bestIdx = i;
    }
  }
  return bestIdx;
});

const activeX = computed(() => {
  if (activeIndex.value < 0) return xForDate(props.selectedDate);
  return datePoints.value[activeIndex.value]?.x ?? xForDate(props.selectedDate);
});

const renderedSeries = computed(() => {
  const shared = sharedMax.value;
  return props.series.map((s, idx) => {
    let seriesMax = shared;
    if (props.independentScales) {
      let localMax = 0;
      for (const v of s.values) {
        if (v > localMax) localMax = v;
      }
      seriesMax = localMax || 1;
    }
    const paths = buildPolylinePath(s.values, seriesMax);
    const activeVal = activeIndex.value >= 0 ? (s.values[activeIndex.value] ?? 0) : 0;
    const activeY = PAD_T + PLOT_H - (Math.max(0, activeVal) / seriesMax) * PLOT_H;
    return {
      id: `yr-grad-${idx}-${s.label.replace(/\s+/g, "")}`,
      ...s,
      paths,
      activeVal,
      formattedVal: s.formatValue ? s.formatValue(activeVal) : activeVal.toLocaleString(),
      activeY,
    };
  });
});

const leftYTicks = computed(() => {
  const first = props.series[0];
  if (!first) return [];
  let top = sharedMax.value;
  if (props.independentScales) {
    let m = 0;
    for (const v of first.values) if (v > m) m = v;
    top = m;
  } else if (!props.series.some((s) => s.values.some((v) => v > 0))) {
    return [];
  }
  if (top <= 0) return [];
  const topLbl = formatYAxisTick(top, Boolean(first.formatValue));
  const midLbl = formatYAxisTick(top / 2, Boolean(first.formatValue));
  const ticks = [{ y: PAD_T, label: topLbl }];
  if (midLbl && midLbl !== topLbl) ticks.push({ y: PAD_T + PLOT_H * 0.5, label: midLbl });
  return ticks;
});

const rightYTicks = computed(() => {
  if (!props.independentScales || props.series.length < 2) return [];
  const sec = props.series[1]!;
  let top = 0;
  for (const v of sec.values) if (v > top) top = v;
  if (top <= 0) return [];
  const isDur = Boolean(sec.formatValue);
  const topLbl = formatYAxisTick(top, isDur);
  const midLbl = formatYAxisTick(top / 2, isDur);
  const ticks = [{ y: PAD_T, label: topLbl }];
  if (midLbl && midLbl !== topLbl) ticks.push({ y: PAD_T + PLOT_H * 0.5, label: midLbl });
  return ticks;
});

const monthTicks = computed(() => {
  const fmt = new Intl.DateTimeFormat(intlLocale.value, { month: "short", timeZone: "UTC" });
  return [0, 2, 4, 6, 8, 10].map((m) => {
    const ms = Date.UTC(props.year, m, 1);
    const frac = (ms - yearStartMs.value) / yearSpanMs.value;
    const label = fmt.format(new Date(ms)).replace(/\.$/, "");
    return {
      x: PAD_L + frac * plotW.value,
      label: label.charAt(0).toUpperCase() + label.slice(1),
    };
  });
});

function nearestDateFromPointer(e: PointerEvent): string | null {
  const svg = svgRef.value;
  const pts = datePoints.value;
  if (!svg || pts.length === 0) return null;
  const rect = svg.getBoundingClientRect();
  const relX = ((e.clientX - rect.left) / Math.max(rect.width, 1)) * VB_W;

  let best = pts[0]!;
  let bestDist = Math.abs(best.x - relX);
  for (let i = 1; i < pts.length; i++) {
    const d = Math.abs(pts[i]!.x - relX);
    if (d < bestDist) {
      bestDist = d;
      best = pts[i]!;
    }
  }
  return best.iso;
}

const onPointerDown = (e: PointerEvent) => {
  isScrubbing = true;
  svgRef.value?.setPointerCapture(e.pointerId);
  const picked = nearestDateFromPointer(e);
  if (picked) emit("update:date", picked);
};

const onPointerMove = (e: PointerEvent) => {
  if (!isScrubbing) return;
  const picked = nearestDateFromPointer(e);
  if (picked) emit("update:date", picked);
};

const onPointerUp = (e: PointerEvent) => {
  if (!isScrubbing) return;
  isScrubbing = false;
  if (svgRef.value?.hasPointerCapture(e.pointerId)) {
    svgRef.value.releasePointerCapture(e.pointerId);
  }
};
</script>

<template>
  <div class="yearly-chart">
    <svg
      ref="svgRef"
      :viewBox="`0 0 ${VB_W} ${VB_H}`"
      class="chart-svg"
      preserveAspectRatio="none"
      @pointerdown="onPointerDown"
      @pointermove="onPointerMove"
      @pointerup="onPointerUp"
      @pointercancel="onPointerUp"
    >
      <defs>
        <linearGradient
          v-for="s in renderedSeries"
          :id="s.id"
          :key="s.id"
          x1="0"
          y1="0"
          x2="0"
          y2="1"
        >
          <stop offset="0%" :stop-color="s.color" stop-opacity="0.32" />
          <stop offset="100%" :stop-color="s.color" stop-opacity="0.02" />
        </linearGradient>
      </defs>

      <!-- Subtle horizontal gridlines -->
      <line
        v-for="frac in [0, 0.5, 1]"
        :key="frac"
        :x1="PAD_L"
        :x2="VB_W - padR"
        :y1="PAD_T + PLOT_H * frac"
        :y2="PAD_T + PLOT_H * frac"
        class="grid-line"
      />

      <!-- Vertical Y-axis ticks (top + mid only, omitting 0) -->
      <text
        v-for="(tick, idx) in leftYTicks"
        :key="`ly-${idx}`"
        :x="PAD_L - 5"
        :y="tick.y"
        text-anchor="end"
        dominant-baseline="central"
        class="y-axis-label"
      >
        {{ tick.label }}
      </text>
      <text
        v-for="(tick, idx) in rightYTicks"
        :key="`ry-${idx}`"
        :x="VB_W - padR + 5"
        :y="tick.y"
        text-anchor="start"
        dominant-baseline="central"
        class="y-axis-label"
      >
        {{ tick.label }}
      </text>

      <!-- Subtle rain ticks along baseline for notable rain days (>= 5mm) -->
      <g v-if="rainTicks.length > 0" class="rain-ticks">
        <line
          v-for="(tick, idx) in rainTicks"
          :key="`rt-${idx}`"
          :x1="tick.x"
          :x2="tick.x"
          :y1="PAD_T + PLOT_H - tick.h"
          :y2="PAD_T + PLOT_H"
          :stroke-opacity="tick.opacity"
          stroke="#38BDF8"
          stroke-width="1.35"
          stroke-linecap="round"
        />
      </g>

      <!-- Area fills + crisp polylines -->
      <g v-for="s in renderedSeries" :key="`series-${s.id}`">
        <path v-if="s.paths.area" :d="s.paths.area" :fill="`url(#${s.id})`" />
        <path
          v-if="s.paths.line"
          :d="s.paths.line"
          fill="none"
          :stroke="s.color"
          stroke-width="1.8"
          stroke-linejoin="round"
          stroke-linecap="round"
        />
      </g>

      <!-- Active date vertical cursor -->
      <line
        :x1="activeX"
        :x2="activeX"
        :y1="PAD_T - 2"
        :y2="PAD_T + PLOT_H"
        class="cursor-line"
      />

      <!-- Active day dots -->
      <circle
        v-for="s in renderedSeries"
        :key="`dot-${s.id}`"
        :cx="activeX"
        :cy="s.activeY"
        r="3.8"
        :fill="s.color"
        class="active-dot"
      />

      <!-- Month ticks -->
      <text
        v-for="tick in monthTicks"
        :key="tick.label"
        :x="tick.x"
        :y="VB_H - 5"
        text-anchor="start"
        class="axis-label"
      >
        {{ tick.label }}
      </text>
    </svg>

    <div class="chart-legend">
      <div v-for="s in renderedSeries" :key="s.label" class="legend-item">
        <span class="legend-dot" :style="{ backgroundColor: s.color }" />
        <span class="legend-label">{{ s.label }}</span>
        <strong class="legend-value">{{ s.formattedVal }}</strong>
      </div>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.yearly-chart {
  width: 100%;
  user-select: none;
}

.chart-svg {
  display: block;
  width: 100%;
  height: 124px;
  cursor: pointer;
  touch-action: none;
  overflow: visible;
}

.grid-line {
  stroke: var(--md-outline-variant);
  stroke-width: 0.75;
  stroke-dasharray: 2 3;
}

.cursor-line {
  stroke: var(--md-on-surface);
  stroke-opacity: 0.45;
  stroke-width: 1.25;
  stroke-dasharray: 3 2;
}

.active-dot {
  stroke: var(--md-surface-container-low);
  stroke-width: 1.8;
}

.axis-label {
  fill: var(--md-on-surface-variant);
  font-size: 9.5px;
  font-weight: 600;
  font-family: var(--font-sans);
}

.y-axis-label {
  fill: var(--md-on-surface-variant);
  fill-opacity: 0.78;
  font-size: 8.5px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.chart-legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-top: 6px;
}

.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  color: var(--md-on-surface-variant);

  .legend-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    flex-shrink: 0;
  }

  .legend-value {
    color: var(--md-on-surface);
    font-variant-numeric: tabular-nums;
    font-weight: 700;
  }
}
</style>
