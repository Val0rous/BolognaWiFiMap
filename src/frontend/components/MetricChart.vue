<script setup lang="ts">
import { computed, ref } from "vue";
import { isContinuousTime } from "@/utils/settings";

export interface ChartSeries {
  label: string;
  values: number[];
  color: string;
  type: "line" | "bar";
}

const props = defineProps<{
  series: ChartSeries[];
  selectedHour: number;
  selectedMinute?: number;
  /** When true, each series scales to its own max (great for dual-unit charts like Passengers + Seconds). */
  independentScales?: boolean;
}>();

const emit = defineEmits<{
  "update:hour": [hour: number];
  "update:time": [time: { hour: number; minute: number }];
}>();

const svgRef = ref<SVGSVGElement | null>(null);
let isScrubbing = false;

const VB_W = 340;
const VB_H = 128;
const PAD_L = 10;
const PAD_R = 10;
const PAD_T = 12;
const PAD_B = 22;
const PLOT_W = VB_W - PAD_L - PAD_R;
const PLOT_H = VB_H - PAD_T - PAD_B;

const xForHour = (h: number) => PAD_L + (h / 23) * PLOT_W;

const sharedMax = computed(() => {
  let max = 0;
  for (const s of props.series) {
    for (const v of s.values) {
      if (v > max) max = v;
    }
  }
  return max || 1;
});

function seriesMax(values: number[]): number {
  if (!props.independentScales) return sharedMax.value;
  let max = 0;
  for (const v of values) {
    if (v > max) max = v;
  }
  return max || 1;
}

function buildSmoothPath(values: number[], maxVal: number): { line: string; area: string } {
  const pts = values.map((v, i) => ({
    x: xForHour(i),
    y: PAD_T + PLOT_H - (Math.max(0, v) / maxVal) * PLOT_H,
  }));
  if (pts.length === 0) return { line: "", area: "" };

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

const fractionalHour = computed(
  () => Math.min(23, props.selectedHour + (props.selectedMinute ?? 0) / 60)
);

const renderedSeries = computed(() =>
  props.series.map((s, idx) => {
    const maxVal = seriesMax(s.values);
    const paths = s.type === "line" ? buildSmoothPath(s.values, maxVal) : null;
    const bars =
      s.type === "bar"
        ? s.values.map((v, hr) => {
            const barH = (Math.max(0, v) / maxVal) * PLOT_H;
            const barW = Math.max(4, PLOT_W / 24 - 3);
            return {
              x: xForHour(hr) - barW / 2,
              y: PAD_T + PLOT_H - barH,
              w: barW,
              h: barH,
              hr,
            };
          })
        : [];
    const h0 = props.selectedHour;
    const f = (props.selectedMinute ?? 0) / 60;
    const v0 = s.values[h0] ?? 0;
    const v1 = h0 < 23 ? (s.values[h0 + 1] ?? v0) : v0;
    const activeVal = f > 0 ? v0 + (v1 - v0) * f : v0;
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

const xTicks = [0, 4, 8, 12, 16, 20, 23];

function timeFromPointer(e: PointerEvent): { hour: number; minute: number } {
  const svg = svgRef.value;
  if (!svg) return { hour: props.selectedHour, minute: props.selectedMinute ?? 0 };
  const rect = svg.getBoundingClientRect();
  const relX = ((e.clientX - rect.left) / Math.max(rect.width, 1)) * VB_W;
  const frac = Math.max(0, Math.min(1, (relX - PAD_L) / PLOT_W));

  if (isContinuousTime.value) {
    // Allow scrubbing every minute from 00:00 to 23:59 (e.g. 17:50)
    const totalMinutes = Math.max(0, Math.min(23 * 60 + 59, Math.round(frac * (23 * 60 + 59))));
    return {
      hour: Math.floor(totalMinutes / 60),
      minute: totalMinutes % 60,
    };
  }

  return {
    hour: Math.max(0, Math.min(23, Math.round(frac * 23))),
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
        :x2="VB_W - PAD_R"
        :y1="PAD_T + PLOT_H * frac"
        :y2="PAD_T + PLOT_H * frac"
        class="grid-line"
      />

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

      <!-- Active hour vertical cursor (smoothly follows minutes in Interpolated mode) -->
      <line
        :x1="xForHour(fractionalHour)"
        :x2="xForHour(fractionalHour)"
        :y1="PAD_T - 2"
        :y2="PAD_T + PLOT_H"
        class="cursor-line"
      />

      <!-- Active dots on each line series -->
      <template v-for="s in renderedSeries" :key="`dot-${s.id}`">
        <circle
          v-if="s.type === 'line'"
          :cx="xForHour(fractionalHour)"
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
        {{ String(hr).padStart(2, "0") }}
      </text>
    </svg>

    <div class="chart-legend">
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
  font-size: 9.5px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.chart-legend {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 14px;
  margin-top: 4px;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--md-on-surface-variant);
}

.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.legend-swatch {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}
</style>
