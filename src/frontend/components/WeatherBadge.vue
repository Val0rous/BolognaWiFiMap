<script setup lang="ts">
import { computed, ref } from "vue";
import { t } from "@/i18n";
import type { ActiveWeatherSample } from "@/utils/weather";

const props = withDefaults(
  defineProps<{
    weather: ActiveWeatherSample;
    compact?: boolean;
  }>(),
  { compact: false }
);

const expanded = ref(false);

const conditionText = computed(() => t(`weather.${props.weather.labelKey}`));

const aqiLabelText = computed(() => {
  switch (props.weather.aqiLevel) {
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
      return null;
  }
});

const tooltipText = computed(() => {
  const parts = [conditionText.value, `${props.weather.tempC.toFixed(1)}°C`];
  if (props.weather.precipLabel) parts.push(props.weather.precipLabel);
  if (props.weather.aqi !== null && aqiLabelText.value) {
    parts.push(`${t("weather.aqiPrefix")} ${props.weather.aqi} (${aqiLabelText.value})`);
  }
  return `${parts.join(" · ")} (${t("weather.attribution")})`;
});

const iconToneClass = computed(() => {
  switch (props.weather.category) {
    case "clear_day":
      return "tone-sun";
    case "clear_night":
    case "partly_cloudy_night":
      return "tone-night";
    case "partly_cloudy_day":
      return "tone-partly";
    case "drizzle":
    case "rain":
      return "tone-rain";
    case "snow":
      return "tone-snow";
    case "storm":
      return "tone-storm";
    default:
      return "tone-cloud";
  }
});
</script>

<template>
  <button
    type="button"
    class="weather-pill"
    :class="[iconToneClass, { compact, expanded, 'has-aqi': weather.aqi !== null }]"
    :title="tooltipText"
    :aria-label="tooltipText"
    @click="expanded = !expanded"
  >
    <span class="weather-icon-stack" aria-hidden="true">
      <span class="weather-icon">
      <!-- Clear Day (Sun) -->
      <svg v-if="weather.category === 'clear_day'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
        <circle cx="12" cy="12" r="4" fill="currentColor" stroke="none" />
        <path d="M12 2.5v2.2M12 19.3v2.2M4.7 4.7l1.6 1.6M17.7 17.7l1.6 1.6M2.5 12h2.2M19.3 12h2.2M4.7 19.3l1.6-1.6M17.7 6.3l1.6-1.6" />
      </svg>
      <!-- Clear Night (Moon) -->
      <svg v-else-if="weather.category === 'clear_night'" viewBox="0 0 24 24" fill="currentColor">
        <path d="M19.5 14.5A7.5 7.5 0 0 1 9.5 4.5a7.5 7.5 0 1 0 10 10Z" />
      </svg>
      <!-- Partly Cloudy Day -->
      <svg v-else-if="weather.category === 'partly_cloudy_day'" viewBox="0 0 24 24" fill="none">
        <circle cx="9.5" cy="9" r="3.2" fill="#F59E0B" />
        <path d="M9.5 3.2v1.4M5 5l1 1M4 9h1.4M13.5 5l-1 1" stroke="#F59E0B" stroke-width="1.6" stroke-linecap="round" />
        <path d="M8.5 18.5h8.2a3.3 3.3 0 0 0 .3-6.6 4.5 4.5 0 0 0-8.6-1 3.4 3.4 0 0 0 .1 7.6Z" fill="currentColor" />
      </svg>
      <!-- Partly Cloudy Night -->
      <svg v-else-if="weather.category === 'partly_cloudy_night'" viewBox="0 0 24 24" fill="none">
        <path d="M13 5.2a4.3 4.3 0 0 1-4.8 4.8 4.3 4.3 0 1 0 4.8-4.8Z" fill="#818CF8" />
        <path d="M8.5 18.5h8.2a3.3 3.3 0 0 0 .3-6.6 4.5 4.5 0 0 0-8.6-1 3.4 3.4 0 0 0 .1 7.6Z" fill="currentColor" />
      </svg>
      <!-- Fog -->
      <svg v-else-if="weather.category === 'fog'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
        <path d="M4 9h16M3 13h14M6 17h15" />
      </svg>
      <!-- Drizzle -->
      <svg v-else-if="weather.category === 'drizzle'" viewBox="0 0 24 24" fill="none">
        <path d="M7 14.5h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14.5Z" fill="currentColor" opacity="0.88" />
        <path d="M9 17.5l-.6 1.5M12.5 17.5l-.6 1.5M16 17.5l-.6 1.5" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" />
      </svg>
      <!-- Rain -->
      <svg v-else-if="weather.category === 'rain'" viewBox="0 0 24 24" fill="none">
        <path d="M7 14h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14Z" fill="currentColor" opacity="0.88" />
        <path d="M8.5 16.5l-1 3.2M12.3 16.5l-1 3.2M16.1 16.5l-1 3.2" stroke="currentColor" stroke-width="2" stroke-linecap="round" />
      </svg>
      <!-- Snow -->
      <svg v-else-if="weather.category === 'snow'" viewBox="0 0 24 24" fill="none">
        <path d="M7 14h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14Z" fill="currentColor" opacity="0.86" />
        <circle cx="8.8" cy="17.8" r="1.3" fill="currentColor" />
        <circle cx="12.4" cy="19.2" r="1.3" fill="currentColor" />
        <circle cx="15.8" cy="17.8" r="1.3" fill="currentColor" />
      </svg>
      <!-- Storm -->
      <svg v-else-if="weather.category === 'storm'" viewBox="0 0 24 24" fill="none">
        <path d="M7 14h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14Z" fill="currentColor" opacity="0.88" />
        <path d="M13 14.2 10.2 18h2.4l-1 3.2 4-4.6h-2.3l.9-2.4Z" fill="#F59E0B" />
      </svg>
      <!-- Cloudy / Overcast -->
      <svg v-else viewBox="0 0 24 24" fill="currentColor">
        <path d="M6.8 18h10.4a3.8 3.8 0 0 0 .5-7.6A5.4 5.4 0 0 0 7.2 9.1 4 4 0 0 0 6.8 18Z" />
      </svg>
      </span>
      <span
        v-if="weather.aqiColorHex"
        class="aqi-dot"
        :style="{ backgroundColor: weather.aqiColorHex }"
      />
    </span>

    <span class="weather-temp">{{ weather.tempLabel }}</span>

    <span v-if="expanded" class="weather-cond">{{ conditionText }}</span>

    <span v-if="weather.precipLabel" class="weather-precip">{{ weather.precipLabel }}</span>

    <span v-if="expanded && weather.aqi !== null && aqiLabelText" class="weather-aqi">
      <span
        class="aqi-inline-dot"
        :style="{ backgroundColor: weather.aqiColorHex ?? undefined }"
      />
      <span>{{ t("weather.aqiPrefix") }} {{ weather.aqi }} {{ aqiLabelText }}</span>
    </span>
  </button>
