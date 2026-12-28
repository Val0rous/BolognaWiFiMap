<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
} from "@shared/types";
import IconClose from "@/components/icons/IconClose.vue";
import View, { type ViewType } from "@/utils/views";
import { settings } from "@/utils/settings";
import { formatClockTimeAmPm } from "@/utils/utils";
import {
  buildAllZoneSearchItems,
  filterZonesByQuery,
  getBusiestRoutes,
  getBusiestZones,
} from "@/utils/zoneSearch";
import { useSwipeDismiss } from "@/utils/useSwipeDismiss";
import type { SelectedMovement } from "@/scripts/polygons";
import { t } from "@/i18n";

const props = defineProps<{
  open: boolean;
  view: ViewType;
  areas: Area[];
  date: string;
  hour: number;
  minute: number;
  crowding: CrowdingByDate;
  attendance: AttendanceByDate;
  movements: MovementsByDate;
  medians: MediansByDate;
}>();

const emit = defineEmits<{
  close: [];
  "select-area": [zoneId: string];
  "select-movement": [movement: SelectedMovement];
}>();

const query = ref("");
const inputRef = ref<HTMLInputElement | null>(null);
const { swipeStyle, swipeListeners } = useSwipeDismiss(() => emit("close"), ".zs-body", 640);

const isInterpolated = computed(() => settings.dataMode === "interpolated");
const isRouteView = computed(
  () => props.view === View.Movements || props.view === View.Medians
);

const activeClockLabel = computed(() =>
  formatClockTimeAmPm(
    props.hour,
    isInterpolated.value ? props.minute : 0,
    settings.use24HourTime
  )
);

const allZones = computed(() => {
  if (!props.open) return [];
  return buildAllZoneSearchItems({
    areas: props.areas,
    view: props.view,
    date: props.date,
    hour: props.hour,
    minute: props.minute,
    interpolated: isInterpolated.value,
    crowding: props.crowding,
    attendance: props.attendance,
    movements: props.movements,
    medians: props.medians,
  });
});

const busiestZones = computed(() =>
  isRouteView.value ? [] : getBusiestZones(allZones.value, 5)
);

const busiestRoutes = computed(() => {
  if (!props.open || !isRouteView.value) return [];
  return getBusiestRoutes({
    areas: props.areas,
    view: props.view,
    date: props.date,
    hour: props.hour,
    minute: props.minute,
    interpolated: isInterpolated.value,
    movements: props.movements,
    medians: props.medians,
    passengersUnit: t("sheet.passengers").toLowerCase(),
    limit: 5,
  });
});

const hasQuery = computed(() => query.value.trim().length > 0);
const filteredZones = computed(() => filterZonesByQuery(allZones.value, query.value));

const busiestHeading = computed(() => {
  if (props.view === View.Movements) {
    return `${t("search.busiestRoutesAt")} ${activeClockLabel.value}`;
  }
  if (props.view === View.Medians) {
    return `${t("search.slowestRoutesAt")} ${activeClockLabel.value}`;
  }
  return `${t("search.busiestZonesAt")} ${activeClockLabel.value}`;
});

const busiestMetricLabel = computed(() => {
  switch (props.view) {
    case View.Attendance:
      return t("sheet.attendance");
    case View.Movements:
      return t("sheet.passengers");
    case View.Medians:
      return t("sheet.medianTime");
    default:
      return t("sheet.crowding");
  }
});

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      query.value = "";
      if (typeof window !== "undefined" && window.innerWidth >= 640) {
        void nextTick(() => inputRef.value?.focus());
      }
    }
  }
);

const handlePickArea = (zoneId: string) => {
  emit("select-area", zoneId);
  emit("close");
};

const handlePickRoute = (fromId: string, toId: string) => {
  emit("select-movement", { fromId, toId });
  emit("close");
};

const handleInputKeydown = (e: KeyboardEvent) => {
  if (e.key === "Enter" && hasQuery.value && filteredZones.value.length > 0) {
    const first = filteredZones.value[0];
    if (first) {
      e.preventDefault();
      handlePickArea(first.zoneId);
    }
  }
};

const onKeydown = (e: KeyboardEvent) => {
  if (e.key === "Escape" && props.open) {
    emit("close");
  }
};

