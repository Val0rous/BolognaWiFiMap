<script setup lang="ts">
import { computed } from "vue";
import BrandMark from "@/components/BrandMark.vue";
import View, { type ViewType } from "@/utils/views";
import { isDark } from "@/utils/theme";
import { canShowInstallButton, triggerInstallAction } from "@/utils/pwa";
import { t } from "@/i18n";

const props = withDefaults(
  defineProps<{
    view: ViewType;
    loading?: boolean;
  }>(),
  { loading: false }
);

const emit = defineEmits<{
  "open-guide": [];
  "open-search": [];
  "open-settings": [];
  "open-opendata": [];
  share: [];
}>();

const lightLogo = new URL("@/assets/opendata.png", import.meta.url).href;
const darkLogo = new URL("@/assets/opendata_bw.png", import.meta.url).href;
const currentLogo = computed(() => (isDark.value ? darkLogo : lightLogo));

const headerTitle = computed(() => {
  switch (props.view) {
    case View.Crowding:
      return t("views.crowding");
    case View.Attendance:
      return t("views.attendance");
    case View.Movements:
      return t("views.movementsTitle");
    case View.Medians:
      return t("views.medians");
    default:
      return t("app.title");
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
      <BrandMark :size="26" />
      <span class="brand-title">{{ headerTitle }}</span>
    </button>

    <div class="topbar-actions">
      <!-- Zone search & busiest spots trigger -->
      <button
        class="theme-btn"
        :title="t('search.openTooltip')"
        :aria-label="t('search.openTooltip')"
        @click="emit('open-search')"
      >
        <svg width="19" height="19" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
          <path
            d="M784-120 532-372q-30 24-69 38t-83 14q-109 0-184.5-75.5T120-580q0-109 75.5-184.5T380-840q109 0 184.5 75.5T640-580q0 44-14 83t-38 69l252 252-56 56ZM380-400q75 0 127.5-52.5T560-580q0-75-52.5-127.5T380-760q-75 0-127.5 52.5T200-580q0 75 52.5 127.5T380-400Z"
          />
        </svg>
      </button>

      <!-- Persistent mild-nudge PWA install / download trigger (hidden once installed) -->
      <button
        v-if="canShowInstallButton"
        class="install-topbar-btn"
        :title="t('pwa.installTitle')"
        :aria-label="t('pwa.installTitle')"
        @click="triggerInstallAction"
      >
        <svg width="18" height="18" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
          <path
            d="M480-320 280-520l56-58 104 104v-326h80v326l104-104 56 58-200 200ZM240-160q-33 0-56.5-23.5T160-240v-120h80v120h480v-120h80v120q0 33-23.5 56.5T720-160H240Z"
          />
        </svg>
        <span class="install-label">{{ t("pwa.installBtn") }}</span>
      </button>

      <!-- Desktop-only Share button between Install and Settings -->
      <button
        class="share-topbar-btn"
        :title="t('share.mapTooltip')"
        :aria-label="t('share.mapTooltip')"
        @click="emit('share')"
      >
        <svg width="18" height="18" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
          <path
            d="M720-80q-50 0-85-35t-35-85q0-7 1-14.5t3-13.5L322-392q-17 15-38 23.5t-44 8.5q-50 0-85-35t-35-85q0-50 35-85t85-35q23 0 44 8.5t38 23.5l282-164q-2-6-3-13.5t-1-14.5q0-50 35-85t85-35q50 0 85 35t35 85q0 50-35 85t-85 35q-23 0-44-8.5T638-672L356-508q2 6 3 13.5t1 14.5q0 7-1 14.5t-3 13.5l282 164q17-15 38-23.5t44-8.5q50 0 85 35t35 85q0 50-35 85t-85 35Zm0-640q17 0 28.5-11.5T760-760q0-17-11.5-28.5T720-800q-17 0-28.5 11.5T680-760q0 17 11.5 28.5T720-720ZM240-440q17 0 28.5-11.5T280-480q0-17-11.5-28.5T240-520q-17 0-28.5 11.5T200-480q0 17 11.5 28.5T240-440Zm480 280q17 0 28.5-11.5T760-200q0-17-11.5-28.5T720-240q-17 0-28.5 11.5T680-200q0 17 11.5 28.5T720-160Z"
          />
        </svg>
      </button>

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

    <!-- Subtle indeterminate M3E loading bar clipped to the bottom edge -->
    <Transition name="topbar-progress-fade">
      <div
        v-if="props.loading"
        class="topbar-progress"
        role="progressbar"
        :aria-label="t('loading.fetchingData')"
      >
        <span class="topbar-progress-bar" />
      </div>
    </Transition>
  </header>
</template>
