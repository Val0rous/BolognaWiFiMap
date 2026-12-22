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
  dataMode: DataDisplayMode;
  timeScrubMode: TimeScrubMode;
  movementPathMode: MovementPathMode;
  fullStreetWidth: boolean;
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
      mapStyle:
        parsed.mapStyle === Maps.Satellite || parsed.mapStyle === Maps.Terrain
          ? parsed.mapStyle
          : Maps.Default,
      use24HourTime:
        typeof parsed.use24HourTime === "boolean" ? parsed.use24HourTime : local24h,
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
