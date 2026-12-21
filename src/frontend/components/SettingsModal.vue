<script setup lang="ts">
import { onBeforeUnmount, onMounted } from "vue";
import IconClose from "@/components/icons/IconClose.vue";
import { settings, type MovementPathMode, type TimelapseSpeed } from "@/utils/settings";
import { setThemeMode, themeMode, type ThemeMode } from "@/utils/theme";
import { currentLocale, setLocale, t, type Locale } from "@/i18n";
import { useSwipeDismiss } from "@/utils/useSwipeDismiss";

const props = defineProps<{
  open: boolean;
}>();

const emit = defineEmits<{
  close: [];
  "open-about": [];
}>();

const { swipeStyle, swipeListeners } = useSwipeDismiss(() => emit("close"), ".settings-body", 640);

const speeds: TimelapseSpeed[] = [0.5, 1, 2];
const movementPathOptions: {
  value: MovementPathMode;
  labelKey: "settings.modeArteries" | "settings.modeHybrid" | "settings.modeArcs";
}[] = [
  { value: "arteries", labelKey: "settings.modeArteries" },
  { value: "hybrid", labelKey: "settings.modeHybrid" },
  { value: "arcs", labelKey: "settings.modeArcs" },
];
const localeOptions: { value: Locale; label: string }[] = [
  { value: "en", label: "English" },
  { value: "it", label: "Italiano" },
];
const themeOptions: { value: ThemeMode; labelKey: "theme.system" | "theme.light" | "theme.dark" }[] = [
  { value: "system", labelKey: "theme.system" },
  { value: "light", labelKey: "theme.light" },
  { value: "dark", labelKey: "theme.dark" },
];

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
    <Transition name="settings-modal">
      <div
        v-if="open"
        class="settings-backdrop"
        role="dialog"
        aria-modal="true"
        :aria-label="t('settings.title')"
        @click.self="emit('close')"
      >
        <div class="settings-surface" :style="swipeStyle" v-on="swipeListeners">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <div class="settings-header">
            <h2>{{ t("settings.title") }}</h2>
            <button class="close-btn" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>

          <div class="settings-body">
            <!-- Language: English / Italiano -->
            <div class="setting-block">
              <div class="setting-copy">
                <span class="setting-title">{{ t("settings.language") }}</span>
                <span class="setting-desc">{{ t("settings.languageDesc") }}</span>
              </div>
              <div class="segmented-group" role="radiogroup">
                <button
                  v-for="opt in localeOptions"
                  :key="opt.value"
                  role="radio"
                  :aria-checked="currentLocale === opt.value"
                  class="seg-btn"
                  :class="{ active: currentLocale === opt.value }"
                  @click="setLocale(opt.value)"
                >
                  {{ opt.label }}
                </button>
              </div>
            </div>

            <!-- Appearance: Auto / Light / Dark -->
            <div class="setting-block">
              <div class="setting-copy">
                <span class="setting-title">{{ t("theme.label") }}</span>
                <span class="setting-desc">{{ t("theme.labelDesc") }}</span>
              </div>
              <div class="segmented-group" role="radiogroup">
                <button
                  v-for="opt in themeOptions"
                  :key="opt.value"
                  role="radio"
                  :aria-checked="themeMode === opt.value"
                  class="seg-btn"
                  :class="{ active: themeMode === opt.value }"
                  @click="setThemeMode(opt.value)"
                >
                  <svg v-if="opt.value === 'system'" class="seg-icon" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm40-83q119-15 199.5-104.5T800-480q0-123-80.5-212.5T520-797v634Z" />
                  </svg>
                  <svg v-else-if="opt.value === 'light'" class="seg-icon" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M480-360q50 0 85-35t35-85q0-50-35-85t-85-35q-50 0-85 35t-35 85q0 50 35 85t85 35Zm0 80q-83 0-141.5-58.5T280-480q0-83 58.5-141.5T480-680q83 0 141.5 58.5T680-480q0 83-58.5 141.5T480-280ZM200-440H40v-80h160v80Zm720 0H760v-80h160v80ZM440-760v-160h80v160h-80Zm0 720v-160h80v160h-80ZM256-650l-101-97 57-59 96 100-52 56Zm492 496-97-101 53-55 101 97-57 59Zm-98-550 97-101 59 57-100 96-56-52ZM154-212l101-97 55 53-97 101-59-57Z" />
                  </svg>
                  <svg v-else class="seg-icon" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M480-120q-150 0-255-105T120-480q0-150 105-255t255-105q14 0 27.5 1t26.5 3q-41 29-65.5 75.5T444-660q0 90 63 153t153 63q55 0 101-24.5t75-65.5q2 13 3 26.5t1 27.5q0 150-105 255T480-120Z" />
                  </svg>
                  <span>{{ t(opt.labelKey) }}</span>
                </button>
              </div>
            </div>

            <!-- Data transitions: Raw vs Interpolated -->
            <div class="setting-block">
              <div class="setting-copy">
                <span class="setting-title">{{ t("settings.dataMode") }}</span>
                <span class="setting-desc">{{ t("settings.dataModeDesc") }}</span>
              </div>
              <div class="segmented-group" role="radiogroup">
                <button
                  role="radio"
                  :aria-checked="settings.dataMode === 'raw'"
                  class="seg-btn"
                  :class="{ active: settings.dataMode === 'raw' }"
                  @click="settings.dataMode = 'raw'"
                >
                  <svg class="seg-icon" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M160-160v-440h160v440H160Zm240 0v-640h160v640H400Zm240 0v-280h160v280H640Z" />
                  </svg>
                  <span>{{ t("settings.raw") }}</span>
                </button>
                <button
                  role="radio"
                  :aria-checked="settings.dataMode === 'interpolated'"
                  class="seg-btn"
                  :class="{ active: settings.dataMode === 'interpolated' }"
                  @click="settings.dataMode = 'interpolated'"
                >
                  <svg class="seg-icon" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="m140-220-60-60 300-300 160 160 284-320 56 56-340 384-160-160-240 240Z" />
                  </svg>
                  <span>{{ t("settings.interpolated") }}</span>
                </button>
              </div>
            </div>

            <!-- Time scrubbing: Continuous minutes vs Discrete hours (available when Interpolated) -->
            <div class="setting-block" :class="{ muted: settings.dataMode !== 'interpolated' }">
              <div class="setting-copy">
                <span class="setting-title">{{ t("settings.timeScrub") }}</span>
                <span class="setting-desc">{{ t("settings.timeScrubDesc") }}</span>
              </div>
              <div class="segmented-group" role="radiogroup">
                <button
                  role="radio"
                  :disabled="settings.dataMode !== 'interpolated'"
                  :aria-checked="settings.dataMode === 'interpolated' && settings.timeScrubMode === 'continuous'"
                  class="seg-btn"
                  :class="{ active: settings.dataMode === 'interpolated' && settings.timeScrubMode === 'continuous' }"
                  @click="settings.timeScrubMode = 'continuous'"
                >
                  <svg class="seg-icon" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M160-380q-42 0-71-29t-29-71q0-42 29-71t71-29q31 0 56.5 17.5T253-516h134q11-29 36.5-46.5T480-580q31 0 56.5 17.5T573-516h134q11-29 36.5-46.5T800-580q42 0 71 29t29 71q0 42-29 71t-71 29q-31 0-56.5-17.5T707-444H573q-11 29-36.5 46.5T480-380q-31 0-56.5-17.5T387-444H253q-11 29-36.5 46.5T160-380Z" />
                  </svg>
                  <span>{{ t("settings.continuous") }}</span>
                </button>
                <button
                  role="radio"
                  :disabled="settings.dataMode !== 'interpolated'"
                  :aria-checked="settings.dataMode !== 'interpolated' || settings.timeScrubMode === 'discrete'"
                  class="seg-btn"
                  :class="{ active: settings.dataMode !== 'interpolated' || settings.timeScrubMode === 'discrete' }"
                  @click="settings.timeScrubMode = 'discrete'"
                >
                  <svg class="seg-icon" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M582-298 440-440v-200h80v167l118 118-56 57ZM480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm0-80q134 0 227-93t93-227q0-134-93-227t-227-93q-134 0-227 93t-93 227q0 134 93 227t227 93Z" />
                  </svg>
                  <span>{{ t("settings.discrete") }}</span>
                </button>
              </div>
            </div>

            <!-- Movement path rendering: Street Arteries / Hybrid / Classic Arcs -->
            <div class="setting-block">
              <div class="setting-copy">
                <span class="setting-title">{{ t("settings.movementStyle") }}</span>
                <span class="setting-desc">{{ t("settings.movementStyleDesc") }}</span>
              </div>
              <div class="segmented-group" role="radiogroup">
                <button
                  v-for="opt in movementPathOptions"
                  :key="opt.value"
                  role="radio"
                  :aria-checked="settings.movementPathMode === opt.value"
                  class="seg-btn"
                  :class="{ active: settings.movementPathMode === opt.value }"
                  @click="settings.movementPathMode = opt.value"
                >
                  <svg v-if="opt.value === 'arteries'" class="seg-icon" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M240-120q-50 0-85-35t-35-85q0-50 35-85t85-35q50 0 85 35t35 85q0 50-35 85t-85 35Zm480-480q-50 0-85-35t-35-85q0-50 35-85t85-35q50 0 85 35t35 85q0 50-35 85t-85 35ZM280-240h180q42 0 71-29t29-71v-240q0-75 52.5-127.5T740-760h20v80h-20q-42 0-71 29t-29 71v240q0 75-52.5 127.5T460-160H280v-80Z" />
                  </svg>
                  <svg v-else-if="opt.value === 'hybrid'" class="seg-icon" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path d="M440-120v-264L240-584v104h-80v-240h240v80H296l224 224v296h-80Zm144-392-56-56 136-136H560v-80h240v240h-80v-104L584-512Z" />
                  </svg>
                  <svg v-else class="seg-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" aria-hidden="true">
                    <path d="M4 17C8 7 16 7 20 17" />
                    <circle cx="4" cy="17" r="1.8" fill="currentColor" stroke="none" />
                    <circle cx="20" cy="17" r="1.8" fill="currentColor" stroke="none" />
                  </svg>
                  <span>{{ t(opt.labelKey) }}</span>
                </button>
              </div>
            </div>

            <!-- Full street width toggle (applies to street paths in Streets & Hybrid modes) -->
            <button
              type="button"
              role="switch"
              :disabled="settings.movementPathMode === 'arcs'"
              :aria-checked="settings.movementPathMode !== 'arcs' && settings.fullStreetWidth"
              class="setting-row"
              :class="{ muted: settings.movementPathMode === 'arcs' }"
              @click="settings.fullStreetWidth = !settings.fullStreetWidth"
            >
              <div class="setting-copy">
                <span class="setting-title">{{ t("settings.fullStreetWidth") }}</span>
                <span class="setting-desc">{{ t("settings.fullStreetWidthDesc") }}</span>
              </div>
              <span
                class="m3e-switch"
                :class="{ checked: settings.movementPathMode !== 'arcs' && settings.fullStreetWidth }"
              >
                <span class="m3e-thumb" />
              </span>
            </button>

            <!-- Ambient Animations toggle -->
            <button
              type="button"
              role="switch"
              :aria-checked="settings.ambientAnimations"
              class="setting-row"
              @click="settings.ambientAnimations = !settings.ambientAnimations"
            >
              <div class="setting-copy">
                <span class="setting-title">{{ t("settings.ambientAnimations") }}</span>
                <span class="setting-desc">{{ t("settings.ambientAnimationsDesc") }}</span>
              </div>
              <span class="m3e-switch" :class="{ checked: settings.ambientAnimations }">
                <span class="m3e-thumb" />
              </span>
            </button>

            <!-- Timelapse speed -->
            <div class="setting-block">
              <div class="setting-copy">
                <span class="setting-title">{{ t("settings.timelapseSpeed") }}</span>
              </div>
              <div class="segmented-group" role="radiogroup">
                <button
                  v-for="spd in speeds"
                  :key="spd"
                  role="radio"
                  :aria-checked="settings.timelapseSpeed === spd"
                  class="seg-btn"
                  :class="{ active: settings.timelapseSpeed === spd }"
                  @click="settings.timelapseSpeed = spd"
                >
                  {{ spd }}×
                </button>
              </div>
            </div>

            <!-- About & Credits shortcut -->
            <button
              type="button"
              class="setting-row about-link-row"
              @click="emit('open-about')"
            >
              <div class="setting-copy">
                <span class="setting-title">{{ t("guide.aboutTitle") }}</span>
                <span class="setting-desc">{{ t("settings.aboutLinkDesc") }}</span>
              </div>
              <svg class="chevron-icon" width="20" height="20" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                <path d="M504-480 320-664l56-56 240 240-240 240-56-56 184-184Z" />
              </svg>
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style lang="scss" scoped>
.settings-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(10, 14, 22, 0.44);
  backdrop-filter: blur(6px);
  -webkit-backdrop-filter: blur(6px);
  padding: 0;

  @media (min-width: 640px) {
    align-items: center;
    padding: 24px;
  }
}

