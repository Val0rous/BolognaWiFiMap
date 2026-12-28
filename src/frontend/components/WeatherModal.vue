<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";
import IconClose from "@/components/icons/IconClose.vue";
import WeatherIcon from "./WeatherIcon.vue";
import { intlLocale, t, type TranslationKey } from "@/i18n";
import { settings } from "@/utils/settings";
import { formatClockTimeAmPm, formatHourAmPm, formatHourClockAmPm } from "@/utils/utils";
import { useSwipeDismiss } from "@/utils/useSwipeDismiss";
import type { AqiLevel, DailyWeatherDetail, WeatherAlert, WeatherAlertKind, WeatherAlertSeverity } from "@/utils/weather";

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

function alertSeverityLabel(severity: WeatherAlertSeverity): string {
  switch (severity) {
    case "extreme":
      return t("weather.alertExtreme");
    case "severe":
      return t("weather.alertSevere");
    default:
      return t("weather.alertModerate");
  }
}

const ALERT_TITLE_KEYS: Record<WeatherAlertKind, TranslationKey> = {
  heat: "weather.alertHeat",
  rain: "weather.alertRain",
  storm: "weather.alertStorm",
  wind: "weather.alertWind",
  cold: "weather.alertCold",
  snow: "weather.alertSnow",
  aqi: "weather.alertAqi",
};

/** Official Google Material Symbols (`0 -960 960 960`) icon paths per weather advisory kind */
const ALERT_ICON_PATHS: Record<WeatherAlertKind, string> = {
  // device_thermostat
  heat: "M480-120q-83 0-141.5-58.5T280-320q0-48 21-89.5t59-70.5v-240q0-50 35-85t85-35q50 0 85 35t35 85v240q38 29 59 70.5t21 89.5q0 83-58.5 141.5T480-120Zm-40-440h80v-40h-40v-40h40v-80q0-17-11.5-28.5T480-760q-17 0-28.5 11.5T440-720v160Z",
  // water_drop
  rain: "M480-80q-137 0-228.5-94T160-408q0-100 79.5-217.5T480-880q161 137 240.5 254.5T800-408q0 140-91.5 234T480-80Z",
  // thunderstorm
  storm: "M240-360q-83 0-141.5-58.5T40-560q0-75 49-131t122-67q31-67 93-104.5T440-900q99 0 171.5 64T696-676q67 6 115.5 55T860-500q0 58-41 99t-99 41H240Zm188 320 40-140h-96l92-140h108l-56 100h96L428-40Z",
  // air
  wind: "M460-160q-50 0-85-35t-35-85h80q0 17 11.5 28.5T460-240q17 0 28.5-11.5T500-280q0-17-11.5-28.5T460-320H80v-80h380q50 0 85 35t35 85q0 50-35 85t-85 35ZM80-560v-80h540q26 0 43-17t17-43q0-26-17-43t-43-17q-26 0-43 17t-17 43h-80q0-59 40.5-99.5T620-840q59 0 99.5 40.5T760-700q0 59-40.5 99.5T620-560H80Zm660 320v-80q26 0 43-17t17-43q0-26-17-43t-43-17H80v-80h660q59 0 99.5 40.5T880-380q0 59-40.5 99.5T740-240Z",
  // severe_cold
  cold: "M440-80v-166L310-118l-56-56 186-186v-80h-80L174-254l-56-56 128-130H80v-80h166L118-650l56-56 186 186h80v-80L254-786l56-56 130 128v-166h80v166l130-128 56 56-186 186v80h80v80h-80v80l186 186-56 56-130-128v166h-80Zm320-440v-280h80v280h-80Zm0 120v-80h80v80h-80Z",
  // ac_unit
  snow: "M440-80v-166L310-118l-56-56 186-186v-80h-80L174-254l-56-56 128-130H80v-80h166L118-650l56-56 186 186h80v-80L254-786l56-56 130 128v-166h80v166l130-128 56 56-186 186v80h80l186-186 56 56-128 130h166v80H714l128 130-56 56-186-186h-80v80l186 186-56 56-130-128v166h-80Z",
  // masks
  aqi: "M240-200q-75 0-127.5-46.5T60-360v-160q0-50 35-85t85-35h60v-80q0-33 23.5-56.5T320-800h320q33 0 56.5 23.5T720-720v80h60q50 0 85 35t35 85v160q0 67-52.5 113.5T720-200H240Zm0-80v-280h-60q-17 0-28.5 11.5T140-520v160q0 33 27 56.5T240-280Zm480 0q46 0 73-23.5t27-56.5v-160q0-17-11.5-28.5T780-560h-60v280Zm-320-120h160v-80H400v80Zm0-160h160v-80H400v80Z",
};

