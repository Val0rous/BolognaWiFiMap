<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";
import IconClose from "@/components/icons/IconClose.vue";
import WeatherIcon from "./WeatherIcon.vue";
import { intlLocale, t } from "@/i18n";
import { settings } from "@/utils/settings";
import { formatClockTimeAmPm, formatHourAmPm, formatHourClockAmPm } from "@/utils/utils";
import { useSwipeDismiss } from "@/utils/useSwipeDismiss";
import type { AqiLevel, DailyWeatherDetail } from "@/utils/weather";

const props = defineProps<{
  open: boolean;
  detail: DailyWeatherDetail | null;
  selectedHour: number;
  selectedMinute: number;
}>();

const emit = defineEmits<{
  close: [];
  "select-hour": [hour: number];
}>();

const { swipeStyle, swipeListeners } = useSwipeDismiss(() => emit("close"), ".wm-body", 640);
const stripRef = ref<HTMLElement | null>(null);

const formattedDate = computed(() => {
  if (!props.detail) return "";
  const d = new Date(`${props.detail.date}T12:00:00Z`);
  if (Number.isNaN(d.getTime())) return props.detail.date;
  return new Intl.DateTimeFormat(intlLocale.value, {
    weekday: "short",
    month: "short",
    day: "numeric",
    year: "numeric",
    timeZone: "UTC",
  }).format(d);
});

const timeLabel = computed(() =>
  formatClockTimeAmPm(props.selectedHour, props.selectedMinute, settings.use24HourTime)
);

function aqiRatingLabel(level: AqiLevel | null): string {
  switch (level) {
    case "good":
      return t("weather.aqiGood");
    case "fair":
      return t("weather.aqiFair");
    case "moderate":
      return t("weather.aqiModerate");
    case "poor":
      return t("weather.aqiPoor");
    case "veryPoor":
      return t("weather.aqiVeryPoor");
    case "extremelyPoor":
      return t("weather.aqiExtremelyPoor");
    default:
      return "";
  }
}

const activeCondition = computed(() =>
  props.detail ? t(`weather.${props.detail.active.labelKey}`) : ""
);

const complementaryTempText = computed(() => {
  const act = props.detail?.active;
  if (!act || !act.feelsLikeLabel) return "";
  return act.isFeelsLike
    ? `${t("weather.actualTemp")} ${act.actualTempLabel}`
    : `${t("weather.feelsLike")} ${act.feelsLikeLabel}`;
});

const activeAqiRating = computed(() =>
  props.detail ? aqiRatingLabel(props.detail.active.aqiLevel) : ""
);

const aqiScaleFraction = computed(() => {
  const q = props.detail?.active.aqi;
  if (q === null || q === undefined) return 0;
  return Math.max(0.02, Math.min(0.98, q / 120));
});

const aqiPeak = computed(() => {
  if (!props.detail) return 100;
  let m = 60;
  for (const h of props.detail.hours) {
    if (h.aqi !== null && h.aqi > m) m = h.aqi;
  }
  return m;
});

const EEA_SEGMENTS = [
  { color: "#22C55E", range: "0–20" },
  { color: "#84CC16", range: "21–40" },
  { color: "#F59E0B", range: "41–60" },
  { color: "#F97316", range: "61–80" },
  { color: "#EF4444", range: "81–100" },
  { color: "#A855F7", range: "100+" },
];

watch(
  () => props.open,
  async (isOpen) => {
    if (!isOpen) return;
    await nextTick();
    const strip = stripRef.value;
    if (!strip) return;
    const activeTile = strip.querySelector<HTMLElement>(".hour-tile.active");
    if (activeTile) {
      strip.scrollLeft = Math.max(0, activeTile.offsetLeft - strip.clientWidth / 2 + activeTile.clientWidth / 2);
    }
  }
);

const onKeydown = (e: KeyboardEvent) => {
  if (e.key === "Escape" && props.open) emit("close");
};

onMounted(() => window.addEventListener("keydown", onKeydown));
onBeforeUnmount(() => window.removeEventListener("keydown", onKeydown));
</script>