.settings-surface {
  width: 100%;
  max-height: 85dvh;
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
  padding-bottom: max(14px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    max-width: 430px;
    border-radius: 28px;
    border: 1px solid var(--md-outline-variant);
    padding-bottom: 16px;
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

.settings-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 18px 8px;

  @media (min-width: 640px) {
    padding-top: 18px;
  }

  h2 {
    margin: 0;
    font-family: var(--font-display);
    font-size: 18px;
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

.settings-body {
  padding: 8px 16px 4px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  overflow-y: auto;
}

.setting-block,
.setting-row {
  width: 100%;
  padding: 12px 14px;
  border-radius: 20px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  color: var(--md-on-surface);
  text-align: left;
}

.setting-block {
  display: flex;
  flex-direction: column;
  gap: 10px;
  transition: opacity 160ms ease;

  &.muted {
    opacity: 0.56;
  }
}

.setting-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  cursor: pointer;
  transition: background-color 150ms ease, opacity 160ms ease;

  &:hover:not(:disabled) {
    background: var(--md-surface-container-high);
  }

  &.muted,
  &:disabled {
    opacity: 0.56;
    cursor: not-allowed;
  }

  .chevron-icon {
    flex-shrink: 0;
    color: var(--md-on-surface-variant);
  }
}

.setting-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;

  .setting-title {
    font-size: 14px;
    font-weight: 700;
  }

  .setting-desc {
    font-size: 12px;
    line-height: 1.35;
    color: var(--md-on-surface-variant);
  }
}

.segmented-group {
  display: flex;
  gap: 4px;
  padding: 4px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container-high);
  border: 1px solid var(--md-outline-variant);
}

