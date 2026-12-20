<script setup lang="ts">
import { onBeforeUnmount, onMounted } from "vue";
import IconClose from "@/components/icons/IconClose.vue";
import IconTime from "@/components/icons/IconTime.vue";
import IconMovements from "@/components/icons/IconMovements.vue";
import IconAttendance from "@/components/icons/IconAttendance.vue";
import { t } from "@/i18n";

const props = defineProps<{
  open: boolean;
}>();

const emit = defineEmits<{
  close: [];
}>();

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
    <Transition name="guide-modal">
      <div
        v-if="open"
        class="guide-backdrop"
        role="dialog"
        aria-modal="true"
        :aria-label="t('guide.title')"
        @click.self="emit('close')"
      >
        <div class="guide-surface">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <div class="guide-header">
            <div class="guide-title-row">
              <span class="guide-badge-dot" />
              <h2>{{ t("guide.title") }}</h2>
            </div>
            <button class="close-btn" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>

          <div class="guide-body">
            <p class="guide-subtitle">{{ t("guide.subtitle") }}</p>

            <div class="guide-card">
              <span class="card-heading">{{ t("guide.viewsTitle") }}</span>
              <ul class="legend-list">
                <li>
                  <span class="swatch areas" />
                  <div>
                    <strong>{{ t("views.areas") }}</strong>
                    <span>{{ t("guide.areasDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="swatch crowding" />
                  <div>
                    <strong>{{ t("views.crowding") }}</strong>
                    <span>{{ t("guide.crowdingDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="swatch attendance" />
                  <div>
                    <strong>{{ t("views.attendance") }}</strong>
                    <span>{{ t("guide.attendanceDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="swatch movements" />
                  <div>
                    <strong>{{ t("views.movements") }}</strong>
                    <span>{{ t("guide.passengersDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="swatch medians" />
                  <div>
                    <strong>{{ t("views.medians") }}</strong>
                    <span>{{ t("guide.mediansDesc") }}</span>
                  </div>
                </li>
              </ul>
            </div>

            <div class="guide-card">
              <span class="card-heading">{{ t("guide.controlsTitle") }}</span>
              <ul class="tips-list">
                <li>
                  <span class="tip-icon" aria-hidden="true">
                    <IconTime />
                  </span>
                  <span>{{ t("guide.tipTimeMachine") }}</span>
                </li>
                <li>
                  <span class="tip-icon" aria-hidden="true">
                    <IconMovements />
                  </span>
                  <span>{{ t("guide.tipPackets") }}</span>
                </li>
                <li>
                  <span class="tip-icon" aria-hidden="true">
                    <IconAttendance />
                  </span>
                  <span>{{ t("guide.tipInteract") }}</span>
                </li>
              </ul>
            </div>
          </div>

          <div class="guide-footer">
            <button class="done-btn" @click="emit('close')">
              {{ t("guide.gotIt") }}
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style lang="scss" scoped>
.guide-backdrop {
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

.guide-surface {
  width: 100%;
  max-height: 86dvh;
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
  padding-bottom: max(16px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    max-width: 480px;
    border-radius: 28px;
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

  .sheet-handle {
    width: 36px;
    height: 4px;
    border-radius: var(--md-shape-pill);
    background: var(--md-outline-variant);
  }
}

.guide-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 18px 6px;

  @media (min-width: 640px) {
    padding-top: 18px;
  }

  .guide-title-row {
    display: flex;
    align-items: center;
    gap: 10px;
  }

  .guide-badge-dot {
    width: 10px;
    height: 10px;
    border-radius: 50%;
    background: var(--md-primary);
    box-shadow: 0 0 0 4px color-mix(in srgb, var(--md-primary) 22%, transparent);
    flex-shrink: 0;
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

.guide-body {
  padding: 4px 18px 8px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  overflow-y: auto;
  min-height: 0;
  flex: 1 1 auto;
}

.guide-footer {
  flex-shrink: 0;
  padding: 10px 18px 0;
}

.guide-subtitle {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.48;
  color: var(--md-on-surface-variant);
}

.guide-card {
  padding: 12px 14px;
  border-radius: 20px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);

  .card-heading {
    display: block;
    font-size: 11.5px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.04em;
    color: var(--md-on-surface);
    margin-bottom: 9px;
  }
}

.legend-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 9px;

  li {
    display: flex;
    align-items: flex-start;
    gap: 10px;

    div {
      display: flex;
      flex-direction: column;
      gap: 1px;
      font-size: 12.5px;
      line-height: 1.38;
    }

    strong {
      color: var(--md-on-surface);
      font-weight: 700;
    }

    span {
      color: var(--md-on-surface-variant);
    }
  }

  .swatch {
    width: 10px;
    height: 10px;
    border-radius: 50%;
    margin-top: 4px;
    flex-shrink: 0;

    &.areas {
      background: var(--view-areas);
    }
    &.crowding {
      background: var(--view-crowding);
    }
    &.attendance {
      background: var(--view-attendance);
    }
    &.movements {
      background: var(--view-movements);
    }
    &.medians {
      background: var(--view-medians);
    }
  }
}

.tips-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: 12.5px;
  line-height: 1.44;
  color: var(--md-on-surface-variant);

  li {
    display: flex;
    align-items: flex-start;
    gap: 10px;
  }

  .tip-icon {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 28px;
    height: 28px;
    border-radius: 10px;
    background: var(--md-primary-container);
    color: var(--md-on-primary-container);
    flex-shrink: 0;
    margin-top: 1px;

    :deep(svg) {
      width: 16px;
      height: 16px;
    }
  }
}

.done-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 44px;
  height: 44px;
  flex-shrink: 0;
  border-radius: var(--md-shape-pill);
  border: none;
  background: var(--md-primary-container);
  color: var(--md-on-primary-container);
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
  transition: transform 160ms var(--md-spring), filter 160ms ease;

  &:hover {
    filter: brightness(0.97);
  }

  &:active {
    transform: scale(0.97);
  }
}

.guide-modal-enter-active,
.guide-modal-leave-active {
  transition: opacity 200ms var(--md-emphasized);

  .guide-surface {
    transition: transform 280ms var(--md-spring), opacity 200ms var(--md-emphasized);
  }
}

.guide-modal-enter-from,
.guide-modal-leave-to {
  opacity: 0;

  .guide-surface {
    opacity: 0;
    transform: translateY(28px) scale(0.97);
  }
}
</style>