<template>
  <Teleport to="body">
    <Transition name="wm-modal">
      <div
        v-if="open && detail"
        class="wm-backdrop"
        role="dialog"
        aria-modal="true"
        :aria-label="t('weather.modalTitle')"
        @click.self="emit('close')"
      >
        <div class="wm-surface" :style="swipeStyle" v-on="swipeListeners">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <div class="wm-header">
            <div class="wm-title-wrap">
              <h2>{{ t("weather.modalTitle") }}</h2>
              <span class="wm-subtitle">Bologna · {{ formattedDate }} · {{ timeLabel }}</span>
            </div>
            <button class="close-btn" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>

          <div class="wm-body">
            <!-- Hero current-hour weather summary card -->
            <div class="hero-card">
              <div class="hero-main">
                <WeatherIcon :category="detail.active.category" :size="40" />
                <div class="hero-temp-block">
                  <span class="hero-temp">{{ detail.active.tempLabel }}</span>
                  <span class="hero-cond">
                    {{ activeCondition }}<template v-if="complementaryTempText"> · {{ complementaryTempText }}</template>
                  </span>
                </div>
              </div>

              <!-- Actual | Feels like temperature toggle (persisted) -->
              <div v-if="detail.hasFeelsLike" class="temp-mode-switch" role="radiogroup">
                <button
                  type="button"
                  role="radio"
                  :aria-checked="!settings.useFeelsLikeTemp"
                  class="temp-mode-btn"
                  :class="{ active: !settings.useFeelsLikeTemp }"
                  @click="settings.useFeelsLikeTemp = false"
                >
                  {{ t("weather.actualTemp") }}
                </button>
                <button
                  type="button"
                  role="radio"
                  :aria-checked="settings.useFeelsLikeTemp"
                  class="temp-mode-btn"
                  :class="{ active: settings.useFeelsLikeTemp }"
                  @click="settings.useFeelsLikeTemp = true"
                >
                  {{ t("weather.feelsLike") }}
                </button>
              </div>

              <div class="hero-stats">
                <div class="stat-pill">
                  <span class="stat-label">{{ t("weather.minMax") }}</span>
                  <span class="stat-val">
                    {{ Math.round(detail.minTempC) }}° / {{ Math.round(detail.maxTempC) }}°C
                  </span>
                </div>
                <div class="stat-pill">
                  <span class="stat-label">{{ t("weather.precipitation") }}</span>
                  <span class="stat-val" :class="{ rainy: detail.active.precipMm >= 0.2 || detail.totalPrecipMm >= 0.2 }">
                    <template v-if="detail.active.precipMm >= 0.2">
                      {{ detail.active.precipMm.toFixed(1) }} mm · {{ t("weather.dayTotal") }} {{ detail.totalPrecipMm.toFixed(1) }} mm
                    </template>
                    <template v-else-if="detail.totalPrecipMm >= 0.2">
                      {{ t("weather.dayTotal") }} {{ detail.totalPrecipMm.toFixed(1) }} mm
                    </template>
                    <template v-else>
                      {{ t("weather.noRain") }}
                    </template>
                  </span>
                </div>
                <div v-if="detail.active.humidity !== null" class="stat-pill">
                  <span class="stat-label">{{ t("weather.humidity") }}</span>
                  <span class="stat-val">{{ detail.active.humidity }}%</span>
                </div>
                <div v-if="detail.active.windSpeedKmh !== null" class="stat-pill">
                  <span class="stat-label">{{ t("weather.wind") }}</span>
                  <span class="stat-val">{{ detail.active.windSpeedKmh }} km/h</span>
                </div>
              </div>
            </div>

            <!-- Interactive 24-hour horizontal strip (Google Maps style) -->
            <div class="wm-card">
              <div class="card-head">
                <span class="card-title">{{ t("weather.hourlyTitle") }}</span>
                <span class="card-hint">{{ t("weather.tapHourHint") }}</span>
              </div>
              <div ref="stripRef" class="hourly-strip">
                <button
                  v-for="item in detail.hours"
                  :key="item.hour"
                  type="button"
                  class="hour-tile"
                  :class="{ active: item.hour === selectedHour }"
                  @click="emit('select-hour', item.hour)"
                >
                  <span class="ht-time">{{ formatHourClockAmPm(item.hour, settings.use24HourTime) }}</span>
                  <WeatherIcon :category="item.category" :size="20" />
                  <span class="ht-temp">{{ item.tempLabel }}</span>
                  <span class="ht-rain" :class="{ visible: Boolean(item.precipLabel) }">
                    {{ item.precipLabel ?? "—" }}
                  </span>
                </button>
              </div>
            </div>

            <!-- European Air Quality Index card (shown Aug 2022+) -->
            <div v-if="detail.hasAqi && detail.active.aqi !== null" class="wm-card">
              <div class="card-head">
                <span class="card-title">{{ t("weather.aqiTitle") }}</span>
                <span class="card-hint">{{ t("weather.aqiScaleLabel") }}</span>
              </div>

              <div class="aqi-hero">
                <span
                  class="aqi-score-badge"
                  :style="{ backgroundColor: detail.active.aqiColorHex ?? '#64748b' }"
                >
                  {{ detail.active.aqi }}
                </span>
                <div class="aqi-text-col">
                  <strong class="aqi-rating">{{ activeAqiRating }}</strong>
                  <span class="aqi-sub">
                    {{ t("weather.aqiPrefix") }} {{ detail.active.aqi }} · {{ timeLabel }}
                  </span>
                </div>
              </div>

              <!-- 6-tier EEA color scale with live marker -->
              <div class="eea-scale-wrap">
                <div class="eea-scale-bar">
                  <span
                    v-for="seg in EEA_SEGMENTS"
                    :key="seg.range"
                    class="eea-seg"
                    :style="{ backgroundColor: seg.color }"
                  />
                  <span
                    class="eea-marker"
                    :style="{ left: `${(aqiScaleFraction * 100).toFixed(1)}%` }"
                  />
                </div>
                <div class="eea-labels">
                  <span>0</span>
                  <span>20</span>
                  <span>40</span>
                  <span>60</span>
                  <span>80</span>
                  <span>100+</span>
                </div>
              </div>

              <!-- 24-hour AQI mini bar chart -->
              <div class="aqi-bars">
                <button
                  v-for="item in detail.hours"
                  :key="`q-${item.hour}`"
                  type="button"
                  class="aqi-bar-col"
                  :class="{ active: item.hour === selectedHour }"
                  :title="`${formatHourClockAmPm(item.hour, settings.use24HourTime)} · AQI ${item.aqi ?? '—'}`"
                  @click="emit('select-hour', item.hour)"
                >
                  <span
                    class="aqi-bar-fill"
                    :style="{
                      height: `${Math.max(12, Math.round(((item.aqi ?? 0) / aqiPeak) * 100))}%`,
                      backgroundColor: item.aqiColorHex ?? 'var(--md-outline-variant)',
                    }"
                  />
                </button>
              </div>
              <div class="aqi-bar-ticks">
                <span v-for="hr in [0, 6, 12, 18, 23]" :key="hr">
                  {{ formatHourAmPm(hr, settings.use24HourTime) }}
                </span>
              </div>
            </div>

            <a
              class="wm-attrib"
              href="https://open-meteo.com"
              target="_blank"
              rel="noopener noreferrer"
            >
              <span>{{ t("weather.attribution") }} (ERA5 &amp; CAMS · CC BY 4.0)</span>
              <svg width="12" height="12" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                <path
                  d="M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h280v80H200v560h560v-280h80v280q0 33-23.5 56.5T760-120H200Zm188-212-56-56 372-372H560v-80h280v280h-80v-144L388-332Z"
                />
              </svg>
            </a>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style lang="scss" scoped>
