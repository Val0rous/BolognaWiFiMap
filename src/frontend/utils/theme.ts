import { computed, ref, watchEffect } from "vue";
import { usePreferredDark } from "@vueuse/core";

export type ThemeMode = "system" | "light" | "dark";

const STORAGE_KEY = "bologna-wifi-map-theme";

function loadInitialMode(): ThemeMode {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved === "light" || saved === "dark" || saved === "system") {
      return saved;
    }
  } catch {
    // Ignore storage access errors
  }
  return "system";
}

export const themeMode = ref<ThemeMode>(loadInitialMode());
const prefersDark = usePreferredDark();

export const isDark = computed<boolean>(() => {
  if (themeMode.value === "dark") return true;
  if (themeMode.value === "light") return false;
  return prefersDark.value;
});

export function setThemeMode(mode: ThemeMode): void {
  themeMode.value = mode;
  try {
    localStorage.setItem(STORAGE_KEY, mode);
  } catch {
    // Ignore storage errors
  }
}

export function cycleThemeMode(): void {
  const order: ThemeMode[] = ["system", "light", "dark"];
  const idx = order.indexOf(themeMode.value);
  setThemeMode(order[(idx + 1) % order.length] ?? "system");
}

export function initThemeSync(): void {
  watchEffect(() => {
    const dark = isDark.value;
    document.documentElement.dataset["theme"] = dark ? "dark" : "light";
    document.documentElement.style.colorScheme = dark ? "dark" : "light";

    // Sync PWA browser / status bar theme-color dynamically on theme toggle
    let meta = document.querySelector<HTMLMetaElement>('meta[name="theme-color"]:not([media])');
    if (!meta) {
      meta = document.createElement("meta");
      meta.name = "theme-color";
      document.head.appendChild(meta);
    }
    meta.content = dark ? "#111318" : "#f8f9fc";
  });
}
