<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from "vue";
import BrandMark from "@/components/BrandMark.vue";
import IconClose from "@/components/icons/IconClose.vue";
import IconMap from "@/components/icons/IconMap.vue";
import IconCrowding from "@/components/icons/IconCrowding.vue";
import IconAttendance from "@/components/icons/IconAttendance.vue";
import IconPassengers from "@/components/icons/IconPassengers.vue";
import IconMedians from "@/components/icons/IconMedians.vue";
import IconTime from "@/components/icons/IconTime.vue";
import IconMovements from "@/components/icons/IconMovements.vue";
import { t } from "@/i18n";
import { useSwipeDismiss } from "@/utils/useSwipeDismiss";
import type { LegalTab } from "@/components/LegalModal.vue";

const props = withDefaults(
  defineProps<{
    open: boolean;
    initialTab?: "guide" | "about";
  }>(),
  { initialTab: "guide" }
);

const emit = defineEmits<{
  close: [];
  "open-legal": [tab: LegalTab];
}>();

const activeTab = ref<"guide" | "about">(props.initialTab);
const bodyRef = ref<HTMLElement | null>(null);
const { swipeStyle, swipeListeners } = useSwipeDismiss(() => emit("close"), ".guide-body", 640);

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      activeTab.value = props.initialTab;
    }
  }
);