</template>

<style lang="scss" scoped>
.weather-pill {
  pointer-events: auto;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 10px 0 8px;
  border-radius: var(--md-shape-pill);
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container-low);
  backdrop-filter: blur(20px) saturate(1.45);
  -webkit-backdrop-filter: blur(20px) saturate(1.45);
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  font-size: 12px;
  font-weight: 600;
  line-height: 1;
  font-variant-numeric: tabular-nums;
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 160ms ease, transform 140ms var(--md-spring), border-color 160ms ease;

  &:hover {
    background: var(--md-surface-container);
  }

  &:active {
    transform: scale(0.96);
  }

  &.compact {
    height: 22px;
    padding: 0 7px 0 6px;
    font-size: 11px;
    box-shadow: none;
    background: var(--md-surface-container-high);
    backdrop-filter: none;
    -webkit-backdrop-filter: none;
  }

  .weather-icon-stack {
    display: inline-flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 1.5px;
    flex-shrink: 0;
  }

  .weather-icon {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 15px;
    height: 15px;
    flex-shrink: 0;

    svg {
      width: 15px;
      height: 15px;
    }
  }

  &.has-aqi .weather-icon {
    width: 13.5px;
    height: 13.5px;

    svg {
      width: 13.5px;
      height: 13.5px;
    }
  }

  .aqi-dot {
    width: 4.5px;
    height: 4.5px;
    border-radius: 50%;
    flex-shrink: 0;
  }

  &.compact .weather-icon {
    width: 13px;
    height: 13px;
    svg {
      width: 13px;
      height: 13px;
    }
  }

  &.compact.has-aqi .weather-icon {
    width: 11.5px;
    height: 11.5px;
    svg {
      width: 11.5px;
      height: 11.5px;
    }
  }

  &.compact .aqi-dot {
    width: 3.5px;
    height: 3.5px;
  }

  &.tone-sun .weather-icon {
    color: #d97706;
    :global(html.dark) & {
      color: #fbbf24;
    }
  }

  &.tone-night .weather-icon {
    color: #4f46e5;
    :global(html.dark) & {
      color: #a5b4fc;
    }
  }

  &.tone-partly .weather-icon,
  &.tone-cloud .weather-icon {
    color: #64748b;
    :global(html.dark) & {
      color: #cbd5e1;
    }
  }

  &.tone-rain .weather-icon {
    color: #0284c7;
    :global(html.dark) & {
      color: #38bdf8;
    }
  }

  &.tone-snow .weather-icon {
    color: #0ea5e9;
    :global(html.dark) & {
      color: #bae6fd;
    }
  }

  &.tone-storm .weather-icon {
    color: #6366f1;
    :global(html.dark) & {
      color: #a5b4fc;
    }
  }

  .weather-temp {
    font-weight: 700;
    letter-spacing: -0.01em;
  }

  .weather-cond {
    color: var(--md-on-surface-variant);
    font-weight: 500;
    padding-left: 3px;
    border-left: 1px solid var(--md-outline-variant);
  }

  .weather-precip {
    color: #0284c7;
    font-weight: 600;
    padding-left: 3px;
    border-left: 1px solid var(--md-outline-variant);

    :global(html.dark) & {
      color: #7dd3fc;
    }
  }

  .weather-aqi {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    color: var(--md-on-surface-variant);
    font-weight: 600;
    padding-left: 4px;
    border-left: 1px solid var(--md-outline-variant);
  }

  .aqi-inline-dot {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    flex-shrink: 0;
  }
}
</style>