onMounted(() => window.addEventListener("keydown", onKeydown));
onBeforeUnmount(() => window.removeEventListener("keydown", onKeydown));
</script>

<template>
  <Teleport to="body">
    <Transition name="zs-modal">
      <div
        v-if="open"
        class="zs-backdrop"
        role="dialog"
        aria-modal="true"
        :aria-label="t('search.title')"
        @click.self="emit('close')"
      >
        <div class="zs-surface" :style="swipeStyle" v-on="swipeListeners">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <div class="zs-header">
            <h2>{{ t("search.title") }}</h2>
            <button class="close-btn" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>

          <div class="zs-search-wrap">
            <div class="zs-search-box">
              <svg class="zs-search-icon" width="18" height="18" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                <path
                  d="M784-120 532-372q-30 24-69 38t-83 14q-109 0-184.5-75.5T120-580q0-109 75.5-184.5T380-840q109 0 184.5 75.5T640-580q0 44-14 83t-38 69l252 252-56 56ZM380-400q75 0 127.5-52.5T560-580q0-75-52.5-127.5T380-760q-75 0-127.5 52.5T200-580q0 75 52.5 127.5T380-400Z"
                />
              </svg>
              <input
                ref="inputRef"
                v-model="query"
                type="search"
                class="zs-input"
                :placeholder="t('search.placeholder')"
                :aria-label="t('search.placeholder')"
                autocomplete="off"
                spellcheck="false"
                @keydown="handleInputKeydown"
              />
              <button
                v-if="hasQuery"
                type="button"
                class="zs-clear-btn"
                :aria-label="t('search.clear')"
                @click="query = ''"
              >
                <IconClose />
              </button>
            </div>
          </div>

          <div class="zs-body">
            <!-- Top 5 Busiest Spots (Zones or O-D Routes) when search input is empty -->
            <section v-if="!hasQuery" class="zs-section">
              <div class="zs-section-head">
                <span class="zs-section-title">{{ busiestHeading }}</span>
                <span class="zs-metric-pill">{{ busiestMetricLabel }}</span>
              </div>

              <!-- Busiest Zones (Areas / Crowding / Attendance) -->
              <div v-if="!isRouteView && busiestZones.length > 0" class="zs-rank-list">
                <button
                  v-for="(item, idx) in busiestZones"
                  :key="item.zoneId"
                  type="button"
                  class="zs-rank-row"
                  @click="handlePickArea(item.zoneId)"
                >
                  <span class="zs-rank-badge" :class="{ top: idx === 0 }">{{ idx + 1 }}</span>
                  <div class="zs-rank-main">
                    <div class="zs-rank-top">
                      <span class="zs-row-name">{{ item.zoneName }}</span>
                      <span class="zs-row-val">{{ item.valueLabel }}</span>
                    </div>
                    <div class="zs-bar-track">
                      <div class="zs-bar-fill" :style="{ width: `${Math.round(item.ratio * 100)}%` }" />
                    </div>
                  </div>
                </button>
              </div>

              <!-- Busiest O-D Routes (Movements / Medians) -->
              <div v-else-if="isRouteView && busiestRoutes.length > 0" class="zs-rank-list">
                <button
                  v-for="(route, idx) in busiestRoutes"
                  :key="`${route.fromId}|${route.toId}`"
                  type="button"
                  class="zs-rank-row"
                  @click="handlePickRoute(route.fromId, route.toId)"
                >
                  <span class="zs-rank-badge" :class="{ top: idx === 0 }">{{ idx + 1 }}</span>
                  <div class="zs-rank-main">
                    <div class="zs-rank-top">
                      <span class="zs-row-name">{{ route.fromName }} → {{ route.toName }}</span>
                      <span class="zs-route-vals">
                        <span class="zs-row-val">{{ route.primaryLabel }}</span>
                        <span v-if="route.secondaryLabel" class="zs-row-sub">{{ route.secondaryLabel }}</span>
                      </span>
                    </div>
                    <div class="zs-bar-track">
                      <div class="zs-bar-fill" :style="{ width: `${Math.round(route.ratio * 100)}%` }" />
                    </div>
                  </div>
                </button>
              </div>

              <p v-else class="zs-empty-hint">{{ t("search.noActivityHint") }}</p>
            </section>

            <!-- All 81 Zones (or Search Results) -->
            <section class="zs-section">
              <div class="zs-section-head">
                <span class="zs-section-title">
                  {{ hasQuery ? t("search.matchingZones") : t("search.allZones") }}
                </span>
                <span class="zs-count-pill">{{ filteredZones.length }}</span>
              </div>

              <div v-if="filteredZones.length > 0" class="zs-zone-list">
                <button
                  v-for="item in filteredZones"
                  :key="item.zoneId"
                  type="button"
                  class="zs-zone-row"
                  @click="handlePickArea(item.zoneId)"
                >
                  <span class="zs-row-name">{{ item.zoneName }}</span>
                  <span class="zs-zone-right">
                    <span v-if="item.valueLabel" class="zs-zone-metric">{{ item.valueLabel }}</span>
                    <svg class="zs-chevron" width="16" height="16" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                      <path d="M504-480 320-664l56-56 240 240-240 240-56-56 184-184Z" />
                    </svg>
                  </span>
                </button>
              </div>

              <p v-else class="zs-empty-hint">{{ t("search.noMatches") }}</p>
            </section>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style lang="scss" scoped>
