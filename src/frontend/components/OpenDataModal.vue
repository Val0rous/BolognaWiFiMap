<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted } from "vue";
import IconClose from "@/components/icons/IconClose.vue";
import IconCrowding from "@/components/icons/IconCrowding.vue";
import IconAttendance from "@/components/icons/IconAttendance.vue";
import IconPassengers from "@/components/icons/IconPassengers.vue";
import { isDark } from "@/utils/theme";
import { t } from "@/i18n";
import { useSwipeDismiss } from "@/utils/useSwipeDismiss";

const props = defineProps<{
  open: boolean;
}>();

const emit = defineEmits<{
  close: [];
}>();

const { swipeStyle, swipeListeners } = useSwipeDismiss(() => emit("close"), ".od-body", 640);

const lightLogo = new URL("@/assets/opendata.png", import.meta.url).href;
const darkLogo = new URL("@/assets/opendata_bw.png", import.meta.url).href;
const currentLogo = computed(() => (isDark.value ? darkLogo : lightLogo));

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
    <Transition name="od-modal">
      <div
        v-if="open"
        class="od-backdrop"
        role="dialog"
        aria-modal="true"
        :aria-label="t('openData.title')"
        @click.self="emit('close')"
      >
        <div class="od-surface" :style="swipeStyle" v-on="swipeListeners">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <div class="od-header">
            <div class="od-brand">
              <img :src="currentLogo" :alt="t('app.openDataAlt')" />
            </div>
            <button class="close-btn" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>

          <div class="od-body">
            <h2>{{ t("openData.title") }}</h2>
            <p class="od-text">{{ t("openData.intro") }}</p>
            <p class="od-text">{{ t("openData.bolognaDetail") }}</p>

            <div class="datasets-card">
              <span class="datasets-title">{{ t("openData.datasetsTitle") }}</span>
              <ul>
                <li>
                  <span class="ds-icon crowding" aria-hidden="true">
                    <IconCrowding />
                  </span>
                  <div>
                    <strong>{{ t("openData.datasetCrowdingTitle") }}</strong>
                    <span>{{ t("openData.datasetCrowding") }}</span>
                  </div>
                </li>
                <li>
                  <span class="ds-icon attendance" aria-hidden="true">
                    <IconAttendance />
                  </span>
                  <div>
                    <strong>{{ t("openData.datasetAttendanceTitle") }}</strong>
                    <span>{{ t("openData.datasetAttendance") }}</span>
                  </div>
                </li>
                <li>
                  <span class="ds-icon movements" aria-hidden="true">
                    <IconPassengers />
                  </span>
                  <div>
                    <strong>{{ t("openData.datasetMovementsTitle") }}</strong>
                    <span>{{ t("openData.datasetMovements") }}</span>
                  </div>
                </li>
              </ul>
            </div>

            <div class="datasets-card weather-card">
              <span class="datasets-title">{{ t("openData.externalWeatherTitle") }}</span>
              <ul>
                <li>
                  <span class="ds-icon weather" aria-hidden="true">
                    <svg viewBox="0 -960 960 960" fill="currentColor">
                      <path
                        d="M260-160q-91 0-155.5-63T40-377q0-78 47-139t123-78q25-92 100-149t170-57q117 0 198.5 81.5T760-520q69 8 114.5 59.5T920-340q0 75-52.5 127.5T740-160H260Zm0-80h480q42 0 71-29t29-71q0-42-29-71t-71-29h-60v-80q0-83-58.5-141.5T480-720q-83 0-141.5 58.5T280-520h-20q-58 0-99 41t-41 99q0 58 41 99t99 41Z"
                      />
                    </svg>
                  </span>
                  <div>
                    <strong>{{ t("openData.datasetWeatherTitle") }}</strong>
                    <span>{{ t("openData.datasetWeather") }}</span>
                  </div>
                </li>
              </ul>
              <a
                class="weather-link"
                href="https://open-meteo.com"
                target="_blank"
                rel="noopener noreferrer"
              >
                <span>{{ t("openData.visitOpenMeteo") }}</span>
                <svg width="13" height="13" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                  <path
                    d="M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h280v80H200v560h560v-280h80v280q0 33-23.5 56.5T760-120H200Zm188-212-56-56 372-372H560v-80h280v280h-80v-144L388-332Z"
                  />
                </svg>
              </a>
            </div>
          </div>

          <div class="od-footer">
            <a
              class="portal-cta"
              href="https://opendata.comune.bologna.it"
              target="_blank"
              rel="noopener noreferrer"
            >
              <span>{{ t("openData.visitPortal") }}</span>
              <svg width="16" height="16" viewBox="0 -960 960 960" fill="currentColor">
                <path
                  d="M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h280v80H200v560h560v-280h80v280q0 33-23.5 56.5T760-120H200Zm188-212-56-56 372-372H560v-80h280v280h-80v-144L388-332Z"
                />
              </svg>
            </a>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style lang="scss" scoped>
