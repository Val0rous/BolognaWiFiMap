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
                  {{ t(opt.labelKey) }}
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
                  {{ t("settings.raw") }}
                </button>
                <button
                  role="radio"
                  :aria-checked="settings.dataMode === 'interpolated'"
                  class="seg-btn"
                  :class="{ active: settings.dataMode === 'interpolated' }"
                  @click="settings.dataMode = 'interpolated'"
                >
                  {{ t("settings.interpolated") }}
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
                  {{ t("settings.continuous") }}
                </button>
                <button
                  role="radio"
                  :disabled="settings.dataMode !== 'interpolated'"
                  :aria-checked="settings.dataMode !== 'interpolated' || settings.timeScrubMode === 'discrete'"
                  class="seg-btn"
                  :class="{ active: settings.dataMode !== 'interpolated' || settings.timeScrubMode === 'discrete' }"
                  @click="settings.timeScrubMode = 'discrete'"
                >
                  {{ t("settings.discrete") }}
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
                  {{ t(opt.labelKey) }}
                </button>
              </div>
            </div>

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
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);
  overflow: hidden;
  padding-bottom: max(14px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    max-width: 430px;
    border-radius: 28px;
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
  transition: background-color 150ms ease;

  &:hover {
    background: var(--md-surface-container-high);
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
  height: 34px;
  border-radius: var(--md-shape-pill);
  border: none;
  background: transparent;
  color: var(--md-on-surface-variant);
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 160ms var(--md-emphasized),
    color 160ms var(--md-emphasized),
    transform 150ms var(--md-spring);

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