.zs-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(10, 14, 22, 0.44);
  backdrop-filter: blur(6px);
  -webkit-backdrop-filter: blur(6px);

  @media (min-width: 640px) {
    align-items: center;
    padding: 24px;
  }
}

.zs-surface {
  width: 100%;
  height: 92dvh;
  max-height: 92dvh;
  display: flex;
  flex-direction: column;
  border-radius: 28px 28px 0 0;
  background: var(--md-surface-container-low);
  backdrop-filter: blur(24px) saturate(1.4);
  -webkit-backdrop-filter: blur(24px) saturate(1.4);
  border: none;
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  overflow: hidden;
  padding-bottom: max(12px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    height: min(680px, 86dvh);
    max-height: 86dvh;
    max-width: 460px;
    border-radius: 28px;
    border: 1px solid var(--md-outline-variant);
    padding-bottom: 14px;
  }
}

.sheet-handle-row {
  display: flex;
  justify-content: center;
  padding: 10px 0 2px;

  @media (min-width: 640px) {
    display: none;
  }

  .sheet-handle {
    width: 36px;
    height: 4px;
    border-radius: var(--md-shape-pill);
    background: var(--md-outline-variant);
  }
}

.zs-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 18px 8px;

  @media (min-width: 640px) {
    padding-top: 18px;
  }

  h2 {
    margin: 0;
    font-family: var(--font-display);
    font-size: 19px;
    font-weight: 700;
  }

  .close-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    border-radius: 50%;
    border: none;
    background: var(--md-surface-container-high);
    color: var(--md-on-surface);
    cursor: pointer;

    &:hover {
      background: var(--md-surface-container-highest);
    }
  }
}

.zs-search-wrap {
  padding: 4px 18px 10px;
  flex-shrink: 0;
}

.zs-search-box {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 44px;
  padding: 0 12px 0 14px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container-high);
  border: 1px solid var(--md-outline-variant);
  transition: border-color 160ms ease, box-shadow 160ms ease;

  &:focus-within {
    border-color: var(--md-primary);
    box-shadow: 0 0 0 2px color-mix(in srgb, var(--md-primary) 22%, transparent);
  }

  .zs-search-icon {
    color: var(--md-on-surface-variant);
    flex-shrink: 0;
  }

  .zs-input {
    flex: 1;
    min-width: 0;
    border: none;
    outline: none;
    background: transparent;
    color: var(--md-on-surface);
    font-family: var(--font-sans);
    font-size: 14px;
    font-weight: 500;

    &::placeholder {
      color: var(--md-on-surface-variant);
    }

    &::-webkit-search-cancel-button {
      display: none;
    }
  }

  .zs-clear-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 24px;
    height: 24px;
    border-radius: 50%;
    border: none;
    background: var(--md-surface-container-highest);
    color: var(--md-on-surface-variant);
    cursor: pointer;
    flex-shrink: 0;

    :deep(svg) {
      width: 14px;
      height: 14px;
    }
  }
}

.zs-body {
  padding: 2px 18px 10px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  overflow-y: auto;
  min-height: 0;
  flex: 1 1 auto;
}