.seg-btn {
  flex: 1;
  min-width: 0;
  height: 34px;
  padding: 0 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  border-radius: var(--md-shape-pill);
  border: none;
  background: transparent;
  color: var(--md-on-surface-variant);
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition: background-color 160ms var(--md-emphasized),
    color 160ms var(--md-emphasized),
    transform 150ms var(--md-spring);

  .seg-icon {
    width: 15px;
    height: 15px;
    flex-shrink: 0;
  }

  span {
    overflow: hidden;
    text-overflow: ellipsis;
  }

  &.active {
    background: var(--md-primary-container);
    color: var(--md-on-primary-container);
    font-weight: 700;
  }

  &:active {
    transform: scale(0.96);
  }
}

.m3e-switch {
  position: relative;
  width: 50px;
  height: 30px;
  border-radius: var(--md-shape-pill);
  background: var(--md-surface-container-highest);
  border: 2px solid var(--md-outline);
  flex-shrink: 0;
  transition: background-color 200ms var(--md-emphasized),
    border-color 200ms var(--md-emphasized);

  .m3e-thumb {
    position: absolute;
    top: 50%;
    left: 5px;
    width: 16px;
    height: 16px;
    border-radius: 50%;
    background: var(--md-outline);
    transform: translateY(-50%);
    transition: left 240ms var(--md-spring),
      width 200ms var(--md-spring),
      height 200ms var(--md-spring),
      background-color 180ms ease;
  }

  &.checked {
    background: var(--md-primary);
    border-color: var(--md-primary);

    .m3e-thumb {
      left: 22px;
      width: 22px;
      height: 22px;
      background: var(--md-on-primary);
    }
  }
}

.settings-modal-enter-active,
.settings-modal-leave-active {
  transition: opacity 200ms var(--md-emphasized);

  .settings-surface {
    transition: transform 280ms var(--md-spring), opacity 200ms var(--md-emphasized);
  }
}

.settings-modal-enter-from,
.settings-modal-leave-to {
  opacity: 0;

  .settings-surface {
    opacity: 0;
    transform: translateY(28px) scale(0.97);
  }
}
</style>
