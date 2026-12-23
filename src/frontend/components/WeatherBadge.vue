<script setup lang="ts">
import { computed } from "vue";
import { t } from "@/i18n";
import WeatherIcon from "./WeatherIcon.vue";
import type { ActiveWeatherSample } from "@/utils/weather";

const props = withDefaults(
  defineProps<{
    weather: ActiveWeatherSample;
    compact?: boolean;
  }>(),
  { compact: false }
);

const emit = defineEmits<{
  open: [];
}>();

const ariaText = computed(() => {
  const parts = [t(`weather.${props.weather.labelKey}`), props.weather.tempLabel];
  if (props.weather.aqi !== null) parts.push(`${t("weather.aqiPrefix")} ${props.weather.aqi}`);
  return `${parts.join(" · ")} · ${t("weather.modalTitle")}`;
});
</script>

<template>
  <button
    type="button"
    class="weather-chip"
    :class="{ compact, 'has-aqi': weather.aqi !== null }"
    :title="ariaText"
    :aria-label="ariaText"
    @click="emit('open')"
  >
    <span class="chip-row">
      <span class="chip-lead">
        <WeatherIcon :category="weather.category" :size="compact ? 13 : 15" />
      </span>
      <span class="chip-temp">{{ weather.tempLabel }}</span>
    </span>

    <span v-if="weather.aqi !== null && weather.aqiColorHex" class="chip-row aqi-row">
      <span class="chip-lead">
        <span class="aqi-dot" :style="{ backgroundColor: weather.aqiColorHex }" />
      </span>
      <span class="chip-aqi">{{ t("weather.aqiPrefix") }} {{ weather.aqi }}</span>
    </span>
  </button>
</template>

<style lang="scss" scoped>
.weather-chip {
  pointer-events: auto;
  display: inline-flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  gap: 2px;
  padding: 5px 9px 5px 8px;
  border-radius: 14px;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container-low);
  backdrop-filter: blur(20px) saturate(1.45);
  -webkit-backdrop-filter: blur(20px) saturate(1.45);
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  font-variant-numeric: tabular-nums;
  line-height: 1;
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
  transition: background-color 150ms ease, transform 140ms var(--md-spring);

  &:not(.has-aqi) {
    border-radius: var(--md-shape-pill);
    padding: 6px 10px 6px 8px;
  }

  &:hover {
    background: var(--md-surface-container);
  }

  &:active {
    transform: scale(0.96);
  }

  &.compact {
    flex-direction: row;
    align-items: center;
    gap: 8px;
    padding: 4px 9px 4px 8px;
    border-radius: var(--md-shape-pill);
    box-shadow: none;
    background: var(--md-surface-container-high);
    backdrop-filter: none;
    -webkit-backdrop-filter: none;

    &:not(.has-aqi) {
      border-radius: var(--md-shape-pill);
      padding: 4px 9px 4px 8px;
    }

    .chip-row {
      gap: 4px;
    }

    .aqi-row .chip-lead {
      width: auto;
      height: auto;
    }
  }

  .chip-row {
    display: inline-flex;
    align-items: center;
    gap: 5px;
  }

  .chip-lead {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 15px;
    height: 15px;
    flex-shrink: 0;
  }

  &.compact .chip-lead {
    width: 13px;
    height: 13px;
  }

  .chip-temp {
    font-size: 12px;
    font-weight: 700;
    letter-spacing: -0.01em;
    color: var(--md-on-surface);
  }

  &.compact .chip-temp {
    font-size: 11px;
  }

  .aqi-dot {
    width: 7px;
    height: 7px;
    border-radius: 50%;
    flex-shrink: 0;
  }

  &.compact .aqi-dot {
    width: 6px;
    height: 6px;
  }

  .chip-aqi {
    font-size: 11px;
    font-weight: 600;
    color: var(--md-on-surface-variant);
  }

  &.compact .chip-aqi {
    font-size: 10.5px;
  }
}
</style>