.wm-backdrop {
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

.wm-surface {
  width: 100%;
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
  padding-bottom: max(16px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    max-width: 460px;
    border-radius: 28px;
    border: 1px solid var(--md-outline-variant);
    padding-bottom: 18px;
  }
}

.sheet-handle-row {
  display: flex;
  justify-content: center;
  padding: 10px 0 2px;

  @media (min-width: 640px) {
    display: none;
  }
}

.sheet-handle {
  width: 38px;
  height: 4px;
  border-radius: 999px;
  background: var(--md-outline-variant);
}

.wm-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px 10px;
}

.wm-title-wrap {
  min-width: 0;

  h2 {
    margin: 0;
    font-family: var(--font-display);
    font-size: 18px;
    font-weight: 700;
    color: var(--md-on-surface);
  }
}

.wm-subtitle {
  display: block;
  margin-top: 2px;
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--md-on-surface-variant);
}

.close-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
  cursor: pointer;
  flex-shrink: 0;

  :deep(svg) {
    width: 18px;
    height: 18px;
  }
}

.wm-body {
  flex: 1;
  overflow-y: auto;
  padding: 4px 18px 8px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.hero-card {
  border-radius: 22px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.hero-main {
  display: flex;
  align-items: center;
  gap: 14px;
}

.hero-temp-block {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.hero-temp {
  font-family: var(--font-display);
  font-size: 30px;
  font-weight: 800;
  line-height: 1;
  letter-spacing: -0.02em;
  font-variant-numeric: tabular-nums;
}

.hero-cond {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--md-on-surface-variant);
}

.temp-mode-switch {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 3px;
  padding: 3px;
  border-radius: 999px;
  background: var(--md-surface-container-high);
  border: 1px solid var(--md-outline-variant);
}

.temp-mode-btn {
  height: 30px;
  border: none;
  border-radius: 999px;
  background: transparent;
  color: var(--md-on-surface-variant);
  font-family: var(--font-sans);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 150ms ease, color 150ms ease;

  &.active {
    background: var(--md-primary);
    color: var(--md-on-primary);
    font-weight: 700;
  }
}

.hero-stats {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.stat-pill {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 10px;
  border-radius: 14px;
  background: var(--md-surface-container-high);

  .stat-label {
    font-size: 10.5px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.04em;
    color: var(--md-on-surface-variant);
  }

  .stat-val {
    font-size: 12.5px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    color: var(--md-on-surface);

    &.rainy {
      color: #0284c7;
      :global(html.dark) & {
        color: #7dd3fc;
      }
    }
  }
}

.wm-card {
  border-radius: 22px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  padding: 13px 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.card-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.card-title {
  font-size: 11.5px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--md-on-surface-variant);
}

.card-hint {
  font-size: 11px;
  font-weight: 500;
  color: var(--md-on-surface-variant);
  opacity: 0.8;
}

.hourly-strip {
  display: flex;
  gap: 6px;
  overflow-x: auto;
  padding-bottom: 4px;
  scrollbar-width: thin;
}

.hour-tile {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
  min-width: 56px;
  padding: 8px 6px;
  border-radius: 16px;
  border: 1px solid transparent;
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
  cursor: pointer;
  flex-shrink: 0;
  font-variant-numeric: tabular-nums;
  transition: background-color 140ms ease, border-color 140ms ease, transform 140ms var(--md-spring);

  &:active {
    transform: scale(0.95);
  }

  &.active {
    background: var(--view-active-container);
    border-color: var(--view-active);
  }

  .ht-time {
    font-size: 10.5px;
    font-weight: 700;
    color: var(--md-on-surface-variant);
    white-space: nowrap;
  }

  .ht-temp {
    font-size: 13px;
    font-weight: 800;
  }

  .ht-rain {
    font-size: 9.5px;
    font-weight: 600;
    color: #0284c7;
    opacity: 0;
    min-height: 11px;

    :global(html.dark) & {
      color: #7dd3fc;
    }

    &.visible {
      opacity: 1;
    }
  }
}

.aqi-hero {
  display: flex;
  align-items: center;
  gap: 12px;
}

.aqi-score-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 42px;
  height: 36px;
  padding: 0 10px;
  border-radius: 12px;
  color: #ffffff;
  font-size: 17px;
  font-weight: 800;
  font-variant-numeric: tabular-nums;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.25);
}

.aqi-text-col {
  display: flex;
  flex-direction: column;
  gap: 2px;

  .aqi-rating {
    font-size: 15px;
    font-weight: 700;
    color: var(--md-on-surface);
  }

  .aqi-sub {
    font-size: 12px;
    font-weight: 500;
    color: var(--md-on-surface-variant);
    font-variant-numeric: tabular-nums;
  }
}

.eea-scale-wrap {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.eea-scale-bar {
  position: relative;
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 2px;
  height: 7px;
  border-radius: 999px;
}

.eea-seg {
  height: 100%;
  &:first-child {
    border-radius: 999px 0 0 999px;
  }
  &:last-child {
    border-radius: 0 999px 999px 0;
  }
}

.eea-marker {
  position: absolute;
  top: 50%;
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: var(--md-surface-container-low);
  border: 2.5px solid var(--md-on-surface);
  transform: translate(-50%, -50%);
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.28);
}

.eea-labels {
  display: flex;
  justify-content: space-between;
  font-size: 10px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--md-on-surface-variant);
}

