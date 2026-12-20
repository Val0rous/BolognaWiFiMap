<script setup lang="ts">
import { computed } from "vue";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
} from "@shared/types";
import type { SelectedMovement } from "@/scripts/polygons";
import IconClose from "@/components/icons/IconClose.vue";
import MetricChart, { type ChartSeries } from "./MetricChart.vue";
import { isDark } from "@/utils/theme";
import { settings } from "@/utils/settings";
import {
  formatDistanceMeters,
  formatDurationSeconds,
  formatSpeedKmh,
  haversineDistanceMeters,
  sampleHourlyValue,
} from "@/utils/utils";
import { t } from "@/i18n";

const props = defineProps<{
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
}>();

const emit = defineEmits<{
  close: [];
  "update:hour": [hour: number];
  "select-movement": [movement: SelectedMovement];
}>();

const isOpen = computed(() => props.selectedAreaId !== null || props.selectedMovement !== null);

const areaById = computed(() => new Map(props.areas.map((a) => [a.zone_id, a])));

const selectedArea = computed(() =>
  props.selectedAreaId ? (areaById.value.get(props.selectedAreaId) ?? null) : null
);

const areaCrowding = computed<number[]>(() => {
  if (!props.selectedAreaId) return [];
  return props.crowding[props.date]?.[props.selectedAreaId] ?? new Array(24).fill(0);
});

const areaAttendance = computed<number[]>(() => {
  if (!props.selectedAreaId) return [];
  return props.attendance[props.date]?.[props.selectedAreaId] ?? new Array(24).fill(0);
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

// Compute hourly inflow/outflow/net flow for the selected area
const areaFlow = computed(() => {
  if (!props.selectedAreaId) return { inflow: 0, outflow: 0, net: 0 };
  const daily = props.movements[props.date];
  if (!daily) return { inflow: 0, outflow: 0, net: 0 };

  let inflow = 0;
  let outflow = 0;
  for (const fromId of Object.keys(daily)) {
    const dests = daily[fromId];
    if (!dests) continue;
    if (fromId === props.selectedAreaId) {
      for (const toId of Object.keys(dests)) {
        if (toId !== fromId) outflow += dests[toId]?.[props.hour] ?? 0;
      }
    } else if (dests[props.selectedAreaId]) {
      inflow += dests[props.selectedAreaId]?.[props.hour] ?? 0;
    }
  }
  return { inflow, outflow, net: inflow - outflow };
});

// Top outgoing movement connections for the selected area at the current hour
const areaConnections = computed(() => {
  if (!props.selectedAreaId) return [];
  const outgoing = props.movements[props.date]?.[props.selectedAreaId];
  const outgoingMedians = props.medians[props.date]?.[props.selectedAreaId];
  if (!outgoing) return [];

  const list: { toId: string; toName: string; passengers: number; medianSec: number }[] = [];
  for (const toId of Object.keys(outgoing)) {
    const pass = outgoing[toId]?.[props.hour] ?? 0;
    if (pass <= 0) continue;
    const toArea = areaById.value.get(toId);
    list.push({
      toId,
      toName: toArea?.zone_name ?? toId,
      passengers: pass,
      medianSec: outgoingMedians?.[toId]?.[props.hour] ?? 0,
    });
  }

  return list.sort((a, b) => b.passengers - a.passengers).slice(0, 6);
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
    props.movements[props.date]?.[props.selectedMovement.fromId]?.[props.selectedMovement.toId] ??
    new Array(24).fill(0)
  );
});

const movementMedians = computed<number[]>(() => {
  if (!props.selectedMovement) return [];
  return (
    props.medians[props.date]?.[props.selectedMovement.fromId]?.[props.selectedMovement.toId] ??
    new Array(24).fill(0)
  );
});

const passengersStats = computed(() => computeStats(movementPassengers.value));
const mediansStats = computed(() => computeStats(movementMedians.value));

const movementDistanceMeters = computed<number>(() => {
  if (!fromArea.value || !toArea.value) return 0;
  return haversineDistanceMeters(
    fromArea.value.latitude,
    fromArea.value.longitude,
    toArea.value.latitude,
    toArea.value.longitude
  );
});

const isInterpolated = computed(() => settings.dataMode === "interpolated");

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
  const v = sampleHourlyValue(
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
    type: "bar",
  },
  {
    label: t("sheet.medianTime"),
    values: movementMedians.value,
    color: isDark.value ? "#CE93D8" : "#9C27B0",
    type: "line",
  },
]);

