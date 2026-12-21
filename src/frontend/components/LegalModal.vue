<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from "vue";
import BrandMark from "@/components/BrandMark.vue";
import IconClose from "@/components/icons/IconClose.vue";
import { t } from "@/i18n";
import { useSwipeDismiss } from "@/utils/useSwipeDismiss";

export type LegalTab = "privacy" | "terms" | "thanks";

const props = defineProps<{
  open: boolean;
  tab: LegalTab;
}>();

const emit = defineEmits<{
  close: [];
  "update:tab": [tab: LegalTab];
}>();

const bodyRef = ref<HTMLElement | null>(null);
const { swipeStyle, swipeListeners } = useSwipeDismiss(() => emit("close"), ".legal-body", 640);

watch(
  () => props.tab,
  () => {
    if (bodyRef.value) bodyRef.value.scrollTop = 0;
  }
);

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
    <Transition name="legal-modal">
      <div
        v-if="open"
        class="legal-backdrop"
        role="dialog"
        aria-modal="true"
        :aria-label="t('legal.title')"
        @click.self="emit('close')"
      >
        <div class="legal-surface" :style="swipeStyle" v-on="swipeListeners">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <div class="legal-header">
            <div class="legal-title-row">
              <BrandMark :size="26" />
              <h2>{{ t("legal.title") }}</h2>
            </div>
            <button class="close-btn" :aria-label="t('sheet.close')" @click="emit('close')">
              <IconClose />
            </button>
          </div>

          <div class="legal-tabs-wrap">
            <div class="segmented-group" role="tablist">
              <button
                type="button"
                role="tab"
                :aria-selected="tab === 'privacy'"
                class="seg-btn"
                :class="{ active: tab === 'privacy' }"
                @click="emit('update:tab', 'privacy')"
              >
                {{ t("legal.privacyTab") }}
              </button>
              <button
                type="button"
                role="tab"
                :aria-selected="tab === 'terms'"
                class="seg-btn"
                :class="{ active: tab === 'terms' }"
                @click="emit('update:tab', 'terms')"
              >
                {{ t("legal.termsTab") }}
              </button>
              <button
                type="button"
                role="tab"
                :aria-selected="tab === 'thanks'"
                class="seg-btn"
                :class="{ active: tab === 'thanks' }"
                @click="emit('update:tab', 'thanks')"
              >
                {{ t("legal.thanksTab") }}
              </button>
            </div>
          </div>

          <div ref="bodyRef" class="legal-body">
            <!-- Privacy Policy -->
            <template v-if="tab === 'privacy'">
              <div class="legal-intro-row">
                <h3>{{ t("legal.privacyTitle") }}</h3>
                <span class="updated-chip">{{ t("legal.privacyUpdated") }}</span>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.privacyZeroTitle") }}</span>
                <p>{{ t("legal.privacyZeroBody") }}</p>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.privacyLocalTitle") }}</span>
                <p>{{ t("legal.privacyLocalBody") }}</p>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.privacyEdgeTitle") }}</span>
                <p>{{ t("legal.privacyEdgeBody") }}</p>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.privacyDataTitle") }}</span>
                <p>{{ t("legal.privacyDataBody") }}</p>
              </div>
            </template>

            <!-- Terms & Copyright License -->
            <template v-else-if="tab === 'terms'">
              <div class="legal-intro-row">
                <h3>{{ t("legal.termsTitle") }}</h3>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.termsLicenseTitle") }}</span>
                <p>{{ t("legal.termsLicenseBody") }}</p>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.termsDisclaimerTitle") }}</span>
                <p>{{ t("legal.termsDisclaimerBody") }}</p>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.termsThirdPartyTitle") }}</span>
                <p>{{ t("legal.termsThirdPartyBody") }}</p>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.termsContactTitle") }}</span>
                <p>{{ t("legal.termsContactBody") }}</p>
                <a
                  class="issues-pill"
                  href="https://github.com/Val0rous/BolognaWiFiMap/issues"
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  <svg width="15" height="15" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                    <path
                      d="M12 .5A11.5 11.5 0 0 0 .5 12c0 5.08 3.29 9.39 7.86 10.91.58.11.79-.25.79-.56 0-.28-.01-1.02-.02-2-3.2.7-3.88-1.54-3.88-1.54-.52-1.33-1.28-1.69-1.28-1.69-1.05-.72.08-.7.08-.7 1.16.08 1.77 1.19 1.77 1.19 1.03 1.77 2.7 1.26 3.36.96.1-.75.4-1.26.73-1.55-2.55-.29-5.24-1.28-5.24-5.68 0-1.26.45-2.29 1.19-3.1-.12-.29-.52-1.46.11-3.05 0 0 .97-.31 3.18 1.18a11.1 11.1 0 0 1 5.79 0c2.2-1.49 3.17-1.18 3.17-1.18.63 1.59.23 2.76.11 3.05.74.81 1.19 1.84 1.19 3.1 0 4.41-2.69 5.39-5.25 5.67.41.36.78 1.07.78 2.15 0 1.55-.01 2.8-.01 3.18 0 .31.21.68.8.56A11.5 11.5 0 0 0 23.5 12 11.5 11.5 0 0 0 12 .5Z"
                    />
                  </svg>
                  <span>{{ t("legal.openGithubIssues") }}</span>
                </a>
              </div>
            </template>

            <!-- Thank You & Acknowledgements -->
            <template v-else>
              <div class="legal-intro-row">
                <h3>{{ t("legal.thanksTitle") }}</h3>
              </div>
              <p class="thanks-intro">{{ t("legal.thanksIntro") }}</p>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.thanksOpenDataTitle") }}</span>
                <p>{{ t("legal.thanksOpenDataBody") }}</p>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.thanksMapsTitle") }}</span>
                <p>{{ t("legal.thanksMapsBody") }}</p>
              </div>

              <div class="legal-card">
                <span class="card-heading">{{ t("legal.thanksEcosystemTitle") }}</span>
                <p>{{ t("legal.thanksEcosystemBody") }}</p>
              </div>
            </template>
          </div>

          <div class="legal-footer">
            <button class="done-btn" @click="emit('close')">
              {{ t("legal.thanksClose") }}
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style lang="scss" scoped>
.legal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 65;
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

