<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from "vue";
import IconClose from "@/components/icons/IconClose.vue";
import { t } from "@/i18n";
import { settings } from "@/utils/settings";
import { formatHourAmPm } from "@/utils/utils";
import { useSwipeDismiss } from "@/utils/useSwipeDismiss";
import type { TimelapseRangeMode } from "@/utils/timelapse";

const props = defineProps<{
  open: boolean;
  url: string;
  title: string;
  previewDataUrl: string | null;
  isRendering: boolean;
  showPlaceLabels: boolean;
  canNativeShareImage: boolean;
  canNativeShareLink: boolean;
  canCopyImage: boolean;
  canExportTimelapse: boolean;
  isAreasView: boolean;
}>();

const emit = defineEmits<{
  close: [];
  "share-image": [];
  "save-image": [];
  "copy-image": [];
  "share-link": [];
  "copy-link": [];
  "update:showPlaceLabels": [value: boolean];
  "export-timelapse": [payload: { mode: TimelapseRangeMode; startHour: number; endHour: number }];
}>();

const timelapseMode = ref<TimelapseRangeMode>("fullDay");
const startHour = ref<number>(8);
const endHour = ref<number>(22);

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      timelapseMode.value = "fullDay";
    }
  }
);

const stepStartHour = (delta: number) => {
  const next = Math.max(0, Math.min(22, startHour.value + delta));
  startHour.value = next;
  if (endHour.value <= next) {
    endHour.value = Math.min(23, next + 1);
  }
};

const stepEndHour = (delta: number) => {
  const next = Math.max(1, Math.min(23, endHour.value + delta));
  endHour.value = next;
  if (startHour.value >= next) {
    startHour.value = Math.max(0, next - 1);
  }
};

const formatHour = (h: number) =>
  settings.use24HourTime ? `${String(h).padStart(2, "0")}:00` : formatHourAmPm(h, false);

const startTimelapseExport = () => {
  emit("export-timelapse", {
    mode: timelapseMode.value,
    startHour: timelapseMode.value === "fullDay" ? 0 : startHour.value,
    endHour: timelapseMode.value === "fullDay" ? 23 : endHour.value,
  });
};

const { swipeStyle, swipeListeners } = useSwipeDismiss(() => emit("close"), ".sm-body", 640);

const onKeydown = (e: KeyboardEvent) => {
  if (e.key === "Escape" && props.open) emit("close");
};

onMounted(() => window.addEventListener("keydown", onKeydown));
onBeforeUnmount(() => window.removeEventListener("keydown", onKeydown));
</script>