function alertTitle(alert: WeatherAlert): string {
  return t(ALERT_TITLE_KEYS[alert.kind]);
}

function alertSubtitle(alert: WeatherAlert): string {
  const roundDeg = (v: number): string => {
    const r = Math.round(v);
    return `${Object.is(r, -0) ? 0 : r}°C`;
  };
  switch (alert.kind) {
    case "heat":
    case "cold": {
      const base = roundDeg(alert.actualTempC);
      return alert.feelsLikeC !== null
        ? `${base} · ${t("weather.feelsLike")} ${roundDeg(alert.feelsLikeC)}`
        : base;
    }
    case "rain": {
      const parts: string[] = [];
      if (alert.precipMm >= 0.5) parts.push(`${alert.precipMm.toFixed(1)} mm/h`);
      if (alert.dayPrecipMm >= 0.5) {
        parts.push(`${t("weather.dayTotal")} ${alert.dayPrecipMm.toFixed(1)} mm`);
      }
      return parts.join(" · ");
    }
    case "storm": {
      const parts: string[] = [];
      if (alert.precipMm >= 0.5) parts.push(`${alert.precipMm.toFixed(1)} mm/h`);
      if (alert.windSpeedKmh !== null && alert.windSpeedKmh >= 15) {
        parts.push(`${t("weather.wind")} ${alert.windSpeedKmh} km/h`);
      }
      return parts.length > 0 ? parts.join(" · ") : t("weather.storm");
    }
    case "snow": {
      const parts: string[] = [];
      if (alert.precipMm >= 0.2) parts.push(`${alert.precipMm.toFixed(1)} mm/h`);
      if (alert.dayPrecipMm >= 0.5) {
        parts.push(`${t("weather.dayTotal")} ${alert.dayPrecipMm.toFixed(1)} mm`);
      }
      return parts.length > 0 ? parts.join(" · ") : roundDeg(alert.actualTempC);
    }
    case "wind":
      return `${t("weather.wind")} ${alert.windSpeedKmh ?? 0} km/h`;
    case "aqi": {
      const rating = aqiRatingLabel(alert.aqiLevel);
      return rating
        ? `${t("weather.aqiPrefix")} ${alert.aqi ?? 0} · ${rating}`
        : `${t("weather.aqiPrefix")} ${alert.aqi ?? 0}`;
    }
  }
}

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
            <!-- Derived severe-weather alert banners (yellow/orange moderate, red severe, purple extreme) -->
            <div v-if="detail.alerts.length > 0" class="wm-alerts">
              <div
                v-for="alert in detail.alerts"
                :key="alert.kind"
                class="wm-alert-banner"
                :class="`sev-${alert.severity}`"
                role="status"
              >
                <span class="alert-icon-wrap" aria-hidden="true">
                  <svg width="17" height="17" viewBox="0 -960 960 960" fill="currentColor" fill-rule="evenodd">
                    <path :d="ALERT_ICON_PATHS[alert.kind]" />
                  </svg>
                </span>
                <div class="alert-text">
                  <div class="alert-head-row">
                    <strong class="alert-title">{{ alertTitle(alert) }}</strong>
                    <span class="alert-level-chip">{{ alertSeverityLabel(alert.severity) }}</span>
                  </div>
                  <span class="alert-desc">{{ alertSubtitle(alert) }}</span>
                </div>
              </div>
            </div>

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
                <button
                  v-if="detail.hasFeelsLike"
                  type="button"
                  role="switch"
                  :aria-checked="settings.useFeelsLikeTemp"
                  :aria-label="t('weather.switchTempMode')"
                  :title="t('weather.switchTempMode')"
                  class="temp-mode-pill"
                  :class="{ active: settings.useFeelsLikeTemp }"
                  @click="settings.useFeelsLikeTemp = !settings.useFeelsLikeTemp"
                >
                  <svg width="14" height="14" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M280-160 80-360l200-200 56 57-103 103h287v80H233l103 103-56 57Zm400-240-56-57 103-103H440v-80h287L624-743l56-57 200 200-200 200Z"/>
                  </svg>
                  <span>{{ settings.useFeelsLikeTemp ? t("weather.feelsLike") : t("weather.actualTemp") }}</span>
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

