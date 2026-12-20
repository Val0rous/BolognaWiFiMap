<script setup lang="ts">
import { computed } from "vue";
import View, { type ViewType } from "@/utils/views";
import { cycleThemeMode, isDark, themeMode } from "@/utils/theme";
import { t } from "@/i18n";

const props = defineProps<{
  view: ViewType;
}>();

const emit = defineEmits<{
  "open-settings": [];
}>();

const lightLogo = new URL("@/assets/opendata.png", import.meta.url).href;
const darkLogo = new URL("@/assets/opendata_bw.png", import.meta.url).href;
const currentLogo = computed(() => (isDark.value ? darkLogo : lightLogo));

const accentColorVar = computed(() => {
  switch (props.view) {
    case View.Crowding:
      return "var(--view-crowding)";
    case View.Attendance:
      return "var(--view-attendance)";
    case View.Movements:
      return "var(--view-movements)";
    case View.Medians:
      return "var(--view-medians)";
    default:
      return "var(--view-areas)";
  }
});

const themeTitle = computed(() => {
  if (themeMode.value === "light") return t("theme.light");
  if (themeMode.value === "dark") return t("theme.dark");
  return t("theme.system");
});
</script>

<template>
  <header class="m3e-topbar">
    <div class="topbar-brand">
      <span
        class="brand-dot"
        :style="{
          backgroundColor: accentColorVar,
          boxShadow: `0 0 0 4px color-mix(in srgb, ${accentColorVar} 22%, transparent)`,
        }"
      />
      <span class="brand-title">{{ t("app.title") }}</span>
    </div>

    <div class="topbar-actions">
      <button
        class="theme-btn"
        :title="t('settings.open')"
        :aria-label="t('settings.open')"
        @click="emit('open-settings')"
      >
        <svg width="19" height="19" viewBox="0 -960 960 960" fill="currentColor">
          <path
            d="m370-80-16-128q-13-5-24.5-12T307-235l-119 50L78-375l103-78q-1-7-1-13.5v-27q0-6.5 1-13.5L78-585l110-190 119 50q11-8 23-15t24-12l16-128h220l16 128q13 5 24.5 12t22.5 15l119-50 110 190-103 78q1 7 1 13.5v27q0 6.5-2 13.5l103 78-110 190-118-50q-11 8-23 15t-24 12L590-80H370Zm70-80h79l14-106q31-8 57.5-23.5T639-327l99 41 39-68-86-65q5-14 7-29.5t2-31.5q0-16-2-31.5t-7-29.5l86-65-39-68-99 42q-22-23-48.5-38.5T533-694l-13-106h-79l-14 106q-31 8-57.5 23.5T321-633l-99-41-39 68 86 64q-5 15-7 30t-2 32q0 16 2 31t7 30l-86 65 39 68 99-42q22 23 48.5 38.5T427-266l13 106Zm42-180q58 0 99-41t41-99q0-58-41-99t-99-41q-59 0-99.5 41T342-480q0 58 40.5 99t99.5 41Zm-2-140Z"
          />
        </svg>
      </button>

      <button
        class="theme-btn"
        :title="themeTitle"
        :aria-label="themeTitle"
        @click="cycleThemeMode"
      >
        <!-- Sun (Light) -->
        <svg
          v-if="themeMode === 'light'"
          width="19"
          height="19"
          viewBox="0 -960 960 960"
          fill="currentColor"
        >
          <path
            d="M480-360q50 0 85-35t35-85q0-50-35-85t-85-35q-50 0-85 35t-35 85q0 50 35 85t85 35Zm0 80q-83 0-141.5-58.5T280-480q0-83 58.5-141.5T480-680q83 0 141.5 58.5T680-480q0 83-58.5 141.5T480-280ZM200-440H40v-80h160v80Zm720 0H760v-80h160v80ZM440-760v-160h80v160h-80Zm0 720v-160h80v160h-80ZM256-650l-101-97 57-59 96 100-52 56Zm492 496-97-101 53-55 101 97-57 59Zm-98-550 97-101 59 57-100 96-56-52ZM154-212l101-97 55 53-97 101-59-57Z"
          />
        </svg>
        <!-- Moon (Dark) -->
        <svg
          v-else-if="themeMode === 'dark'"
          width="19"
          height="19"
          viewBox="0 -960 960 960"
          fill="currentColor"
        >
          <path
            d="M480-120q-150 0-255-105T120-480q0-150 105-255t255-105q14 0 27.5 1t26.5 3q-41 29-65.5 75.5T444-660q0 90 63 153t153 63q55 0 101-24.5t75-65.5q2 13 3 26.5t1 27.5q0 150-105 255T480-120Z"
          />
        </svg>
        <!-- Contrast / Auto (System) -->
        <svg
          v-else
          width="19"
          height="19"
          viewBox="0 -960 960 960"
          fill="currentColor"
        >
          <path
            d="M480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm40-83q119-15 199.5-104.5T800-480q0-123-80.5-212.5T520-797v634Z"
          />
        </svg>
      </button>

      <a
        class="opendata-logo"
        href="https://opendata.comune.bologna.it"
        target="_blank"
        rel="noopener noreferrer"
        :title="t('app.openDataAlt')"
      >
        <img :src="currentLogo" :alt="t('app.openDataAlt')" />
      </a>
    </div>
  </header>
</template>