.od-backdrop {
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

.od-surface {
  width: 100%;
  max-height: 86dvh;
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
  padding-bottom: max(16px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    max-width: 460px;
    border-radius: 28px;
    border: 1px solid var(--md-outline-variant);
    padding-bottom: 20px;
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

.od-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 18px 6px;

  @media (min-width: 640px) {
    padding-top: 18px;
  }

  .od-brand img {
    height: 30px;
    width: auto;
    display: block;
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

.od-body {
  padding: 6px 18px 8px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  overflow-y: auto;
  min-height: 0;
  flex: 1 1 auto;

  h2 {
    margin: 0;
    font-family: var(--font-display);
    font-size: 19px;
    font-weight: 700;
  }

  .od-text {
    margin: 0;
    font-size: 13.5px;
    line-height: 1.5;
    color: var(--md-on-surface-variant);
  }
}

.datasets-card {
  padding: 12px 14px;
  border-radius: 20px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);

  .datasets-title {
    display: block;
    font-size: 12px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.03em;
    color: var(--md-on-surface);
    margin-bottom: 8px;
  }

  ul {
    list-style: none;
    margin: 0;
    padding: 0;
    display: flex;
    flex-direction: column;
    gap: 11px;
  }

  li {
    display: flex;
    align-items: center;
    gap: 12px;

    div {
      display: flex;
      flex-direction: column;
      gap: 2px;
      min-width: 0;
      font-size: 12.5px;
      line-height: 1.4;
    }

    strong {
      font-size: 13px;
      font-weight: 700;
      color: var(--md-on-surface);
    }

    span {
      color: var(--md-on-surface-variant);
    }
  }

  .ds-icon {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    border-radius: 12px;
    flex-shrink: 0;

    :deep(svg) {
      width: 18px;
      height: 18px;
    }

    &.crowding {
      background: var(--view-crowding-container);
      color: var(--view-crowding-on-container);
    }

    &.attendance {
      background: var(--view-attendance-container);
      color: var(--view-attendance-on-container);
    }

    &.movements {
      background: var(--view-movements-container);
      color: var(--view-movements-on-container);
    }

    &.weather {
      background: rgba(56, 189, 248, 0.16);
      color: #0284c7;

      :global(html.dark) & {
        background: rgba(56, 189, 248, 0.2);
        color: #7dd3fc;
      }
    }
  }

  &.weather-card {
    margin-top: 10px;
  }

  .weather-link {
    display: inline-flex;
    align-items: center;
    gap: 5px;
    margin-top: 10px;
    padding: 5px 11px;
    border-radius: var(--md-shape-pill);
    background: var(--md-surface-container-high);
    border: 1px solid var(--md-outline-variant);
    color: var(--md-on-surface);
    font-size: 12px;
    font-weight: 600;
    text-decoration: none;
    transition: background-color 140ms ease;

    &:hover {
      background: var(--md-surface-container-highest);
    }
  }
}

.od-footer {
  flex-shrink: 0;
  padding: 10px 18px 0;
}

.portal-cta {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 100%;
  min-height: 44px;
  height: 44px;
  flex-shrink: 0;
  border-radius: var(--md-shape-pill);
  background: var(--md-primary);
  color: var(--md-on-primary);
  font-size: 14px;
  font-weight: 700;
  text-decoration: none;
  transition: transform 160ms var(--md-spring), filter 160ms ease;

  &:hover {
    filter: brightness(1.06);
  }

  &:active {
    transform: scale(0.97);
  }
}

.od-modal-enter-active,
.od-modal-leave-active {
  transition: opacity 200ms var(--md-emphasized);

  .od-surface {
    transition: transform 280ms var(--md-spring), opacity 200ms var(--md-emphasized);
  }
}

.od-modal-enter-from,
.od-modal-leave-to {
  opacity: 0;

  .od-surface {
    opacity: 0;
    transform: translateY(28px) scale(0.97);
  }
}
</style>