<template>
  <Teleport to="body">
    <Transition name="sm-modal">
      <div
        v-if="open"
        class="sm-backdrop"
        role="dialog"
        aria-modal="true"
        :aria-label="t('share.modalTitle')"
        @click.self="emit('close')"
      >
        <div class="sm-surface" :style="swipeStyle" v-on="swipeListeners">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <div class="sm-header">
            <div class="sm-title-wrap">
              <h2>{{ t("share.modalTitle") }}</h2>
              <span class="sm-subtitle">{{ title }}</span>
            </div>
            <button class="close-btn" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>

          <div class="sm-body">
            <!-- Enhanced Map Snapshot Preview -->
            <div class="snapshot-frame">
              <img
                v-if="previewDataUrl"
                :src="previewDataUrl"
                :alt="title"
                class="snapshot-img"
                :class="{ refreshing: isRendering }"
              />
              <div v-if="!previewDataUrl" class="snapshot-loading">
                <span class="spinner" />
                <span>{{ t("share.rendering") }}</span>
              </div>
              <div v-else-if="isRendering" class="snapshot-refresh-pill">
                <span class="spinner small" />
              </div>
            </div>

            <!-- Temporary place labels toggle for this snapshot -->
            <button
              type="button"
              role="switch"
              :aria-checked="showPlaceLabels"
              class="poi-toggle-row"
              @click="emit('update:showPlaceLabels', !showPlaceLabels)"
            >
              <span class="poi-toggle-label">
                <svg viewBox="0 -960 960 960" width="17" height="17" fill="currentColor" aria-hidden="true">
                  <path
                    d="M480-480q33 0 56.5-23.5T560-560q0-33-23.5-56.5T480-640q-33 0-56.5 23.5T400-560q0 33 23.5 56.5T480-480Zm0 294q122-112 181-203.5T720-552q0-109-69.5-178.5T480-800q-101 0-170.5 69.5T240-552q0 71 59 162.5T480-186Zm0 106Q319-217 239.5-334.5T160-552q0-150 96.5-239T480-880q127 0 223.5 89T800-552q0 100-79.5 217.5T480-80Zm0-480Z"
                  />
                </svg>
                <span>{{ t("share.showPlaceLabels") }}</span>
              </span>
              <span class="m3e-switch" :class="{ checked: showPlaceLabels }">
                <span class="m3e-thumb" />
              </span>
            </button>

            <!-- Action Buttons -->
            <div class="action-stack">
              <!-- Mobile / Share-capable browsers: Share snapshot PNG natively -->
              <button
                v-if="canNativeShareImage"
                type="button"
                class="action-btn primary"
                :disabled="!previewDataUrl || isRendering"
                @click="emit('share-image')"
              >
                <svg viewBox="0 -960 960 960" width="18" height="18" fill="currentColor" aria-hidden="true">
                  <path
                    d="M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h560q33 0 56.5 23.5T840-760v560q0 33-23.5 56.5T760-120H200Zm0-80h560v-560H200v560Zm40-80h480L570-480 450-320l-90-120-120 160Zm-40 80v-560 560Z"
                  />
                </svg>
                <span>{{ t("share.shareImage") }}</span>
              </button>

              <!-- Desktop: Save PNG + Copy Image side by side -->
              <div v-else class="action-row">
                <button
                  type="button"
                  class="action-btn primary"
                  :disabled="!previewDataUrl || isRendering"
                  @click="emit('save-image')"
                >
                  <svg viewBox="0 -960 960 960" width="18" height="18" fill="currentColor" aria-hidden="true">
                    <path
                      d="M480-320 280-520l56-58 104 104v-326h80v326l104-104 56 58-200 200ZM240-160q-33 0-56.5-23.5T160-240v-120h80v120h480v-120h80v120q0 33-23.5 56.5T720-160H240Z"
                    />
                  </svg>
                  <span>{{ t("share.saveImage") }}</span>
                </button>
                <button
                  v-if="canCopyImage"
                  type="button"
                  class="action-btn tonal"
                  :disabled="!previewDataUrl || isRendering"
                  @click="emit('copy-image')"
                >
                  <svg viewBox="0 -960 960 960" width="17" height="17" fill="currentColor" aria-hidden="true">
                    <path
                      d="M360-240q-33 0-56.5-23.5T280-320v-480q0-33 23.5-56.5T360-880h360q33 0 56.5 23.5T800-800v480q0 33-23.5 56.5T720-240H360Zm0-80h360v-480H360v480ZM200-80q-33 0-56.5-23.5T120-160v-560h80v560h440v80H200Zm160-240v-480 480Z"
                    />
                  </svg>
                  <span>{{ t("share.copyImage") }}</span>
                </button>
              </div>

              <!-- Secondary row: Share Link / Copy Link (+ Save PNG fallback on mobile) -->
              <div class="action-row">
                <button
                  v-if="canNativeShareLink"
                  type="button"
                  class="action-btn tonal"
                  @click="emit('share-link')"
                >
                  <svg viewBox="0 -960 960 960" width="17" height="17" fill="currentColor" aria-hidden="true">
                    <path
                      d="M680-80q-50 0-85-35t-35-85q0-6 3-28L282-392q-16 15-37 23.5t-45 8.5q-50 0-85-35t-35-85q0-50 35-85t85-35q24 0 45 8.5t37 23.5l281-164q-2-7-2.5-13.5T560-760q0-50 35-85t85-35q50 0 85 35t35 85q0 50-35 85t-85 35q-24 0-45-8.5T598-672L317-508q2 7 2.5 13.5t.5 14.5q0 8-.5 14.5T317-452l281 164q16-15 37-23.5t45-8.5q50 0 85 35t35 85q0 50-35 85t-85 35Z"
                    />
                  </svg>
                  <span>{{ t("share.shareLink") }}</span>
                </button>

                <button
                  type="button"
                  class="action-btn secondary"
                  @click="emit('copy-link')"
                >
                  <svg viewBox="0 -960 960 960" width="17" height="17" fill="currentColor" aria-hidden="true">
                    <path
                      d="M440-280H280q-83 0-141.5-58.5T80-480q0-83 58.5-141.5T280-680h160v80H280q-50 0-85 35t-35 85q0 50 35 85t85 35h160v80ZM320-440v-80h320v80H320Zm200 160v-80h160q50 0 85-35t35-85q0-50-35-85t-85-35H520v-80h160q83 0 141.5 58.5T880-480q0 83-58.5 141.5T680-280H520Z"
                    />
                  </svg>
                  <span>{{ t("share.copyLink") }}</span>
                </button>

                <button
                  v-if="canNativeShareImage"
                  type="button"
                  class="action-btn icon-only"
                  :disabled="!previewDataUrl || isRendering"
                  :title="t('share.saveImage')"
                  :aria-label="t('share.saveImage')"
                  @click="emit('save-image')"
                >
                  <svg viewBox="0 -960 960 960" width="18" height="18" fill="currentColor" aria-hidden="true">
                    <path
                      d="M480-320 280-520l56-58 104 104v-326h80v326l104-104 56 58-200 200ZM240-160q-33 0-56.5-23.5T160-240v-120h80v120h480v-120h80v120q0 33-23.5 56.5T720-160H240Z"
                    />
                  </svg>
                </button>
              </div>
            </div>

            <!-- Timelapse Video Exporter card -->
            <div class="timelapse-card">
              <div class="tl-header">
                <span class="tl-title">
                  <svg viewBox="0 -960 960 960" width="17" height="17" fill="currentColor" aria-hidden="true">
                    <path d="m160-800 80 160h120l-80-160h80l80 160h120l-80-160h80l80 160h120l-80-160h120q33 0 56.5 23.5T880-720v480q0 33-23.5 56.5T800-160H160q-33 0-56.5-23.5T80-240v-480q0-33 23.5-56.5T160-800Zm0 240v320h640v-320H160Z" />
                  </svg>
                  <span>{{ t("share.timelapseTitle") }}</span>
                </span>
                <span v-if="!isAreasView" class="tl-range-badge">
                  {{ formatHour(timelapseMode === "fullDay" ? 0 : startHour) }} -
                  {{ formatHour(timelapseMode === "fullDay" ? 23 : endHour) }}
                </span>
              </div>

              <p v-if="isAreasView" class="tl-hint">
                {{ t("share.timelapseAreasHint") }}
              </p>
              <p v-else-if="!canExportTimelapse" class="tl-hint">
                {{ t("share.timelapseUnsupported") }}
              </p>
              <template v-else>
                <div class="tl-mode-switch" role="tablist">
                  <button
                    type="button"
                    role="tab"
                    :aria-selected="timelapseMode === 'fullDay'"
                    class="tl-mode-btn"
                    :class="{ active: timelapseMode === 'fullDay' }"
                    @click="timelapseMode = 'fullDay'"
                  >
                    {{ t("share.timelapseFullDay") }}
                  </button>
                  <button
                    type="button"
                    role="tab"
                    :aria-selected="timelapseMode === 'interval'"
                    class="tl-mode-btn"
                    :class="{ active: timelapseMode === 'interval' }"
                    @click="timelapseMode = 'interval'"
                  >
                    {{ t("share.timelapseInterval") }}
                  </button>
                </div>

                <div v-if="timelapseMode === 'interval'" class="tl-interval-row">
                  <div class="tl-hour-stepper">
                    <span class="tl-step-label">{{ t("share.timelapseFrom") }}</span>
                    <div class="tl-step-controls">
                      <button
                        type="button"
                        class="tl-step-btn"
                        :disabled="startHour <= 0"
                        aria-label="-1h"
                        @click="stepStartHour(-1)"
                      >
                        -
                      </button>
                      <span class="tl-step-val">{{ formatHour(startHour) }}</span>
                      <button
                        type="button"
                        class="tl-step-btn"
                        :disabled="startHour >= 22"
                        aria-label="+1h"
                        @click="stepStartHour(1)"
                      >
                        +
                      </button>
                    </div>
                  </div>

                  <div class="tl-hour-stepper">
                    <span class="tl-step-label">{{ t("share.timelapseTo") }}</span>
                    <div class="tl-step-controls">
                      <button
                        type="button"
                        class="tl-step-btn"
                        :disabled="endHour <= 1"
                        aria-label="-1h"
                        @click="stepEndHour(-1)"
                      >
                        -
                      </button>
                      <span class="tl-step-val">{{ formatHour(endHour) }}</span>
                      <button
                        type="button"
                        class="tl-step-btn"
                        :disabled="endHour >= 23"
                        aria-label="+1h"
                        @click="stepEndHour(1)"
                      >
                        +
                      </button>
                    </div>
                  </div>
                </div>

                <button
                  type="button"
                  class="action-btn tonal tl-export-btn"
                  :disabled="isRendering"
                  @click="startTimelapseExport"
                >
                  <svg viewBox="0 -960 960 960" width="17" height="17" fill="currentColor" aria-hidden="true">
                    <path d="M320-200v-560l440 280-440 280Z" />
                  </svg>
                  <span>{{ canNativeShareImage ? t("share.shareTimelapse") : t("share.exportTimelapse") }}</span>
                </button>
              </template>
            </div>

            <!-- Compact canonical link readout -->
            <div class="url-preview" :title="url">
              <span class="url-text">{{ url.replace(/^https?:\/\//, "") }}</span>
            </div>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style lang="scss" scoped>
.sm-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(10, 14, 22, 0.48);
  backdrop-filter: blur(6px);
  -webkit-backdrop-filter: blur(6px);

  @media (min-width: 640px) {
    align-items: center;
    padding: 24px;
  }
}

.sm-surface {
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
  padding-bottom: max(18px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    max-width: 480px;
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

.sm-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px 10px;
}

.sm-title-wrap {
  min-width: 0;

  h2 {
    margin: 0;
    font-family: var(--font-display);
    font-size: 18px;
    font-weight: 700;
    color: var(--md-on-surface);
  }
}

.sm-subtitle {
  display: block;
  margin-top: 2px;
  font-size: 12px;
  font-weight: 600;
  color: var(--md-on-surface-variant);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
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

.sm-body {
  flex: 1;
  overflow-y: auto;
  padding: 4px 18px 4px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.snapshot-frame {
  position: relative;
  width: 100%;
  min-height: 200px;
  max-height: 340px;
  border-radius: 20px;
  overflow: hidden;
  background: #0c1018;
  border: 1px solid var(--md-outline-variant);
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.22);
  display: flex;
  align-items: center;
  justify-content: center;
}

.snapshot-img {
  display: block;
  width: 100%;
  height: auto;
  max-height: 340px;
  object-fit: contain;
  transition: opacity 0.18s ease;

  &.refreshing {
    opacity: 0.65;
  }
}

.snapshot-refresh-pill {
  position: absolute;
  top: 10px;
  right: 10px;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: rgba(14, 18, 26, 0.78);
  border: 1px solid rgba(255, 255, 255, 0.22);
  display: flex;
  align-items: center;
  justify-content: center;
}

.snapshot-loading {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 44px 16px;
  font-size: 13px;
  font-weight: 600;
  color: rgba(241, 245, 249, 0.8);
}

.spinner {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  border: 2.5px solid rgba(255, 255, 255, 0.22);
  border-top-color: var(--md-primary);
  animation: sm-spin 0.8s linear infinite;

  &.small {
    width: 16px;
    height: 16px;
    border-width: 2px;
  }
}

.poi-toggle-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
  padding: 9px 14px;
  border-radius: 16px;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container);
  color: var(--md-on-surface);
  font-family: var(--font-sans);
  cursor: pointer;
  transition: background-color 0.16s ease;

  &:hover {
    background: var(--md-surface-container-high);
  }
}

.poi-toggle-label {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--md-on-surface);

  svg {
    color: var(--md-on-surface-variant);
    flex-shrink: 0;
  }
}

.m3e-switch {
  position: relative;
  width: 44px;
  height: 26px;
  border-radius: 999px;
  background: var(--md-surface-container-highest);
  border: 1.5px solid var(--md-outline);
  flex-shrink: 0;
  transition: background-color 0.2s ease, border-color 0.2s ease;

  .m3e-thumb {
    position: absolute;
    top: 50%;
    left: 4px;
    width: 16px;
    height: 16px;
    border-radius: 50%;
    background: var(--md-outline);
    transform: translateY(-50%);
    transition: left 0.2s var(--ease-spring), width 0.2s ease, height 0.2s ease, background-color 0.2s ease;
  }

  &.checked {
    background: var(--md-primary);
    border-color: var(--md-primary);

    .m3e-thumb {
      left: 20px;
      width: 19px;
      height: 19px;
      background: var(--md-on-primary);
    }
  }
}

@keyframes sm-spin {
  to {
    transform: rotate(360deg);
  }
}

.action-stack {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.action-row {
  display: flex;
  gap: 8px;
}

.action-btn {
  flex: 1;
  min-height: 44px;
  padding: 0 16px;
  border-radius: 999px;
  border: 1px solid transparent;
  font-family: var(--font-sans);
  font-size: 13.5px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  cursor: pointer;
  transition: transform 0.14s ease, filter 0.16s ease, background 0.16s ease, opacity 0.16s ease;

  &:active:not(:disabled) {
    transform: scale(0.97);
  }

  &:disabled {
    opacity: 0.45;
    cursor: not-allowed;
  }

  &.primary {
    background: var(--md-primary);
    color: var(--md-on-primary);
    box-shadow: 0 4px 14px color-mix(in srgb, var(--md-primary) 34%, transparent);
  }

  &.tonal {
    background: var(--md-primary-container);
    color: var(--md-on-primary-container);
  }

  &.secondary {
    background: var(--md-surface-container-high);
    color: var(--md-on-surface);
    border-color: var(--md-outline-variant);
  }

  &.icon-only {
    flex: 0 0 44px;
    padding: 0;
    background: var(--md-surface-container-high);
    color: var(--md-on-surface);
    border-color: var(--md-outline-variant);
  }
}

.url-preview {
  padding: 9px 13px;
  border-radius: 14px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  overflow: hidden;
}

.timelapse-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px 14px;
  border-radius: 18px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
}

.tl-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.tl-title {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 700;
  color: var(--md-on-surface);

  svg {
    color: var(--md-primary);
    flex-shrink: 0;
  }
}

.tl-range-badge {
  font-size: 11px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--md-on-primary-container);
  background: var(--md-primary-container);
  padding: 3px 9px;
  border-radius: 999px;
}

