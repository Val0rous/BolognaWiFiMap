<script setup lang="ts">
import IconClose from "@/components/icons/IconClose.vue";
import {
  canInstallNative,
  dismissInstallBanner,
  promptPwaInstall,
  showInstallBanner,
  showIosInstallHint,
} from "@/utils/pwa";
import { t } from "@/i18n";
</script>

<template>
  <Transition name="install-banner">
    <aside
      v-if="showInstallBanner"
      class="pwa-banner"
      role="region"
      :aria-label="t('pwa.installTitle')"
    >
      <img class="pwa-icon" src="/icons/icon-192.png" alt="" width="38" height="38" />

      <div class="pwa-copy">
        <span class="pwa-title">{{ t("pwa.installTitle") }}</span>
        <span v-if="showIosInstallHint" class="pwa-subtitle">
          {{ t("pwa.iosHint") }}
        </span>
        <span v-else class="pwa-subtitle">
          {{ t("pwa.installDesc") }}
        </span>
      </div>

      <div class="pwa-actions">
        <button
          v-if="canInstallNative"
          class="install-btn"
          @click="promptPwaInstall"
        >
          {{ t("pwa.installBtn") }}
        </button>

        <button
          class="dismiss-btn"
          :aria-label="t('pwa.dismiss')"
          :title="t('pwa.dismiss')"
          @click="dismissInstallBanner"
        >
          <IconClose />
        </button>
      </div>
    </aside>
  </Transition>
</template>

<style lang="scss" scoped>
.pwa-banner {
  position: fixed;
  top: calc(var(--topbar-height) + 12px);
  left: 50%;
  transform: translateX(-50%);
  z-index: 26;
  width: min(420px, calc(100vw - 124px));
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px 8px 10px;
  border-radius: 20px;
  background: var(--md-surface-container-low);
  backdrop-filter: blur(20px) saturate(1.45);
  -webkit-backdrop-filter: blur(20px) saturate(1.45);
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-dock);
  color: var(--md-on-surface);

  @media (max-width: 599px) {
    left: 12px;
    right: 64px;
    transform: none;
    width: auto;
  }
}

.pwa-icon {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  flex-shrink: 0;
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.22);
}

.pwa-copy {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
  flex: 1;

  .pwa-title {
    font-family: var(--font-display);
    font-size: 13px;
    font-weight: 700;
    line-height: 1.2;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .pwa-subtitle {
    font-size: 11.5px;
    line-height: 1.25;
    color: var(--md-on-surface-variant);
  }
}

.pwa-actions {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.install-btn {
  height: 32px;
  padding: 0 14px;
  border-radius: var(--md-shape-pill);
  border: none;
  background: var(--md-primary);
  color: var(--md-on-primary);
  font-size: 12.5px;
  font-weight: 700;
  cursor: pointer;
  transition: transform 150ms var(--md-spring), filter 150ms ease;

  &:hover {
    filter: brightness(1.06);
  }

  &:active {
    transform: scale(0.95);
  }
}

.dismiss-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  border: none;
  background: var(--md-surface-container-high);
  color: var(--md-on-surface);
  cursor: pointer;
  transition: background-color 140ms ease, transform 140ms var(--md-spring);

  :deep(svg) {
    width: 16px;
    height: 16px;
  }

  &:hover {
    background: var(--md-surface-container-highest);
  }

  &:active {
    transform: scale(0.92);
  }
}

.install-banner-enter-active,
.install-banner-leave-active {
  transition: opacity 200ms var(--md-emphasized), transform 260ms var(--md-spring);
}

.install-banner-enter-from,
.install-banner-leave-to {
  opacity: 0;
  transform: translate(-50%, -14px) scale(0.96);

  @media (max-width: 599px) {
    transform: translateY(-14px) scale(0.96);
  }
}
</style>
