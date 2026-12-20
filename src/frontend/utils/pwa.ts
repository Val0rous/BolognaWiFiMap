import { computed, ref } from "vue";

interface BeforeInstallPromptEvent extends Event {
  prompt(): Promise<void>;
  userChoice: Promise<{ outcome: "accepted" | "dismissed"; platform: string }>;
}

const DISMISS_KEY = "bwfm-pwa-banner-dismissed-at";
const DISMISS_COOLDOWN_MS = 14 * 24 * 60 * 60 * 1000; // 14 days

const deferredPrompt = ref<BeforeInstallPromptEvent | null>(null);
const isStandalone = ref(false);
const isIosSafari = ref(false);
const isDismissed = ref(false);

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

export const showInstallBanner = computed(
  () => !isStandalone.value && !isDismissed.value && (canInstallNative.value || showIosInstallHint.value)
);

/**
 * Visible persistently in the TopBar whenever the user is in a regular browser tab
 * and the app can be installed (Android/Desktop native prompt OR iOS Safari Add to Home Screen).
 */
export const canShowInstallButton = computed(
  () => !isStandalone.value && (canInstallNative.value || showIosInstallHint.value)
);

export function dismissInstallBanner(): void {
  isDismissed.value = true;
  try {
    localStorage.setItem(DISMISS_KEY, String(Date.now()));
  } catch {
    // Ignore storage errors
  }
}

export async function triggerInstallAction(): Promise<void> {
  if (canInstallNative.value) {
    await promptPwaInstall();
    return;
  }
  // iOS Safari: re-open the install instructions banner even if dismissed previously
  isDismissed.value = false;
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

  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault();
    deferredPrompt.value = e as BeforeInstallPromptEvent;
  });

  window.addEventListener("appinstalled", () => {
    deferredPrompt.value = null;
    isStandalone.value = true;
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
