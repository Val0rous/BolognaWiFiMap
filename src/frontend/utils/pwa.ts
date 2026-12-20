import { computed, ref } from "vue";

interface BeforeInstallPromptEvent extends Event {
  prompt(): Promise<void>;
  userChoice: Promise<{ outcome: "accepted" | "dismissed"; platform: string }>;
}

const DISMISS_KEY = "bwfm-pwa-banner-dismissed-at";
const DISMISS_COOLDOWN_MS = 14 * 24 * 60 * 60 * 1000; // 14 days
const ENGAGEMENT_DELAY_MS = 45_000; // Wait 45s of active browsing before nudging with the banner

const deferredPrompt = ref<BeforeInstallPromptEvent | null>(null);
const isStandalone = ref(false);
const isIosSafari = ref(false);
const isDismissed = ref(false);
const hasEngagedLongEnough = ref(false);
export const isInstallModalOpen = ref(false);

function checkStandalone(): boolean {
  if (typeof window === "undefined") return false;
  const mq = window.matchMedia?.("(display-mode: standalone)").matches ?? false;
  const iosStandalone = (window.navigator as { standalone?: boolean }).standalone === true;
  return mq || iosStandalone;
}

function checkIosSafari(): boolean {
  if (typeof navigator === "undefined") return false;
  const ua = navigator.userAgent;
  const isIos =
    /iPad|iPhone|iPod/.test(ua) ||
    (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
  const isSafari = /Safari/.test(ua) && !/CriOS|FxiOS|EdgiOS|OPiOS/.test(ua);
  return isIos && isSafari;
}

function checkDismissed(): boolean {
  try {
    const raw = localStorage.getItem(DISMISS_KEY);
    if (!raw) return false;
    const ts = Number.parseInt(raw, 10);
    return Number.isFinite(ts) && Date.now() - ts < DISMISS_COOLDOWN_MS;
  } catch {
    return false;
  }
}

export const canInstallNative = computed(() => deferredPrompt.value !== null && !isStandalone.value);

export const showIosInstallHint = computed(
  () => isIosSafari.value && !isStandalone.value && !deferredPrompt.value
);

/**
 * Visible persistently in the TopBar whenever the user is in a regular browser tab
 * and the app can be installed (Android/Desktop native prompt OR iOS Safari Add to Home Screen).
 */
export const canShowInstallButton = computed(
  () => !isStandalone.value && (canInstallNative.value || showIosInstallHint.value)
);

/**
 * Floating mild-nudge banner shown only AFTER the user has actively browsed for ~45s,
 * is not already installed, hasn't dismissed within 14 days, and isn't already viewing InstallModal.
 */
export const showInstallBanner = computed(
  () =>
    hasEngagedLongEnough.value &&
    !isStandalone.value &&
    !isDismissed.value &&
    !isInstallModalOpen.value &&
    (canInstallNative.value || showIosInstallHint.value)
);

export function openInstallModal(): void {
  isInstallModalOpen.value = true;
}

export function closeInstallModal(): void {
  isInstallModalOpen.value = false;
}

export function dismissInstallBanner(): void {
  isDismissed.value = true;
  try {
    localStorage.setItem(DISMISS_KEY, String(Date.now()));
  } catch {
    // Ignore storage errors
  }
}

export function triggerInstallAction(): void {
  // Always show our M3E Install dialog/bottom sheet explaining benefits first
  openInstallModal();
}

export async function promptPwaInstall(): Promise<boolean> {
  const evt = deferredPrompt.value;
  if (!evt) return false;
  try {
    await evt.prompt();
    const { outcome } = await evt.userChoice;
    deferredPrompt.value = null;
    if (outcome === "accepted") {
      isStandalone.value = true;
      isInstallModalOpen.value = false;
      return true;
    }
    dismissInstallBanner();
    return false;
  } catch {
    return false;
  }
}

export function initPwaInstall(): void {
  if (typeof window === "undefined") return;

  isStandalone.value = checkStandalone();
  isIosSafari.value = checkIosSafari();
  isDismissed.value = checkDismissed();

  // Track ~45s of active foreground usage before showing the polite install banner
  if (!isStandalone.value && !isDismissed.value) {
    let accumulatedMs = 0;
    let lastTick = Date.now();
    const timer = window.setInterval(() => {
      const now = Date.now();
      if (!document.hidden) {
        accumulatedMs += now - lastTick;
      }
      lastTick = now;
      if (accumulatedMs >= ENGAGEMENT_DELAY_MS) {
        hasEngagedLongEnough.value = true;
        window.clearInterval(timer);
      }
    }, 3_000);
  }

  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault();
    deferredPrompt.value = e as BeforeInstallPromptEvent;
  });

  window.addEventListener("appinstalled", () => {
    deferredPrompt.value = null;
    isStandalone.value = true;
    isInstallModalOpen.value = false;
  });

  // Register Service Worker only in production so Vite HMR in local dev stays untouched
  if (import.meta.env.PROD && "serviceWorker" in navigator) {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("/sw.js").catch((err) => {
        console.warn("Service worker registration failed:", err);
      });
    });
  }
}
