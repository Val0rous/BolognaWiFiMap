import { computed, reactive, watch } from "vue";

export type DataDisplayMode = "raw" | "interpolated";
export type TimeScrubMode = "continuous" | "discrete";
export type MovementPathMode = "arteries" | "hybrid" | "arcs";
export type TimelapseSpeed = 0.5 | 1 | 2;

export interface AppSettings {
  dataMode: DataDisplayMode;
  timeScrubMode: TimeScrubMode;
  movementPathMode: MovementPathMode;
  fullStreetWidth: boolean;
  skyline3d: boolean;
  ambientAnimations: boolean;
  timelapseSpeed: TimelapseSpeed;
}

const STORAGE_KEY = "bologna-wifi-map-settings";

function loadSettings(): AppSettings {
  const defaults: AppSettings = {
    dataMode: "interpolated",
    timeScrubMode: "continuous",
    movementPathMode: "arteries",
    fullStreetWidth: true,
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
      timeScrubMode: parsed.timeScrubMode === "discrete" ? "discrete" : "continuous",
      movementPathMode:
        parsed.movementPathMode === "hybrid" || parsed.movementPathMode === "arcs"
          ? parsed.movementPathMode
          : "arteries",
      fullStreetWidth: parsed.fullStreetWidth !== false,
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

/**
 * True only when BOTH Interpolated data transitions AND Continuous time scrubbing are active.
 * When false (Raw mode OR Discrete hours setting), all time pickers and scrubbers snap strictly to HH:00.
 */
export const isContinuousTime = computed(
  () => settings.dataMode === "interpolated" && settings.timeScrubMode === "continuous"
);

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