.legal-surface {
  width: 100%;
  height: min(640px, 86dvh);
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
    max-width: 500px;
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

.legal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 18px 6px;

  @media (min-width: 640px) {
    padding-top: 18px;
  }

  .legal-title-row {
    display: flex;
    align-items: center;
    gap: 10px;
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

.legal-tabs-wrap {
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
    padding: 0 8px;
    border-radius: var(--md-shape-pill);
    border: none;
    background: transparent;
    color: var(--md-on-surface-variant);
    font-size: 12px;
    font-weight: 600;
    white-space: nowrap;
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

.legal-body {
  padding: 4px 18px 8px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  overflow-y: auto;
  min-height: 0;
  flex: 1 1 auto;
}

.legal-intro-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 6px;

  h3 {
    margin: 0;
    font-family: var(--font-display);
    font-size: 15.5px;
    font-weight: 700;
    color: var(--md-on-surface);
  }

  .updated-chip {
    font-size: 11px;
    font-weight: 600;
    padding: 3px 9px;
    border-radius: var(--md-shape-pill);
    background: var(--md-surface-container-high);
    color: var(--md-on-surface-variant);
  }
}

.thanks-intro {
  margin: 0;
  font-size: 13px;
  line-height: 1.48;
  color: var(--md-on-surface-variant);
}

.legal-card {
  padding: 12px 14px;
  border-radius: 20px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);
  display: flex;
  flex-direction: column;
  gap: 6px;

  .card-heading {
    font-size: 11.5px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.04em;
    color: var(--md-primary);
  }

  p {
    margin: 0;
    font-size: 12.8px;
    line-height: 1.48;
    color: var(--md-on-surface-variant);
  }
}

.issues-pill {
  align-self: flex-start;
  margin-top: 4px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 13px;
  border-radius: var(--md-shape-pill);
  background: var(--md-primary-container);
  color: var(--md-on-primary-container);
  font-size: 12px;
  font-weight: 700;
  text-decoration: none;
  transition: transform 150ms var(--md-spring), filter 150ms ease;

  &:hover {
    filter: brightness(0.96);
  }

  &:active {
    transform: scale(0.95);
  }
}

.legal-footer {
  flex-shrink: 0;
  padding: 10px 18px 0;
}

.done-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 44px;
  height: 44px;
  border-radius: var(--md-shape-pill);
  border: none;
  background: var(--md-primary-container);
  color: var(--md-on-primary-container);
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
  transition: transform 160ms var(--md-spring), filter 150ms ease;

  &:hover {
    filter: brightness(0.96);
  }

  &:active {
    transform: scale(0.97);
  }
}

.legal-modal-enter-active,
.legal-modal-leave-active {
  transition: opacity 200ms var(--md-emphasized);

  .legal-surface {
    transition: transform 280ms var(--md-spring), opacity 200ms var(--md-emphasized);
  }
}

.legal-modal-enter-from,
.legal-modal-leave-to {
  opacity: 0;

  .legal-surface {
    opacity: 0;
    transform: translateY(28px) scale(0.97);
  }
}
</style>