.aqi-bars {
  display: grid;
  grid-template-columns: repeat(24, 1fr);
  gap: 3px;
  height: 44px;
  align-items: end;
  padding-top: 4px;
}

.aqi-bar-col {
  height: 100%;
  padding: 0;
  border: none;
  background: transparent;
  display: flex;
  align-items: flex-end;
  cursor: pointer;

  .aqi-bar-fill {
    width: 100%;
    border-radius: 3px 3px 1px 1px;
    opacity: 0.55;
    transition: opacity 120ms ease, transform 120ms ease;
  }

  &.active .aqi-bar-fill,
  &:hover .aqi-bar-fill {
    opacity: 1;
    transform: scaleX(1.15);
  }
}

.aqi-bar-ticks {
  display: flex;
  justify-content: space-between;
  font-size: 10px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--md-on-surface-variant);
}

.wm-attrib {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding: 4px 0 2px;
  font-size: 11px;
  font-weight: 500;
  color: var(--md-on-surface-variant);
  text-decoration: none;

  &:hover {
    color: var(--md-on-surface);
  }
}

.wm-modal-enter-active,
.wm-modal-leave-active {
  transition: opacity 200ms var(--md-emphasized);
  .wm-surface {
    transition: transform 260ms var(--md-spring);
  }
}

.wm-modal-enter-from,
.wm-modal-leave-to {
  opacity: 0;
  .wm-surface {
    transform: translateY(36px);
  }
}
</style>