const hourLabel = computed(
  () => `${String(props.hour).padStart(2, "0")}:${String(props.minute).padStart(2, "0")}`
);
</script>

<template>
  <Transition name="sheet-slide">
    <aside v-if="isOpen" class="m3e-sheet" aria-live="polite">
      <div class="sheet-handle-row">
        <span class="sheet-handle" />
      </div>

      <!-- AREA DETAIL VIEW -->
      <template v-if="selectedArea">
        <div class="sheet-header">
          <div class="sheet-title-wrap">
            <h2 class="sheet-title">{{ selectedArea.zone_name }}</h2>
            <span class="sheet-subtitle">{{ date }} · {{ hourLabel }}</span>
          </div>
          <button class="sheet-close" :aria-label="t('sheet.close')" @click="emit('close')">
            <IconClose />
          </button>
        </div>

        <div class="sheet-body">
          <div class="stat-grid">
            <div class="stat-card crowding">
              <span class="stat-label">{{ t("sheet.crowding") }}</span>
              <span class="stat-value">{{ currentAreaCrowding }}</span>
              <span class="stat-meta">
                {{ t("sheet.peak") }} {{ crowdingStats.peak }} · {{ t("sheet.average") }}
                {{ crowdingStats.avg }}
              </span>
            </div>

            <div class="stat-card attendance">
              <span class="stat-label">{{ t("sheet.attendance") }}</span>
              <span class="stat-value">{{ currentAreaAttendance }}</span>
              <span class="stat-meta">
                {{ t("sheet.peak") }} {{ attendanceStats.peak }} · {{ t("sheet.average") }}
                {{ attendanceStats.avg }}
              </span>
            </div>
          </div>

          <div v-if="areaFlow.inflow > 0 || areaFlow.outflow > 0" class="flow-strip">
            <span class="flow-title">{{ t("sheet.netFlow") }}</span>
            <span class="flow-pills">
              <span class="flow-detail">{{ t("sheet.inflow") }} {{ areaFlow.inflow }}</span>
              <span class="flow-detail">{{ t("sheet.outflow") }} {{ areaFlow.outflow }}</span>
              <span
                class="flow-badge"
                :class="{
                  filling: areaFlow.net > 0,
                  emptying: areaFlow.net < 0,
                }"
              >
                {{ areaFlow.net > 0 ? `+${areaFlow.net}` : areaFlow.net }} ·
                {{
                  areaFlow.net > 0
                    ? t("sheet.filling")
                    : areaFlow.net < 0
                      ? t("sheet.emptying")
                      : t("sheet.balanced")
                }}
              </span>
            </span>
          </div>

          <div class="chart-card">
            <div class="chart-header">
              <span class="section-label">{{ t("sheet.hourlyProfile") }}</span>
              <span class="section-hint">{{ t("sheet.tapHourHint") }}</span>
            </div>
            <MetricChart
              :series="areaChartSeries"
              :selected-hour="hour"
              :selected-minute="minute"
              @update:hour="emit('update:hour', $event)"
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
        </div>
      </template>

      <!-- MOVEMENT DETAIL VIEW -->
      <template v-else-if="selectedMovement">
        <div class="sheet-header">
          <div class="sheet-title-wrap">
            <h2 class="sheet-title movement-title">
              <span class="endpoint-chip from">{{ t("sheet.fromBadge") }}</span>
              <span>{{ fromArea?.zone_name ?? selectedMovement.fromId }}</span>
              <span class="arrow">→</span>
              <span class="endpoint-chip to">{{ t("sheet.toBadge") }}</span>
              <span>{{ toArea?.zone_name ?? selectedMovement.toId }}</span>
            </h2>
            <span class="sheet-subtitle">{{ date }} · {{ hourLabel }}</span>
          </div>
          <div class="header-actions">
            <button
              v-if="hasReverseMovement"
              class="swap-btn"
              title="Swap direction"
              @click="
                emit('select-movement', {
                  fromId: selectedMovement.toId,
                  toId: selectedMovement.fromId,
                })
              "
            >
              ⇄
            </button>
            <button class="sheet-close" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>
        </div>

        <div class="sheet-body">
          <div class="stat-grid">
            <div class="stat-card movements">
              <span class="stat-label">{{ t("sheet.passengers") }}</span>
              <span class="stat-value">{{ currentMovementPassengers }}</span>
              <span class="stat-meta">
                {{ t("sheet.dailyTotal") }} {{ passengersStats.total.toLocaleString() }} ·
                {{ t("sheet.peak") }} {{ passengersStats.peak }}
              </span>
            </div>

            <div class="stat-card medians">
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
              {{ t("sheet.distance") }}:
              <strong>{{ formatDistanceMeters(movementDistanceMeters) }}</strong>
            </span>
            <span class="flow-pills">
              <span class="flow-detail">{{ t("sheet.avgSpeed") }}</span>
              <span class="flow-badge filling">{{ movementSpeedLabel }}</span>
            </span>
          </div>

          <div class="chart-card">
            <div class="chart-header">
              <span class="section-label">{{ t("sheet.hourlyProfile") }}</span>
              <span class="section-hint">{{ t("sheet.tapHourHint") }}</span>
            </div>
            <MetricChart
              :series="movementChartSeries"
              :selected-hour="hour"
              :selected-minute="minute"
              :independent-scales="true"
              @update:hour="emit('update:hour', $event)"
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
  z-index: 18;
  left: 12px;
  right: 12px;
  bottom: calc(176px + env(safe-area-inset-bottom));
  max-height: min(48dvh, 420px);
  display: flex;
  flex-direction: column;
  border-radius: var(--md-shape-sheet);
  background: var(--md-surface-container-low);
  backdrop-filter: blur(22px) saturate(1.45);
  -webkit-backdrop-filter: blur(22px) saturate(1.45);
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  overflow: hidden;

  // Desktop: sleek floating side panel vertically centered on the left
  @media (min-width: 960px) {
    left: 16px;
    right: auto;
    top: calc(50% - 28px);
    bottom: auto;
    transform: translateY(-50%);
    width: 392px;
    max-height: min(640px, calc(100dvh - var(--topbar-height) - 208px));
  }

  // Wide desktop: left panel sits completely clear of the centered bottom dock
  @media (min-width: 1480px) {
    top: 50%;
    max-height: min(680px, calc(100dvh - var(--topbar-height) - 112px));
  }
}

