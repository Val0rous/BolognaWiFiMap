import { computed, reactive, watch } from "vue";
import Maps, { type MapsType } from "@/utils/maps";

export type DataDisplayMode = "raw" | "interpolated";
export type TimeScrubMode = "continuous" | "discrete";
export type MovementPathMode = "arteries" | "hybrid" | "arcs";
export type TimelapseSpeed = 0.5 | 1 | 2;

export interface SavedMapCamera {
  lat: number;
  lon: number;
  zoom: number;
}

export interface AppSettings {
  mapStyle: MapsType;
  use24HourTime: boolean;
  useFeelsLikeTemp: boolean;
  showFeelsLikeTilde: boolean;
  dataMode: DataDisplayMode;
  timeScrubMode: TimeScrubMode;
  movementPathMode: MovementPathMode;
  fullStreetWidth: boolean;
  showPlaceLabels: boolean;
  skyline3d: boolean;
  ambientAnimations: boolean;
  timelapseSpeed: TimelapseSpeed;
}

/** Detect whether the user's browser/OS locale defaults to a 24-hour clock. */
export function detectLocal24HourClock(): boolean {
  try {
    const resolved = new Intl.DateTimeFormat(undefined, { hour: "numeric" }).resolvedOptions();
    if (resolved.hourCycle) {
      return resolved.hourCycle === "h23" || resolved.hourCycle === "h24";
    }
    if (typeof resolved.hour12 === "boolean") {
      return !resolved.hour12;
    }
  } catch {
    // Fallback to 24h
  }
  return true;
}

const STORAGE_KEY = "bologna-wifi-map-settings";
const CAMERA_STORAGE_KEY = "bologna-wifi-map-camera";

const DEFAULT_CAMERA: SavedMapCamera = { lat: 44.4949, lon: 11.3426, zoom: 12.6 };

export function loadSavedMapCamera(): SavedMapCamera {
  try {
    const raw = localStorage.getItem(CAMERA_STORAGE_KEY);
    if (!raw) return { ...DEFAULT_CAMERA };
    const parsed = JSON.parse(raw) as Partial<SavedMapCamera>;
    const lat = Number(parsed.lat);
    const lon = Number(parsed.lon);
    const zoom = Number(parsed.zoom);
    if (!Number.isFinite(lat) || !Number.isFinite(lon) || !Number.isFinite(zoom)) {
      return { ...DEFAULT_CAMERA };
    }
    return {
      lat: Math.min(44.63, Math.max(44.37, lat)),
      lon: Math.min(11.57, Math.max(11.13, lon)),
      zoom: Math.min(19.0, Math.max(10.5, zoom)),
    };
  } catch {
    return { ...DEFAULT_CAMERA };
  }
}

export function saveMapCamera(lat: number, lon: number, zoom: number): void {
  if (!Number.isFinite(lat) || !Number.isFinite(lon) || !Number.isFinite(zoom)) return;
  try {
    const payload: SavedMapCamera = {
      lat: Math.round(Math.min(44.63, Math.max(44.37, lat)) * 100_000) / 100_000,
      lon: Math.round(Math.min(11.57, Math.max(11.13, lon)) * 100_000) / 100_000,
      zoom: Math.round(Math.min(19.0, Math.max(10.5, zoom)) * 100) / 100,
    };
    localStorage.setItem(CAMERA_STORAGE_KEY, JSON.stringify(payload));
  } catch {
    // Ignore storage write errors
  }
}

function loadSettings(): AppSettings {
  const local24h = detectLocal24HourClock();
  const defaults: AppSettings = {
    mapStyle: Maps.Default,
    use24HourTime: local24h,
    useFeelsLikeTemp: false,
    showFeelsLikeTilde: true,
    dataMode: "interpolated",
    timeScrubMode: "continuous",
    movementPathMode: "arteries",
    fullStreetWidth: true,
    showPlaceLabels: true,
    skyline3d: false,
    ambientAnimations: true,
    timelapseSpeed: 1,
  };
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return defaults;
    const parsed = JSON.parse(raw) as Partial<AppSettings>;
    return {
      mapStyle:
        parsed.mapStyle === Maps.Satellite || parsed.mapStyle === Maps.Terrain
          ? parsed.mapStyle
          : Maps.Default,
      use24HourTime:
        typeof parsed.use24HourTime === "boolean" ? parsed.use24HourTime : local24h,
      useFeelsLikeTemp: Boolean(parsed.useFeelsLikeTemp),
      showFeelsLikeTilde: parsed.showFeelsLikeTilde !== false,
      dataMode: parsed.dataMode === "raw" ? "raw" : "interpolated",
      timeScrubMode: parsed.timeScrubMode === "discrete" ? "discrete" : "continuous",
      movementPathMode:
        parsed.movementPathMode === "hybrid" || parsed.movementPathMode === "arcs"
          ? parsed.movementPathMode
          : "arteries",
      fullStreetWidth: parsed.fullStreetWidth !== false,
      showPlaceLabels: parsed.showPlaceLabels !== false,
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

const persistedSettingsSnapshot: AppSettings = loadSettings();
const deepLinkOverriddenKeys = new Set<"mapStyle" | "skyline3d">();
let suppressSettingsWatch = false;

export const settings = reactive<AppSettings>({ ...persistedSettingsSnapshot });

/**
 * Apply a deep-link session override for map style or 3D skyline without clobbering
 * the user's saved default preferences in localStorage.
 */
export function applyDeepLinkSettingOverride(overrides: {
  mapStyle?: MapsType;
  skyline3d?: boolean;
}): void {
  suppressSettingsWatch = true;
  if (overrides.mapStyle !== undefined) {
    deepLinkOverriddenKeys.add("mapStyle");
    settings.mapStyle = overrides.mapStyle;
  }
  if (overrides.skyline3d !== undefined) {
    deepLinkOverriddenKeys.add("skyline3d");
    settings.skyline3d = overrides.skyline3d;
  }
  suppressSettingsWatch = false;
}

/**
 * True only when BOTH Interpolated data transitions AND Continuous time scrubbing are active.
 * When false (Raw mode OR Discrete hours setting), all time pickers and scrubbers snap strictly to HH:00.
 */
export const isContinuousTime = computed(
  () => settings.dataMode === "interpolated" && settings.timeScrubMode === "continuous"
);

watch(
  () => settings.mapStyle,
  (next) => {
    if (suppressSettingsWatch) return;
    deepLinkOverriddenKeys.delete("mapStyle");
    persistedSettingsSnapshot.mapStyle = next;
  }
);

watch(
  () => settings.skyline3d,
  (next) => {
    if (suppressSettingsWatch) return;
    deepLinkOverriddenKeys.delete("skyline3d");
    persistedSettingsSnapshot.skyline3d = next;
  }
);

watch(
  settings,
  (val) => {
    if (suppressSettingsWatch) return;
    const toPersist: AppSettings = {
      ...val,
      mapStyle: deepLinkOverriddenKeys.has("mapStyle")
        ? persistedSettingsSnapshot.mapStyle
        : val.mapStyle,
      skyline3d: deepLinkOverriddenKeys.has("skyline3d")
        ? persistedSettingsSnapshot.skyline3d
        : val.skyline3d,
    };
    Object.assign(persistedSettingsSnapshot, toPersist);
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(toPersist));
    } catch {
      // Ignore storage write errors
    }
  },
  { deep: true }
);
