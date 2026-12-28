<script setup lang="ts">
import { computed, ref } from "vue";
import { isContinuousTime, settings } from "@/utils/settings";
import { formatHourTick } from "@/utils/utils";

export interface ChartSeries {
  label: string;
  values: number[];
  color: string;
  type: "line" | "bar";
}

export interface ChartBaseline {
  label: string;
  /** Strictly 24 discrete hourly averages (`00`..`23`) for the active weekday */
  values: number[];
  /** Optional accent color hint (defaults to neutral muted surface tint) */
  color?: string;
  /** When `independentScales` is true, align baseline Y-scale with this series index (default 0) */
  scaleWithIndex?: number;
  /** Stable Y-axis floor (e.g. peak across all 7 weekdays) so stepping days never wobbles the scale */
  scaleFloor?: number;
}

const props = defineProps<{
  series: ChartSeries[];
  selectedHour: number;
  selectedMinute?: number;
  /** Optional Google Maps-style discrete 24-hour typical weekday background histogram */
  baseline?: ChartBaseline | null;
  /** When true, each series scales to its own max (great for dual-unit charts like Passengers + Seconds). */
  independentScales?: boolean;
  /** When true, format the left Y-axis ticks as compact durations (e.g. "4m", "1h5m"). */
  primaryFormatAsDuration?: boolean;
  /** When true (and independentScales is true), format the right Y-axis ticks as compact durations. */
  secondaryFormatAsDuration?: boolean;
}>();

