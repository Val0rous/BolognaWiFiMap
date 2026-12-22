<script setup lang="ts">
import { computed } from "vue";
import type { WeatherCategory } from "@/utils/weather";

const props = withDefaults(
  defineProps<{
    category: WeatherCategory;
    size?: number;
  }>(),
  { size: 15 }
);

const toneClass = computed(() => {
  switch (props.category) {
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
  <span
    class="w-icon"
    :class="toneClass"
    :style="{ width: `${size}px`, height: `${size}px` }"
    aria-hidden="true"
  >
    <svg v-if="category === 'clear_day'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
      <circle cx="12" cy="12" r="4" fill="currentColor" stroke="none" />
      <path d="M12 2.5v2.2M12 19.3v2.2M4.7 4.7l1.6 1.6M17.7 17.7l1.6 1.6M2.5 12h2.2M19.3 12h2.2M4.7 19.3l1.6-1.6M17.7 6.3l1.6-1.6" />
    </svg>
    <svg v-else-if="category === 'clear_night'" viewBox="0 0 24 24" fill="currentColor">
      <path d="M19.5 14.5A7.5 7.5 0 0 1 9.5 4.5a7.5 7.5 0 1 0 10 10Z" />
    </svg>
    <svg v-else-if="category === 'partly_cloudy_day'" viewBox="0 0 24 24" fill="none">
      <circle cx="9.5" cy="9" r="3.2" fill="#F59E0B" />
      <path d="M9.5 3.2v1.4M5 5l1 1M4 9h1.4M13.5 5l-1 1" stroke="#F59E0B" stroke-width="1.6" stroke-linecap="round" />
      <path d="M8.5 18.5h8.2a3.3 3.3 0 0 0 .3-6.6 4.5 4.5 0 0 0-8.6-1 3.4 3.4 0 0 0 .1 7.6Z" fill="currentColor" />
    </svg>
    <svg v-else-if="category === 'partly_cloudy_night'" viewBox="0 0 24 24" fill="none">
      <path d="M13 5.2a4.3 4.3 0 0 1-4.8 4.8 4.3 4.3 0 1 0 4.8-4.8Z" fill="#818CF8" />
      <path d="M8.5 18.5h8.2a3.3 3.3 0 0 0 .3-6.6 4.5 4.5 0 0 0-8.6-1 3.4 3.4 0 0 0 .1 7.6Z" fill="currentColor" />
    </svg>
    <svg v-else-if="category === 'fog'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
      <path d="M4 9h16M3 13h14M6 17h15" />
    </svg>
    <svg v-else-if="category === 'drizzle'" viewBox="0 0 24 24" fill="none">
      <path d="M7 14.5h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14.5Z" fill="currentColor" opacity="0.88" />
      <path d="M9 17.5l-.6 1.5M12.5 17.5l-.6 1.5M16 17.5l-.6 1.5" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" />
    </svg>
    <svg v-else-if="category === 'rain'" viewBox="0 0 24 24" fill="none">
      <path d="M7 14h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14Z" fill="currentColor" opacity="0.88" />
      <path d="M8.5 16.5l-1 3.2M12.3 16.5l-1 3.2M16.1 16.5l-1 3.2" stroke="currentColor" stroke-width="2" stroke-linecap="round" />
    </svg>
    <svg v-else-if="category === 'snow'" viewBox="0 0 24 24" fill="none">
      <path d="M7 14h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14Z" fill="currentColor" opacity="0.86" />
      <circle cx="8.8" cy="17.8" r="1.3" fill="currentColor" />
      <circle cx="12.4" cy="19.2" r="1.3" fill="currentColor" />
      <circle cx="15.8" cy="17.8" r="1.3" fill="currentColor" />
    </svg>
    <svg v-else-if="category === 'storm'" viewBox="0 0 24 24" fill="none">
      <path d="M7 14h10a3.5 3.5 0 0 0 .4-7 5 5 0 0 0-9.6-1.2A3.6 3.6 0 0 0 7 14Z" fill="currentColor" opacity="0.88" />
      <path d="M13 14.2 10.2 18h2.4l-1 3.2 4-4.6h-2.3l.9-2.4Z" fill="#F59E0B" />
    </svg>
    <svg v-else viewBox="0 0 24 24" fill="currentColor">
      <path d="M6.8 18h10.4a3.8 3.8 0 0 0 .5-7.6A5.4 5.4 0 0 0 7.2 9.1 4 4 0 0 0 6.8 18Z" />
    </svg>
  </span>
</template>

<style lang="scss" scoped>
.w-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;

  svg {
    width: 100%;
    height: 100%;
  }

  &.tone-sun {
    color: #d97706;
    :global(html.dark) & {
      color: #fbbf24;
    }
  }

  &.tone-night {
    color: #4f46e5;
    :global(html.dark) & {
      color: #a5b4fc;
    }
  }

  &.tone-partly,
  &.tone-cloud {
    color: #64748b;
    :global(html.dark) & {
      color: #cbd5e1;
    }
  }

  &.tone-rain {
    color: #0284c7;
    :global(html.dark) & {
      color: #38bdf8;
    }
  }

  &.tone-snow {
    color: #0ea5e9;
    :global(html.dark) & {
      color: #bae6fd;
    }
  }

  &.tone-storm {
    color: #6366f1;
    :global(html.dark) & {
      color: #a5b4fc;
    }
  }
}
</style>
