import { reactive, watch } from "vue";

export type DataDisplayMode = "raw" | "interpolated";
export type TimelapseSpeed = 0.5 | 1 | 2;

export interface AppSettings {
  dataMode: DataDisplayMode;
  skyline3d: boolean;
  ambientAnimations: boolean;
  timelapseSpeed: TimelapseSpeed;
}

const STORAGE_KEY = "bologna-wifi-map-settings";

function loadSettings(): AppSettings {
  const defaults: AppSettings = {
    dataMode: "interpolated",
    skyline3d: false,
    ambientAnimations: true,
    timelapseSpeed: 1,
  };
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return defaults;
    const parsed = JSON.parse(raw) as Partial<AppSettings>;
    return {
      dataMode: parsed.dataMode === "raw" ? "raw" : "interpolated",
      skyline3d: Boolean(parsed.skyline3d),
      ambientAnimations: parsed.ambientAnimations !== false,
      timelapseSpeed:
        parsed.timelapseSpeed === 0.5 || parsed.timelapseSpeed === 2
          ? parsed.timelapseSpeed
          : 1,
    };
  } catch {
    return defaults;
  }
}

export const settings = reactive<AppSettings>(loadSettings());

watch(
  settings,
  (val) => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(val));
    } catch {
      // Ignore storage write errors
    }
  },
  { deep: true }
);