.wm-alerts {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.wm-alert-banner {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 10px 13px;
  border-radius: 18px;
  border: 1px solid transparent;

  &.sev-moderate {
    background: linear-gradient(135deg, #fef3c7 0%, #ffedd5 100%);
    border-color: rgba(217, 119, 6, 0.36);
    color: #92400e;

    .alert-icon-wrap {
      background: #d97706;
      color: #ffffff;
    }

    .alert-level-chip {
      background: rgba(217, 119, 6, 0.16);
      color: #92400e;
    }

    .alert-desc {
      color: #78350f;
    }

    :global(html.dark) & {
      background: linear-gradient(135deg, rgba(245, 158, 11, 0.24) 0%, rgba(234, 88, 12, 0.22) 100%);
      border-color: rgba(251, 191, 36, 0.45);
      color: #fde68a;

      .alert-icon-wrap {
        background: #f59e0b;
        color: #1c1917;
      }

      .alert-level-chip {
        background: rgba(251, 191, 36, 0.2);
        color: #fde68a;
      }

      .alert-desc {
        color: #fcd34d;
      }
    }
  }

  &.sev-severe {
    background: #fee2e2;
    border-color: rgba(220, 38, 38, 0.38);
    color: #991b1b;

    .alert-icon-wrap {
      background: #dc2626;
      color: #ffffff;
    }

    .alert-level-chip {
      background: rgba(220, 38, 38, 0.15);
      color: #991b1b;
    }

    .alert-desc {
      color: #7f1d1d;
    }

    :global(html.dark) & {
      background: rgba(239, 68, 68, 0.22);
      border-color: rgba(248, 113, 113, 0.48);
      color: #fecaca;

      .alert-icon-wrap {
        background: #ef4444;
        color: #ffffff;
      }

      .alert-level-chip {
        background: rgba(248, 113, 113, 0.22);
        color: #fecaca;
      }

      .alert-desc {
        color: #fca5a5;
      }
    }
  }

  &.sev-extreme {
    background: #f3e8ff;
    border-color: rgba(147, 51, 234, 0.4);
    color: #581c87;

    .alert-icon-wrap {
      background: #7e22ce;
      color: #ffffff;
    }

    .alert-level-chip {
      background: rgba(126, 34, 206, 0.16);
      color: #581c87;
    }

    .alert-desc {
      color: #6b21a8;
    }

    :global(html.dark) & {
      background: rgba(168, 85, 247, 0.24);
      border-color: rgba(192, 132, 252, 0.5);
      color: #e9d5ff;

      .alert-icon-wrap {
        background: #9333ea;
        color: #ffffff;
      }

      .alert-level-chip {
        background: rgba(192, 132, 252, 0.24);
        color: #e9d5ff;
      }

      .alert-desc {
        color: #d8b4fe;
      }
    }
  }
}

.alert-icon-wrap {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.alert-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.alert-head-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.alert-title {
  font-size: 13px;
  font-weight: 800;
  line-height: 1.2;
}

.alert-level-chip {
  font-size: 10px;
  font-weight: 800;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  padding: 2px 7px;
  border-radius: 999px;
  flex-shrink: 0;
}

.alert-desc {
  font-size: 12px;
  font-weight: 600;
  line-height: 1.25;
  font-variant-numeric: tabular-nums;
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
  gap: 12px;
}

.hero-temp-block {
  flex: 1;
  min-width: 0;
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
  font-size: 13px;
  font-weight: 600;
  color: var(--md-on-surface-variant);
}

.temp-mode-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 32px;
  padding: 0 11px;
  border-radius: 999px;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
  font-family: var(--font-sans);
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
  flex-shrink: 0;
  cursor: pointer;
  transition: background-color 150ms ease, border-color 150ms ease, color 150ms ease, transform 120ms ease;

  &:hover {
    border-color: var(--md-outline);
  }

  &:active {
    transform: scale(0.96);
  }

  &.active {
    background: var(--md-primary);
    border-color: var(--md-primary);
    color: var(--md-on-primary);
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