.tl-hint {
  margin: 0;
  font-size: 12px;
  line-height: 1.4;
  color: var(--md-on-surface-variant);
}

.tl-mode-switch {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4px;
  padding: 3px;
  border-radius: 999px;
  background: var(--md-surface-container-high);
  border: 1px solid var(--md-outline-variant);
}

.tl-mode-btn {
  height: 32px;
  border: none;
  border-radius: 999px;
  background: transparent;
  color: var(--md-on-surface-variant);
  font-family: var(--font-sans);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.16s ease, color 0.16s ease;

  &.active {
    background: var(--md-primary);
    color: var(--md-on-primary);
    font-weight: 700;
  }
}

.tl-interval-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.tl-hour-stepper {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px 10px;
  border-radius: 14px;
  background: var(--md-surface-container-high);
  border: 1px solid var(--md-outline-variant);
}

.tl-step-label {
  font-size: 10.5px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--md-on-surface-variant);
}

.tl-step-controls {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
}

.tl-step-btn {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  border: 1px solid var(--md-outline-variant);
  background: var(--md-surface-container-low);
  color: var(--md-on-surface);
  font-size: 16px;
  font-weight: 700;
  line-height: 1;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;

  &:disabled {
    opacity: 0.35;
    cursor: not-allowed;
  }
}

.tl-step-val {
  font-size: 13px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--md-on-surface);
}

.tl-export-btn {
  width: 100%;
}

.url-text {
  display: block;
  font-size: 11.5px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--md-on-surface-variant);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sm-modal-enter-active,
.sm-modal-leave-active {
  transition: opacity 0.2s ease;

  .sm-surface {
    transition: transform 0.28s var(--ease-spring), opacity 0.2s ease;
  }
}

.sm-modal-enter-from,
.sm-modal-leave-to {
  opacity: 0;

  .sm-surface {
    opacity: 0;
    transform: translateY(28px);

    @media (min-width: 640px) {
      transform: translateY(12px) scale(0.96);
    }
  }
}
</style>