watch(activeTab, () => {
  if (bodyRef.value) bodyRef.value.scrollTop = 0;
});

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
        <div class="guide-surface" :style="swipeStyle" v-on="swipeListeners">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <div class="guide-header">
            <div class="guide-title-row">
              <BrandMark :size="28" />
              <h2>{{ t("app.title") }}</h2>
            </div>
            <button class="close-btn" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>

          <div class="guide-tabs-wrap">
            <div class="segmented-group" role="tablist">
              <button
                type="button"
                role="tab"
                :aria-selected="activeTab === 'guide'"
                class="seg-btn"
                :class="{ active: activeTab === 'guide' }"
                @click="activeTab = 'guide'"
              >
                {{ t("guide.tabGuide") }}
              </button>
              <button
                type="button"
                role="tab"
                :aria-selected="activeTab === 'about'"
                class="seg-btn"
                :class="{ active: activeTab === 'about' }"
                @click="activeTab = 'about'"
              >
                {{ t("guide.tabAbout") }}
              </button>
            </div>
          </div>

          <div ref="bodyRef" class="guide-body">
            <template v-if="activeTab === 'guide'">
              <p class="guide-subtitle">{{ t("guide.subtitle") }}</p>

            <div class="guide-card">
              <span class="card-heading">{{ t("guide.viewsTitle") }}</span>
              <ul class="legend-list">
                <li>
                  <span class="view-icon areas" aria-hidden="true">
                    <IconMap />
                  </span>
                  <div>
                    <strong>{{ t("views.areas") }}</strong>
                    <span>{{ t("guide.areasDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="view-icon crowding" aria-hidden="true">
                    <IconCrowding />
                  </span>
                  <div>
                    <strong>{{ t("views.crowding") }}</strong>
                    <span>{{ t("guide.crowdingDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="view-icon attendance" aria-hidden="true">
                    <IconAttendance />
                  </span>
                  <div>
                    <strong>{{ t("views.attendance") }}</strong>
                    <span>{{ t("guide.attendanceDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="view-icon movements" aria-hidden="true">
                    <IconPassengers />
                  </span>
                  <div>
                    <strong>{{ t("views.movements") }}</strong>
                    <span>{{ t("guide.passengersDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="view-icon medians" aria-hidden="true">
                    <IconMedians />
                  </span>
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
                  <div>
                    <strong>{{ t("guide.tipTimeMachineTitle") }}</strong>
                    <span>{{ t("guide.tipTimeMachine") }}</span>
                  </div>
                </li>
                <li>
                  <span class="tip-icon" aria-hidden="true">
                    <IconMovements />
                  </span>
                  <div>
                    <strong>{{ t("guide.tipPacketsTitle") }}</strong>
                    <span>{{ t("guide.tipPackets") }}</span>
                  </div>
                </li>
                <li>
                  <span class="tip-icon" aria-hidden="true">
                    <svg viewBox="0 -960 960 960" fill="currentColor">
                      <path
                        d="M120-120v-80h720v80H120Zm80-160v-320h120v320H200Zm220 0v-520h120v520H420Zm220 0v-220h120v220H640Z"
                      />
                    </svg>
                  </span>
                  <div>
                    <strong>{{ t("guide.tipInteractTitle") }}</strong>
                    <span>{{ t("guide.tipInteract") }}</span>
                  </div>
                </li>
              </ul>
            </div>

            <div class="guide-card">
              <span class="card-heading">{{ t("guide.contributeTitle") }}</span>
              <ul class="tips-list">
                <li>
                  <span class="tip-icon" aria-hidden="true">
                    <svg viewBox="0 -960 960 960" fill="currentColor">
                      <path
                        d="M480-120q-42 0-71-29t-29-71q0-42 29-71t71-29q42 0 71 29t29 71q0 42-29 71t-71 29ZM254-346l-84-86q59-59 138.5-93.5T480-560q92 0 171.5 35T790-430l-84 84q-44-44-102-69t-124-25q-66 0-124 25t-102 69ZM84-516 0-600q92-94 215-147t265-53q142 0 265 53t215 147l-84 84q-77-77-178.5-120.5T480-680q-116 0-217.5 43.5T84-516Z"
                      />
                    </svg>
                  </span>
                  <div>
                    <strong>{{ t("guide.contributeWifiTitle") }}</strong>
                    <span>{{ t("guide.contributeWifiDesc") }}</span>
                  </div>
                </li>
              </ul>
            </div>

            </template>

            <!-- About, Stats, Architecture, GitHub & Attributions -->
            <template v-else>
              <div class="about-stats">
                <div class="stat-tile">
                  <span class="stat-value">{{ t("guide.statZonesValue") }}</span>
                  <span class="stat-label">{{ t("guide.statZonesLabel") }}</span>
                </div>
                <div class="stat-tile">
                  <span class="stat-value">{{ t("guide.statArchiveValue") }}</span>
                  <span class="stat-label">{{ t("guide.statArchiveLabel") }}</span>
                </div>
                <div class="stat-tile">
                  <span class="stat-value">{{ t("guide.statSyncValue") }}</span>
                  <span class="stat-label">{{ t("guide.statSyncLabel") }}</span>
                </div>
              </div>

              <div class="guide-card about-card">
                <span class="card-heading">{{ t("guide.aboutTitle") }}</span>
                <p class="about-story">{{ t("guide.aboutStory") }}</p>

                <div class="about-links">
                  <a
                    class="github-pill"
                    href="https://github.com/Val0rous/BolognaWiFiMap"
                    target="_blank"
                    rel="noopener noreferrer"
                  >
                    <svg width="15" height="15" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                      <path
                        d="M12 .5A11.5 11.5 0 0 0 .5 12c0 5.08 3.29 9.39 7.86 10.91.58.11.79-.25.79-.56 0-.28-.01-1.02-.02-2-3.2.7-3.88-1.54-3.88-1.54-.52-1.33-1.28-1.69-1.28-1.69-1.05-.72.08-.7.08-.7 1.16.08 1.77 1.19 1.77 1.19 1.03 1.77 2.7 1.26 3.36.96.1-.75.4-1.26.73-1.55-2.55-.29-5.24-1.28-5.24-5.68 0-1.26.45-2.29 1.19-3.1-.12-.29-.52-1.46.11-3.05 0 0 .97-.31 3.18 1.18a11.1 11.1 0 0 1 5.79 0c2.2-1.49 3.17-1.18 3.17-1.18.63 1.59.23 2.76.11 3.05.74.81 1.19 1.84 1.19 3.1 0 4.41-2.69 5.39-5.25 5.67.41.36.78 1.07.78 2.15 0 1.55-.01 2.8-.01 3.18 0 .31.21.68.8.56A11.5 11.5 0 0 0 23.5 12 11.5 11.5 0 0 0 12 .5Z"
                      />
                    </svg>
                    <span>{{ t("guide.sourceCode") }}</span>
                  </a>
                  <a
                    class="author-pill"
                    href="https://github.com/Val0rous"
                    target="_blank"
                    rel="noopener noreferrer"
                  >
                    {{ t("guide.followGithub") }}
                  </a>
                </div>
              </div>

              <div class="guide-card">
                <span class="card-heading">{{ t("guide.archTitle") }}</span>
                <ul class="arch-list">
                  <li>
                    <span class="tip-icon" aria-hidden="true">
                      <IconMap />
                    </span>
                    <div>
                      <strong>{{ t("guide.archMapsTitle") }}</strong>
                      <span>{{ t("guide.archMapsDesc") }}</span>
                    </div>
                  </li>
                  <li>
                    <span class="tip-icon" aria-hidden="true">
                      <svg viewBox="0 -960 960 960" fill="currentColor">
                        <path
                          d="M480-120 160-360l64-48 256 192 256-192 64 48-320 240Zm0-160L160-520l320-240 320 240-320 240Zm0-160Zm0 60 190-140-190-140-190 140 190 140Z"
                        />
                      </svg>
                    </span>
                    <div>
                      <strong>{{ t("guide.archStackTitle") }}</strong>
                      <span>{{ t("guide.archStackDesc") }}</span>
                    </div>
                  </li>
                  <li>
                    <span class="tip-icon" aria-hidden="true">
                      <svg viewBox="0 -960 960 960" fill="currentColor">
                        <path
                          d="M480-80q-139-35-229.5-159.5T160-516v-244l320-120 320 120v244q0 152-90.5 276.5T480-80Zm0-84q104-33 172-132t68-220v-189l-240-90-240 90v189q0 121 68 220t172 132Zm0-316Z"
                        />
                      </svg>
                    </span>
                    <div>
                      <strong>{{ t("guide.archPrivacyTitle") }}</strong>
                      <span>{{ t("guide.archPrivacyDesc") }}</span>
                    </div>
                  </li>
                </ul>
              </div>

              <div class="guide-card attrib-card">
                <span class="card-heading">{{ t("guide.attributionsLabel") }}</span>
                <div class="attrib-links">
                  <a href="https://protomaps.com" target="_blank" rel="noopener noreferrer">Protomaps</a>
                  <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">&copy; OpenStreetMap</a>
                  <a href="https://mapterhorn.com/attribution" target="_blank" rel="noopener noreferrer">&copy; Mapterhorn</a>
                  <a href="https://geoportale.regione.emilia-romagna.it" target="_blank" rel="noopener noreferrer">AGEA 2023 &copy; Regione Emilia-Romagna</a>
                  <a href="https://opendata.comune.bologna.it" target="_blank" rel="noopener noreferrer">Open Data Bologna</a>
                  <a href="https://open-meteo.com" target="_blank" rel="noopener noreferrer">Open-Meteo (CC BY 4.0)</a>
                </div>
              </div>

              <div class="legal-footer-strip">
                <div class="legal-links">
                  <button type="button" class="legal-chip" @click="emit('open-legal', 'privacy')">
                    {{ t("legal.privacyTab") }}
                  </button>
                  <button type="button" class="legal-chip" @click="emit('open-legal', 'terms')">
                    {{ t("legal.termsTab") }}
                  </button>
                  <button type="button" class="legal-chip" @click="emit('open-legal', 'thanks')">
                    {{ t("legal.thanksTab") }}
                  </button>
                </div>
                <span class="copyright-text">{{ t("guide.copyrightLine") }}</span>
              </div>
            </template>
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
  height: 92dvh;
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
  padding-bottom: max(16px, env(safe-area-inset-bottom));

  @media (min-width: 640px) {
    height: min(670px, 86dvh);
    max-height: 86dvh;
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
    gap: 11px;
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

.guide-tabs-wrap {
  flex-shrink: 0;
  padding: 6px 18px 8px;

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
    font-size: 13px;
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
  gap: 11px;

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
      color: var(--md-on-surface);
      font-size: 13px;
      font-weight: 700;
    }

    span {
      color: var(--md-on-surface-variant);
    }
  }

  .view-icon {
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

    &.areas {
      background: var(--view-areas-container);
      color: var(--view-areas-on-container);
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
    &.medians {
      background: var(--view-medians-container);
      color: var(--view-medians-on-container);
    }
  }
}

.tips-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 11px;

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
      color: var(--md-on-surface);
      font-size: 13px;
      font-weight: 700;
    }

    span {
      color: var(--md-on-surface-variant);
    }
  }

  .tip-icon {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    border-radius: 12px;
    background: var(--md-primary-container);
    color: var(--md-on-primary-container);
    flex-shrink: 0;

    :deep(svg) {
      width: 18px;
      height: 18px;
    }
  }
}

.about-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.stat-tile {
  padding: 10px 8px;
  border-radius: 16px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 2px;

  .stat-value {
    font-family: var(--font-display);
    font-size: 16px;
    font-weight: 800;
    color: var(--md-primary);
    line-height: 1.15;
  }

  .stat-label {
    font-size: 10.5px;
    font-weight: 600;
    color: var(--md-on-surface-variant);
    line-height: 1.2;
  }
}

.arch-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 11px;

  li {
    display: flex;
    align-items: center;
    gap: 12px;
  }

  .tip-icon {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    border-radius: 12px;
    background: var(--md-primary-container);
    color: var(--md-on-primary-container);
    flex-shrink: 0;

    :deep(svg) {
      width: 18px;
      height: 18px;
    }
  }

  div {
    display: flex;
    flex-direction: column;
    gap: 2px;
    min-width: 0;

    strong {
      font-size: 13px;
      font-weight: 700;
      color: var(--md-on-surface);
    }

    span {
      font-size: 12px;
      line-height: 1.4;
      color: var(--md-on-surface-variant);
    }
  }
}

.about-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.about-story {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.46;
  color: var(--md-on-surface-variant);
}

.about-links {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.github-pill,
.author-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 12px;
  border-radius: var(--md-shape-pill);
  font-size: 12px;
  font-weight: 700;
  text-decoration: none;
  transition: transform 150ms var(--md-spring), filter 150ms ease, background-color 150ms ease;

  &:active {
    transform: scale(0.95);
  }
}

.github-pill {
  background: var(--md-primary-container);
  color: var(--md-on-primary-container);

  &:hover {
    filter: brightness(0.96);
  }
}

.author-pill {
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);

  &:hover {
    background: var(--md-surface-container-highest);
  }
}

.attrib-card {
  display: flex;
  flex-direction: column;
  gap: 8px;

  .attrib-links {
    display: flex;
    flex-wrap: wrap;
    gap: 6px 10px;
    font-size: 12px;

    a {
      color: var(--md-primary);
      text-decoration: none;
      font-weight: 600;

      &:hover {
        text-decoration: underline;
      }
    }
  }
}

.legal-footer-strip {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 4px 0 2px;

  .legal-links {
    display: flex;
    flex-wrap: wrap;
    justify-content: center;
    gap: 6px;
  }

  .legal-chip {
    height: 28px;
    padding: 0 11px;
    border-radius: var(--md-shape-pill);
    border: 1px solid var(--md-outline-variant);
    background: var(--md-surface-container);
    color: var(--md-on-surface-variant);
    font-size: 11.5px;
    font-weight: 600;
    cursor: pointer;
    transition: background-color 140ms ease, color 140ms ease, transform 140ms var(--md-spring);

    &:hover {
      background: var(--md-surface-container-high);
      color: var(--md-on-surface);
    }

    &:active {
      transform: scale(0.95);
    }
  }

  .copyright-text {
    font-size: 11px;
    color: var(--md-on-surface-variant);
    text-align: center;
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