.sheet-handle-row {
  display: flex;
  justify-content: center;
  padding: 8px 0 2px;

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
  padding: 10px 16px 10px;

  @media (min-width: 960px) {
    padding-top: 16px;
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
    flex-wrap: wrap;
    align-items: center;
    gap: 5px;
    font-size: 15px;

    .arrow {
      color: var(--view-movements);
      font-weight: 700;
    }

    .endpoint-chip {
      padding: 1px 6px;
      border-radius: var(--md-shape-pill);
      font-size: 9.5px;
      font-weight: 800;
      letter-spacing: 0.04em;
      color: #ffffff;

      &.from {
        background: #16a34a;
      }

      &.to {
        background: #e11d48;
      }
    }
  }
}

.sheet-subtitle {
  display: block;
  margin-top: 2px;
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

  &.crowding .stat-label {
    color: var(--view-crowding);
  }

  &.attendance .stat-label {
    color: var(--view-attendance);
  }

  &.movements .stat-label {
    color: var(--view-movements);
  }

  &.medians .stat-label {
    color: var(--view-medians);
  }
}

.chart-card,
.connections-card {
  padding: 10px 12px;
  border-radius: 18px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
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
    color: var(--md-on-surface);

    &.filling {
      background: var(--view-movements-container);
      color: var(--view-movements-on-container);
    }

    &.emptying {
      background: var(--md-surface-container-high);
      color: var(--md-on-surface-variant);
    }
  }
}

.chart-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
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

.sheet-slide-enter-active,
.sheet-slide-leave-active {
  transition: opacity 200ms var(--md-emphasized), transform 280ms var(--md-spring);
}

.sheet-slide-enter-from,
.sheet-slide-leave-to {
  opacity: 0;
  transform: translateY(20px) scale(0.97);

  @media (min-width: 960px) {
    transform: translate(-18px, -50%) scale(0.98);
  }
}
</style>