const emit = defineEmits<{
  "update:hour": [hour: number];
  "update:time": [time: { hour: number; minute: number }];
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

const xForHour = (h: number) => PAD_L + (h / 24) * plotW.value;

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

const hasBaseline = computed(() =>
  Boolean(props.baseline && props.baseline.values.length === 24 && props.baseline.values.some((v) => v > 0))
);

const baselineScaleIndex = computed(() => props.baseline?.scaleWithIndex ?? 0);

const sharedMax = computed(() => {
  let max = 0;
  for (const s of props.series) {
    for (const v of s.values) {
      if (v > max) max = v;
    }
  }
  if (hasBaseline.value && props.baseline) {
    for (const v of props.baseline.values) {
      if (v > max) max = v;
    }
    if (props.baseline.scaleFloor && props.baseline.scaleFloor > max) {
      max = props.baseline.scaleFloor;
    }
  }
  return max || 1;
});

function seriesMax(values: number[], idx: number): number {
  if (!props.independentScales) return sharedMax.value;
  let max = 0;
  for (const v of values) {
    if (v > max) max = v;
  }
  if (hasBaseline.value && props.baseline && baselineScaleIndex.value === idx) {
    for (const v of props.baseline.values) {
      if (v > max) max = v;
    }
    if (props.baseline.scaleFloor && props.baseline.scaleFloor > max) {
      max = props.baseline.scaleFloor;
    }
  }
  return max || 1;
}

function buildSmoothPath(values: number[], maxVal: number): { line: string; area: string } {
  if (values.length === 0) return { line: "", area: "" };
  const yOf = (v: number) => PAD_T + PLOT_H - (Math.max(0, v) / maxVal) * PLOT_H;
  const pts: { x: number; y: number }[] = [
    { x: xForHour(0), y: yOf(values[0] ?? 0) },
    ...values.map((v, i) => ({
      x: xForHour(i + 0.5),
      y: yOf(v),
    })),
  ];
  if (values.length >= 24) {
    pts.push({
      x: xForHour(24),
      y: yOf(values[23] ?? 0),
    });
  }

  let d = `M ${pts[0]!.x.toFixed(1)} ${pts[0]!.y.toFixed(1)}`;
  for (let i = 0; i < pts.length - 1; i++) {
    const curr = pts[i]!;
    const next = pts[i + 1]!;
    const midX = (curr.x + next.x) / 2;
    const midY = (curr.y + next.y) / 2;
    d += ` Q ${curr.x.toFixed(1)} ${curr.y.toFixed(1)}, ${midX.toFixed(1)} ${midY.toFixed(1)}`;
  }
  const last = pts[pts.length - 1]!;
  d += ` L ${last.x.toFixed(1)} ${last.y.toFixed(1)}`;

  const baseY = (PAD_T + PLOT_H).toFixed(1);
  const area = `${d} L ${last.x.toFixed(1)} ${baseY} L ${pts[0]!.x.toFixed(1)} ${baseY} Z`;
  return { line: d, area };
}

function sampleCenteredSeries(values: number[], xHour: number): number {
  if (values.length === 0) return 0;
  const u = Math.max(0, Math.min(values.length - 1, xHour - 0.5));
  const i0 = Math.floor(u);
  const i1 = Math.min(values.length - 1, i0 + 1);
  const frac = u - i0;
  const v0 = values[i0] ?? 0;
  const v1 = values[i1] ?? v0;
  return v0 + (v1 - v0) * frac;
}

const cursorHour = computed(() =>
  isContinuousTime.value
    ? Math.min(24, props.selectedHour + (props.selectedMinute ?? 0) / 60)
    : props.selectedHour + 0.5
);

const leftYTicks = computed(() => {
  const top = props.independentScales ? seriesMax(props.series[0]?.values ?? [], 0) : sharedMax.value;
  if (top <= 1 && !props.series.some((s) => s.values.some((v) => v > 0)) && !hasBaseline.value) {
    return [];
  }
  const mid = top / 2;
  const isDur = Boolean(props.primaryFormatAsDuration);
  const topLbl = formatYAxisTick(top, isDur);
  const midLbl = formatYAxisTick(mid, isDur);
  const ticks = [{ y: PAD_T, label: topLbl }];
  if (midLbl && midLbl !== topLbl) ticks.push({ y: PAD_T + PLOT_H * 0.5, label: midLbl });
  return ticks;
});

const rightYTicks = computed(() => {
  if (!props.independentScales || props.series.length < 2) return [];
  const sec = props.series[1]!;
  const hasSec = sec.values.some((v) => v > 0) || (hasBaseline.value && baselineScaleIndex.value === 1);
  if (!hasSec) return [];
  const top = seriesMax(sec.values, 1);
  const mid = top / 2;
  const isDur = Boolean(props.secondaryFormatAsDuration);
  const topLbl = formatYAxisTick(top, isDur);
  const midLbl = formatYAxisTick(mid, isDur);
  const ticks = [{ y: PAD_T, label: topLbl }];
  if (midLbl && midLbl !== topLbl) ticks.push({ y: PAD_T + PLOT_H * 0.5, label: midLbl });
  return ticks;
});

const baselineBars = computed(() => {
  if (!hasBaseline.value || !props.baseline) return [];
  const targetIdx = baselineScaleIndex.value;
  const targetSeries = props.series[targetIdx];
  const maxVal = props.independentScales
    ? seriesMax(targetSeries?.values ?? [], targetIdx)
    : sharedMax.value;
  const barW = Math.max(4.5, plotW.value / 24 - 2.4);
  return props.baseline.values.map((v, hr) => {
    const barH = (Math.max(0, v) / maxVal) * PLOT_H;
    return {
      x: xForHour(hr + 0.5) - barW / 2,
      y: PAD_T + PLOT_H - barH,
      w: barW,
      h: Math.max(barH, v > 0 ? 1.5 : 0),
      hr,
    };
  });
});

const renderedSeries = computed(() =>
  props.series.map((s, idx) => {
    const maxVal = seriesMax(s.values, idx);
    const paths = s.type === "line" ? buildSmoothPath(s.values, maxVal) : null;
    const bars =
      s.type === "bar"
        ? s.values.map((v, hr) => {
            const barH = (Math.max(0, v) / maxVal) * PLOT_H;
            const barW = Math.max(4, plotW.value / 24 - 3);
            return {
              x: xForHour(hr + 0.5) - barW / 2,
              y: PAD_T + PLOT_H - barH,
              w: barW,
              h: barH,
              hr,
            };
          })
        : [];
    const activeVal = sampleCenteredSeries(s.values, cursorHour.value);
    const activeY = PAD_T + PLOT_H - (Math.max(0, activeVal) / maxVal) * PLOT_H;

    return {
      id: `grad-${idx}-${s.label.replace(/\s+/g, "")}`,
      ...s,
      paths,
      bars,
      activeY,
    };
  })
);

const xTicks = computed(() =>
  settings.use24HourTime ? [0, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22] : [0, 3, 6, 9, 12, 15, 18, 21]
);

function timeFromPointer(e: PointerEvent): { hour: number; minute: number } {
  const svg = svgRef.value;
  if (!svg) return { hour: props.selectedHour, minute: props.selectedMinute ?? 0 };
  const rect = svg.getBoundingClientRect();
  const relX = ((e.clientX - rect.left) / Math.max(rect.width, 1)) * VB_W;
  const frac = Math.max(0, Math.min(1, (relX - PAD_L) / plotW.value));

  if (isContinuousTime.value) {
    // Allow scrubbing every minute from 00:00 to 23:59 across the full 0..24h day span
    const totalMinutes = Math.max(0, Math.min(23 * 60 + 59, Math.round(frac * 1440)));
    return {
      hour: Math.floor(totalMinutes / 60),
      minute: totalMinutes % 60,
    };
  }

  return {
    hour: Math.max(0, Math.min(23, Math.floor(frac * 24))),
    minute: 0,
  };
}

const emitTime = (time: { hour: number; minute: number }) => {
  emit("update:hour", time.hour);
  emit("update:time", time);
};

const onPointerDown = (e: PointerEvent) => {
  isScrubbing = true;
  svgRef.value?.setPointerCapture(e.pointerId);
  emitTime(timeFromPointer(e));
};

const onPointerMove = (e: PointerEvent) => {
  if (!isScrubbing) return;
  emitTime(timeFromPointer(e));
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
  <div class="metric-chart">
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
          <stop offset="0%" :stop-color="s.color" stop-opacity="0.28" />
          <stop offset="100%" :stop-color="s.color" stop-opacity="0.02" />
        </linearGradient>
      </defs>

      <!-- Subtle horizontal guide lines -->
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

      <!-- Typical weekday discrete 24-hour background histogram (Google Maps style) -->
      <g v-if="baselineBars.length > 0" class="baseline-bars">
        <rect
          v-for="b in baselineBars"
          :key="`base-${b.hr}`"
          :x="b.x"
          :y="b.y"
          :width="b.w"
          :height="b.h"
          rx="2.5"
          :class="['baseline-bar', { active: b.hr === selectedHour }]"
        />
      </g>

      <!-- Bars first, then lines/areas -->
      <template v-for="s in renderedSeries" :key="`bars-${s.id}`">
        <g v-if="s.type === 'bar'">
          <rect
            v-for="b in s.bars"
            :key="b.hr"
            :x="b.x"
            :y="b.y"
            :width="b.w"
            :height="b.h"
            rx="3"
            :fill="s.color"
            :fill-opacity="b.hr === selectedHour ? 0.95 : 0.42"
          />
        </g>
      </template>

      <template v-for="s in renderedSeries" :key="`lines-${s.id}`">
        <g v-if="s.type === 'line' && s.paths">
          <path :d="s.paths.area" :fill="`url(#${s.id})`" />
          <path
            :d="s.paths.line"
            fill="none"
            :stroke="s.color"
            stroke-width="2.2"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </g>
      </template>

      <!-- Active hour vertical cursor (centered at :30 in discrete mode, smooth clock in continuous mode) -->
      <line
        :x1="xForHour(cursorHour)"
        :x2="xForHour(cursorHour)"
        :y1="PAD_T - 2"
        :y2="PAD_T + PLOT_H"
        class="cursor-line"
      />

      <!-- Active dots on each line series -->
      <template v-for="s in renderedSeries" :key="`dot-${s.id}`">
        <circle
          v-if="s.type === 'line'"
          :cx="xForHour(cursorHour)"
          :cy="s.activeY"
          r="4.2"
          :fill="s.color"
          class="cursor-dot"
        />
      </template>

      <!-- Hour tick labels -->
      <text
        v-for="hr in xTicks"
        :key="hr"
        :x="xForHour(hr)"
        :y="VB_H - 5"
        text-anchor="middle"
        class="axis-label"
      >
        {{ formatHourTick(hr, settings.use24HourTime) }}
      </text>
    </svg>

    <div class="chart-legend">
      <span v-if="hasBaseline && baseline" class="legend-item baseline-legend">
        <span class="legend-bar-swatch" />
        {{ baseline.label }}
      </span>
      <span v-for="s in series" :key="s.label" class="legend-item">
        <span class="legend-swatch" :style="{ backgroundColor: s.color }" />
        {{ s.label }}
      </span>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.metric-chart {
  width: 100%;
  user-select: none;
}

.chart-svg {
  display: block;
  width: 100%;
  height: 132px;
  cursor: ew-resize;
  touch-action: none;
}

.grid-line {
  stroke: var(--md-outline-variant);
  stroke-width: 0.75;
  stroke-dasharray: 2 3;
}

.baseline-bar {
  fill: var(--md-on-surface);
  fill-opacity: 0.14;
  transition: fill-opacity 120ms ease;

  &.active {
    fill-opacity: 0.28;
  }
}

.cursor-line {
  stroke: var(--md-on-surface);
  stroke-opacity: 0.45;
  stroke-width: 1.25;
}

.cursor-dot {
  stroke: var(--md-surface-container-lowest);
  stroke-width: 2;
}

.axis-label {
  fill: var(--md-on-surface-variant);
  font-size: 9px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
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
  flex-wrap: nowrap;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  height: 18px;
  margin-top: 4px;
  font-size: 11px;
  font-weight: 600;
  color: var(--md-on-surface-variant);
  overflow: hidden;
}

.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  white-space: nowrap;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
}

.legend-swatch {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  flex-shrink: 0;
}

.legend-bar-swatch {
  width: 7px;
  height: 9px;
  border-radius: 2px;
  background: var(--md-on-surface);
  opacity: 0.26;
  flex-shrink: 0;
}
</style>
