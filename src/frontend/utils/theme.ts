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
export const isBottomSheetSurfaceActive = ref<boolean>(false);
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
    const sheetOpen = isBottomSheetSurfaceActive.value;
    document.documentElement.dataset["theme"] = dark ? "dark" : "light";
    document.documentElement.style.colorScheme = dark ? "dark" : "light";

    // Match Android system bars / gesture navigation pill seamlessly:
    // - When a bottom sheet/modal is open: exact bottom sheet surface color
    // - Otherwise: clean app canvas tone (lets Android edge-to-edge keep the pill area immersive, never red)
    const barColor = sheetOpen
      ? dark
        ? "#181b22"
        : "#f8f9fd"
      : dark
        ? "#111318"
        : "#f8f9fc";

    let meta =
      document.getElementById("theme-color-meta") as HTMLMetaElement | null ??
      document.querySelector<HTMLMetaElement>('meta[name="theme-color"]');
    if (!meta) {
      meta = document.createElement("meta");
      meta.id = "theme-color-meta";
      meta.name = "theme-color";
      document.head.appendChild(meta);
    }
    meta.content = barColor;
  });
}
