<script setup lang="ts">
import { computed } from "vue";
import View, { type ViewType } from "@/utils/views";
import { isDark } from "@/utils/theme";
import { t } from "@/i18n";

const props = defineProps<{
  view: ViewType;
}>();

const emit = defineEmits<{
  "open-guide": [];
  "open-settings": [];
  "open-opendata": [];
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
</script>

<template>
  <header class="m3e-topbar">
    <button
      class="topbar-brand"
      :title="t('guide.openBtn')"
      :aria-label="t('guide.openBtn')"
      @click="emit('open-guide')"
    >
      <span
        class="brand-dot"
        :style="{
          backgroundColor: accentColorVar,
          boxShadow: `0 0 0 4px color-mix(in srgb, ${accentColorVar} 22%, transparent)`,
        }"
      />
      <span class="brand-title">{{ t("app.title") }}</span>
    </button>

    <div class="topbar-actions">
      <!-- Settings modal trigger -->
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

      <!-- Open Data Bologna info modal trigger -->
      <button
        class="opendata-logo"
        :title="t('openData.aboutBtn')"
        :aria-label="t('openData.aboutBtn')"
        @click="emit('open-opendata')"
      >
        <img :src="currentLogo" :alt="t('app.openDataAlt')" />
      </button>
    </div>
  </header>
</template>