.zs-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.zs-section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 0 2px;

  .zs-section-title {
    font-size: 11.5px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.04em;
    color: var(--md-on-surface-variant);
  }

  .zs-metric-pill {
    font-size: 10.5px;
    font-weight: 700;
    padding: 2px 8px;
    border-radius: var(--md-shape-pill);
    background: var(--md-primary-container);
    color: var(--md-on-primary-container);
  }

  .zs-count-pill {
    font-size: 11px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    padding: 2px 8px;
    border-radius: var(--md-shape-pill);
    background: var(--md-surface-container-high);
    color: var(--md-on-surface-variant);
  }
}

.zs-rank-list {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.zs-rank-row {
  display: flex;
  align-items: center;
  gap: 11px;
  width: 100%;
  padding: 10px 12px;
  border-radius: 16px;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container);
  color: var(--md-on-surface);
  text-align: left;
  cursor: pointer;
  transition: background-color 140ms ease, transform 140ms var(--md-spring);

  &:hover {
    background: var(--md-surface-container-high);
  }

  &:active {
    transform: scale(0.985);
  }

  .zs-rank-badge {
    width: 24px;
    height: 24px;
    border-radius: 8px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    font-size: 12px;
    font-weight: 800;
    font-variant-numeric: tabular-nums;
    background: var(--md-surface-container-highest);
    color: var(--md-on-surface-variant);
    flex-shrink: 0;

    &.top {
      background: var(--md-primary-container);
      color: var(--md-on-primary-container);
    }
  }

  .zs-rank-main {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 5px;
  }

  .zs-rank-top {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    gap: 8px;
  }

  .zs-route-vals {
    display: inline-flex;
    align-items: baseline;
    gap: 6px;
    flex-shrink: 0;
  }

  .zs-row-val {
    font-size: 13px;
    font-weight: 800;
    font-variant-numeric: tabular-nums;
    color: var(--md-primary);
    flex-shrink: 0;
  }

  .zs-row-sub {
    font-size: 11px;
    font-weight: 600;
    font-variant-numeric: tabular-nums;
    color: var(--md-on-surface-variant);
  }

  .zs-bar-track {
    width: 100%;
    height: 4px;
    border-radius: 999px;
    background: var(--md-surface-container-highest);
    overflow: hidden;
  }

  .zs-bar-fill {
    height: 100%;
    border-radius: 999px;
    background: var(--md-primary);
    transition: width 220ms var(--md-emphasized);
  }
}

.zs-zone-list {
  display: flex;
  flex-direction: column;
  border-radius: 20px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  overflow: hidden;
}

.zs-zone-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  width: 100%;
  padding: 11px 14px;
  border: none;
  border-bottom: 1px solid color-mix(in srgb, var(--md-outline-variant) 55%, transparent);
  background: transparent;
  color: var(--md-on-surface);
  text-align: left;
  cursor: pointer;
  transition: background-color 120ms ease;

  &:last-child {
    border-bottom: none;
  }

  &:hover {
    background: var(--md-surface-container-high);
  }

  .zs-zone-right {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    flex-shrink: 0;
  }

  .zs-zone-metric {
    font-size: 12px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    color: var(--md-on-surface-variant);
    padding: 2px 8px;
    border-radius: var(--md-shape-pill);
    background: var(--md-surface-container-high);
  }

  .zs-chevron {
    color: var(--md-on-surface-variant);
    opacity: 0.7;
  }
}

.zs-row-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--md-on-surface);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  min-width: 0;
}

.zs-empty-hint {
  margin: 0;
  padding: 12px 14px;
  border-radius: 16px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  font-size: 12.5px;
  line-height: 1.45;
  color: var(--md-on-surface-variant);
  text-align: center;
}

.zs-modal-enter-active,
.zs-modal-leave-active {
  transition: opacity 200ms var(--md-emphasized);

  .zs-surface {
    transition: transform 280ms var(--md-spring), opacity 200ms var(--md-emphasized);
  }
}

.zs-modal-enter-from,
.zs-modal-leave-to {
  opacity: 0;

  .zs-surface {
    opacity: 0;
    transform: translateY(28px) scale(0.97);
  }
}
</style>
