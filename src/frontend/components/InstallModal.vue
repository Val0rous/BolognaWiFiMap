<script setup lang="ts">
import { onBeforeUnmount, onMounted } from "vue";
import BrandMark from "@/components/BrandMark.vue";
import IconClose from "@/components/icons/IconClose.vue";
import {
  canInstallNative,
  closeInstallModal,
  dismissInstallBanner,
  isInstallModalOpen,
  promptPwaInstall,
  showIosInstallHint,
} from "@/utils/pwa";
import { t } from "@/i18n";

const handleMaybeLater = () => {
  dismissInstallBanner();
  closeInstallModal();
};

const onKeydown = (e: KeyboardEvent) => {
  if (e.key === "Escape" && isInstallModalOpen.value) {
    closeInstallModal();
  }
};

onMounted(() => window.addEventListener("keydown", onKeydown));
onBeforeUnmount(() => window.removeEventListener("keydown", onKeydown));
</script>

<template>
  <Teleport to="body">
    <Transition name="install-modal">
      <div
        v-if="isInstallModalOpen"
        class="install-backdrop"
        role="dialog"
        aria-modal="true"
        :aria-label="t('pwa.modalTitle')"
        @click.self="closeInstallModal"
      >
        <div class="install-surface">
          <div class="sheet-handle-row">
            <span class="sheet-handle" />
          </div>

          <div class="install-header">
            <div class="install-title-row">
              <BrandMark :size="30" />
              <h2>{{ t("pwa.modalTitle") }}</h2>
            </div>
            <button class="close-btn" :aria-label="t('sheet.close')" @click="closeInstallModal">
              <IconClose />
            </button>
          </div>

          <div class="install-body">
            <p class="install-subtitle">{{ t("pwa.modalSubtitle") }}</p>

            <!-- Benefits card -->
            <div class="install-card">
              <span class="card-heading">{{ t("pwa.benefitsTitle") }}</span>
              <ul class="benefits-list">
                <li>
                  <span class="benefit-icon" aria-hidden="true">
                    <!-- Fullscreen / standalone icon -->
                    <svg viewBox="0 -960 960 960" fill="currentColor">
                      <path
                        d="M120-120v-200h80v120h120v80H120Zm520 0v-80h120v-120h80v200H640ZM120-640v-200h200v80H200v120h-80Zm640 0v-120H640v-80h200v200h-80Z"
                      />
                    </svg>
                  </span>
                  <div>
                    <strong>{{ t("pwa.benefitFullscreenTitle") }}</strong>
                    <span>{{ t("pwa.benefitFullscreenDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="benefit-icon" aria-hidden="true">
                    <!-- Fast / offline cache bolt icon -->
                    <svg viewBox="0 -960 960 960" fill="currentColor">
                      <path
                        d="m280-80 160-300-320-40 480-460h80L520-580l320 40L360-80h-80Z"
                      />
                    </svg>
                  </span>
                  <div>
                    <strong>{{ t("pwa.benefitCacheTitle") }}</strong>
                    <span>{{ t("pwa.benefitCacheDesc") }}</span>
                  </div>
                </li>
                <li>
                  <span class="benefit-icon" aria-hidden="true">
                    <!-- Auto updates sync icon -->
                    <svg viewBox="0 -960 960 960" fill="currentColor">
                      <path
                        d="M480-160q-134 0-227-93t-93-227q0-134 93-227t227-93q69 0 132 28.5T720-690v-110h80v280H520v-80h168q-32-56-87.5-88T480-720q-100 0-170 70t-70 170q0 100 70 170t170 70q77 0 139-44t87-116h84q-28 106-114 173t-196 67Z"
                      />
                    </svg>
                  </span>
                  <div>
                    <strong>{{ t("pwa.benefitUpdatesTitle") }}</strong>
                    <span>{{ t("pwa.benefitUpdatesDesc") }}</span>
                  </div>
                </li>
              </ul>
            </div>

            <!-- Extensible install options stack (ready for future GitHub Releases Android APK / iOS IPA cards) -->
            <div class="install-options">
              <span class="options-heading">{{ t("pwa.optionsTitle") }}</span>

              <div class="option-card primary-option">
                <div class="option-top">
                  <div class="option-title-group">
                    <span class="option-title">{{ t("pwa.pwaOptionTitle") }}</span>
                    <span class="option-badge">{{ t("pwa.pwaOptionBadge") }}</span>
                  </div>
                  <span class="option-desc">{{ t("pwa.pwaOptionDesc") }}</span>
                </div>

                <!-- Chromium / Android / Desktop native PWA install trigger -->
                <button
                  v-if="canInstallNative"
                  class="pwa-cta-btn"
                  @click="promptPwaInstall"
                >
                  <svg width="18" height="18" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
                    <path
                      d="M480-320 280-520l56-58 104 104v-326h80v326l104-104 56 58-200 200ZM240-160q-33 0-56.5-23.5T160-240v-120h80v120h480v-120h80v120q0 33-23.5 56.5T720-160H240Z"
                    />
                  </svg>
                  <span>{{ t("pwa.pwaInstallCta") }}</span>
                </button>

                <!-- iOS Safari step-by-step instructions -->
                <ol v-else-if="showIosInstallHint" class="ios-steps">
                  <li>
                    <span class="step-num">1</span>
                    <span>{{ t("pwa.iosStep1") }}</span>
                  </li>
                  <li>
                    <span class="step-num">2</span>
                    <span>{{ t("pwa.iosStep2") }}</span>
                  </li>
                </ol>

                <!-- Generic fallback for other browsers -->
                <p v-else class="generic-hint">{{ t("pwa.genericBrowserHint") }}</p>
              </div>

              <!--
                Future native downloads (GitHub Releases) slot cleanly right here as sibling `.option-card` rows:
                - Android (.apk) -> https://github.com/Val0rous/BolognaWiFiMap/releases/latest
                - iOS (.ipa)     -> https://github.com/Val0rous/BolognaWiFiMap/releases/latest
              -->
            </div>
          </div>

          <div class="install-footer">
            <button class="later-btn" @click="handleMaybeLater">
              {{ t("pwa.maybeLater") }}
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style lang="scss" scoped>
.install-backdrop {
  position: fixed;
  inset: 0;
  z-index: 65;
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

.install-surface {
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
    padding-bottom: 18px;
  }
}

.sheet-handle-row {
  display: flex;
  justify-content: center;
  padding: 10px 0 2px;
  flex-shrink: 0;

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

.install-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 18px 6px;
  flex-shrink: 0;

  @media (min-width: 640px) {
    padding-top: 18px;
  }

  .install-title-row {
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
    flex-shrink: 0;

    &:hover {
      background: var(--md-surface-container-highest);
    }
  }
}

.install-body {
  padding: 4px 18px 8px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  overflow-y: auto;
  min-height: 0;
  flex: 1 1 auto;
}

.install-subtitle {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.46;
  color: var(--md-on-surface-variant);
}

.install-card {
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
    margin-bottom: 10px;
  }
}

.benefits-list {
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
      font-size: 12.5px;
      line-height: 1.4;
      min-width: 0;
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

  .benefit-icon {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    border-radius: 12px;
    background: var(--md-primary-container);
    color: var(--md-on-primary-container);
    flex-shrink: 0;

    svg {
      width: 18px;
      height: 18px;
    }
  }
}

.install-options {
  display: flex;
  flex-direction: column;
  gap: 8px;

  .options-heading {
    font-size: 11.5px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.04em;
    color: var(--md-on-surface-variant);
    padding-left: 4px;
  }
}

.option-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 14px;
  border-radius: 20px;
  background: var(--md-surface-container);
  border: 1px solid var(--md-outline-variant);

  &.primary-option {
    border-color: color-mix(in srgb, var(--md-primary) 42%, var(--md-outline-variant));
  }

  .option-top {
    display: flex;
    flex-direction: column;
    gap: 3px;
  }

  .option-title-group {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .option-title {
    font-family: var(--font-display);
    font-size: 15px;
    font-weight: 700;
    color: var(--md-on-surface);
  }

  .option-badge {
    padding: 2px 8px;
    border-radius: var(--md-shape-pill);
    background: var(--md-primary-container);
    color: var(--md-on-primary-container);
    font-size: 10.5px;
    font-weight: 700;
  }

  .option-desc {
    font-size: 12.5px;
    line-height: 1.4;
    color: var(--md-on-surface-variant);
  }
}

.pwa-cta-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 100%;
  min-height: 44px;
  height: 44px;
  border-radius: var(--md-shape-pill);
  border: none;
  background: var(--md-primary);
  color: var(--md-on-primary);
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
  transition: transform 160ms var(--md-spring), filter 150ms ease;

  &:hover {
    filter: brightness(1.06);
  }

  &:active {
    transform: scale(0.97);
  }
}

.ios-steps {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;

  li {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 8px 10px;
    border-radius: 14px;
    background: var(--md-surface-container-high);
    font-size: 12.5px;
    font-weight: 600;
    color: var(--md-on-surface);
  }

  .step-num {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 22px;
    height: 22px;
    border-radius: 50%;
    background: var(--md-primary);
    color: var(--md-on-primary);
    font-size: 11.5px;
    font-weight: 800;
    flex-shrink: 0;
  }
}

.generic-hint {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.4;
  color: var(--md-on-surface-variant);
}

.install-footer {
  flex-shrink: 0;
  padding: 10px 18px 0;

  .later-btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 100%;
    min-height: 42px;
    height: 42px;
    border-radius: var(--md-shape-pill);
    border: none;
    background: var(--md-surface-container-high);
    color: var(--md-on-surface);
    font-size: 13.5px;
    font-weight: 700;
    cursor: pointer;
    transition: background-color 140ms ease, transform 150ms var(--md-spring);

    &:hover {
      background: var(--md-surface-container-highest);
    }

    &:active {
      transform: scale(0.97);
    }
  }
}

.install-modal-enter-active,
.install-modal-leave-active {
  transition: opacity 200ms var(--md-emphasized);

  .install-surface {
    transition: transform 280ms var(--md-spring), opacity 200ms var(--md-emphasized);
  }
}

.install-modal-enter-from,
.install-modal-leave-to {
  opacity: 0;

  .install-surface {
    opacity: 0;
    transform: translateY(28px) scale(0.97);
  }
}
</style>
