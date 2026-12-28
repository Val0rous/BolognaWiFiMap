import View, { type ViewType } from "@/utils/views";
import Maps, { type MapsType } from "@/utils/maps";

export const CANONICAL_ORIGIN = "https://bolognawifimap.valorous.dev";
const MIN_ISO_DATE = "2021-01-01";

export interface DeepLinkCamera {
  lat: number;
  lon: number;
  zoom: number;
  bearing?: number;
}

export interface ParsedDeepLink {
  view?: ViewType;
  date?: string;
  hour?: number;
  minute?: number;
  range?: "Day" | "Year";
  areaId?: string;
  fromId?: string;
  toId?: string;
  mapStyle?: MapsType;
  skyline3d?: boolean;
  camera?: DeepLinkCamera;
}

export interface DeepLinkSerializeInput {
  view: ViewType;
  date: string;
  hour: number;
  minute: number;
  range: "Day" | "Year";
  selectedAreaId: string | null;
  selectedMovement: { fromId: string; toId: string } | null;
  mapStyle: MapsType;
  skyline3d: boolean;
  camera: DeepLinkCamera;
}

function clampLat(v: number): number {
  return Math.min(44.63, Math.max(44.37, v));
}

function clampLon(v: number): number {
  return Math.min(11.57, Math.max(11.13, v));
}

function clampZoom(v: number): number {
  return Math.min(19.0, Math.max(10.5, v));
}

function normalizeBearing(deg: number): number {
  let b = deg % 360;
  if (b > 180) b -= 360;
  if (b <= -180) b += 360;
  return b;
}

function parseViewParam(raw: string | null): ViewType | undefined {
  if (!raw) return undefined;
  switch (raw.trim().toLowerCase()) {
    case "areas":
    case "overview":
      return View.Areas;
    case "crowding":
      return View.Crowding;
    case "attendance":
      return View.Attendance;
    case "movements":
    case "passengers":
      return View.Movements;
    case "medians":
    case "traveltime":
    case "travel_time":
    case "travel-time":
      return View.Medians;
    default:
      return undefined;
  }
}

function serializeViewParam(v: ViewType): string {
  switch (v) {
    case View.Crowding:
      return "crowding";
    case View.Attendance:
      return "attendance";
    case View.Movements:
      return "movements";
    case View.Medians:
      return "medians";
    default:
      return "areas";
  }
}

function parseStyleParam(raw: string | null): MapsType | undefined {
  if (!raw) return undefined;
  switch (raw.trim().toLowerCase()) {
    case "default":
    case "streets":
      return Maps.Default;
    case "satellite":
      return Maps.Satellite;
    case "terrain":
      return Maps.Terrain;
    default:
      return undefined;
  }
}

function serializeStyleParam(style: MapsType): string | null {
  switch (style) {
    case Maps.Satellite:
      return "satellite";
    case Maps.Terrain:
      return "terrain";
    default:
      return null;
  }
}

function parseIsoDate(raw: string | null, maxDate?: string): string | undefined {
  if (!raw) return undefined;
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(raw.trim());
  if (!m) return undefined;
  const y = Number(m[1]);
  const mo = Number(m[2]);
  const d = Number(m[3]);
  const dt = new Date(Date.UTC(y, mo - 1, d));
  if (dt.getUTCFullYear() !== y || dt.getUTCMonth() + 1 !== mo || dt.getUTCDate() !== d) {
    return undefined;
  }
  const iso = `${m[1]}-${m[2]}-${m[3]}`;
  if (iso < MIN_ISO_DATE) return MIN_ISO_DATE;
  if (maxDate && iso > maxDate) return maxDate;
  return iso;
}

function parseTimeParam(raw: string | null): { hour: number; minute: number } | undefined {
  if (!raw) return undefined;
  const m = /^(\d{1,2})(?::(\d{2}))?$/.exec(raw.trim());
  if (!m) return undefined;
  const h = Number(m[1]);
  const min = m[2] !== undefined ? Number(m[2]) : 0;
  if (!Number.isInteger(h) || h < 0 || h > 23) return undefined;
  if (!Number.isInteger(min) || min < 0 || min > 59) return undefined;
  return { hour: h, minute: min };
}

function sanitizeZoneId(raw: string | null): string | undefined {
  if (!raw) return undefined;
  const clean = raw.trim();
  if (!clean || clean.length > 32) return undefined;
  return /^[A-Za-z0-9_-]+$/.test(clean) ? clean : undefined;
}

function parseAtCoordsFromPath(pathname: string): DeepLinkCamera | undefined {
  // Matches Google Maps-style `/@44.4949,11.3426,14.2z` (optional trailing `z`)
  const m = /\/@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)z?(?:\/|$)/i.exec(pathname);
  if (!m) return undefined;
  const lat = Number(m[1]);
  const lon = Number(m[2]);
  const zoom = Number(m[3]);
  if (!Number.isFinite(lat) || !Number.isFinite(lon) || !Number.isFinite(zoom)) {
    return undefined;
  }
  return {
    lat: clampLat(lat),
    lon: clampLon(lon),
    zoom: clampZoom(zoom),
  };
}

/**
 * Parse a Bologna Wi-Fi Map URL (supporting Google Maps-style `/@lat,lon,zoomz?...` and fallback `?lat=&lon=&z=`).
 * Returns `null` when the URL contains no deep-link coordinates or parameters.
 */
export function parseDeepLink(pathname: string, search: string, maxDate?: string): ParsedDeepLink | null {
  const params = new URLSearchParams(search);
  const result: ParsedDeepLink = {};
  let hasAny = false;

  const pathCam = parseAtCoordsFromPath(pathname);
  if (pathCam) {
    result.camera = pathCam;
    hasAny = true;
  } else {
    const qLat = params.get("lat");
    const qLon = params.get("lon") ?? params.get("lng");
    const qZoom = params.get("z") ?? params.get("zoom");
    if (qLat !== null && qLon !== null) {
      const lat = Number(qLat);
      const lon = Number(qLon);
      const zoom = qZoom !== null ? Number(qZoom) : 13.0;
      if (Number.isFinite(lat) && Number.isFinite(lon) && Number.isFinite(zoom)) {
        result.camera = {
          lat: clampLat(lat),
          lon: clampLon(lon),
          zoom: clampZoom(zoom),
        };
        hasAny = true;
      }
    }
  }

  const rawBearing = params.get("b") ?? params.get("bearing");
  if (rawBearing !== null) {
    const b = Number(rawBearing);
    if (Number.isFinite(b)) {
      const norm = normalizeBearing(b);
      if (result.camera) {
        result.camera.bearing = norm;
      } else {
        result.camera = { lat: 44.4949, lon: 11.3426, zoom: 12.6, bearing: norm };
      }
      hasAny = true;
    }
  }

  const view = parseViewParam(params.get("view") ?? params.get("v"));
  if (view) {
    result.view = view;
    hasAny = true;
  }

  const date = parseIsoDate(params.get("date") ?? params.get("d"), maxDate);
  if (date) {
    result.date = date;
    hasAny = true;
  }

  const time = parseTimeParam(params.get("time") ?? params.get("t"));
  if (time) {
    result.hour = time.hour;
    result.minute = time.minute;
    hasAny = true;
  }

  const rawRange = params.get("range")?.trim().toLowerCase();
  if (rawRange === "year" || rawRange === "day") {
    result.range = rawRange === "year" ? "Year" : "Day";
    hasAny = true;
  }

  const fromId = sanitizeZoneId(params.get("from"));
  const toId = sanitizeZoneId(params.get("to"));
  const areaId = sanitizeZoneId(params.get("area"));
  if (fromId && toId && fromId !== toId) {
    result.fromId = fromId;
    result.toId = toId;
    hasAny = true;
  } else if (areaId) {
    result.areaId = areaId;
    hasAny = true;
  }

  const style = parseStyleParam(params.get("style"));
  if (style) {
    result.mapStyle = style;
    hasAny = true;
  }

  const raw3d = params.get("3d")?.trim().toLowerCase();
  if (raw3d === "1" || raw3d === "true") {
    result.skyline3d = true;
    hasAny = true;
  } else if (raw3d === "0" || raw3d === "false") {
    result.skyline3d = false;
    hasAny = true;
  }

  return hasAny ? result : null;
}

/**
 * Serialize current map/app state into a relative Google Maps-style path + query string:
 * `/@44.4949,11.3426,14.2z?view=movements&date=2026-06-24&time=21:30&from=12&to=34&style=satellite&3d=1`
 */
export function buildDeepLinkRelativePath(input: DeepLinkSerializeInput): string {
  const lat = clampLat(input.camera.lat).toFixed(4);
  const lon = clampLon(input.camera.lon).toFixed(4);
  const zoom = Number(clampZoom(input.camera.zoom).toFixed(2));
  const path = `/@${lat},${lon},${zoom}z`;

  const params = new URLSearchParams();
  params.set("view", serializeViewParam(input.view));
  if (input.date && /^\d{4}-\d{2}-\d{2}$/.test(input.date)) {
    params.set("date", input.date);
  }
  const hh = String(Math.max(0, Math.min(23, Math.trunc(input.hour)))).padStart(2, "0");
  const mm = String(Math.max(0, Math.min(59, Math.trunc(input.minute)))).padStart(2, "0");
  params.set("time", `${hh}:${mm}`);

  if (input.range === "Year") {
    params.set("range", "year");
  }

  if (input.selectedMovement) {
    params.set("from", input.selectedMovement.fromId);
    params.set("to", input.selectedMovement.toId);
  } else if (input.selectedAreaId) {
    params.set("area", input.selectedAreaId);
  }

  const styleParam = serializeStyleParam(input.mapStyle);
  if (styleParam) {
    params.set("style", styleParam);
  }

  if (input.skyline3d) {
    params.set("3d", "true");
  }

  const bearing = input.camera.bearing !== undefined ? normalizeBearing(input.camera.bearing) : 0;
  if (Math.abs(bearing) > 1.5) {
    params.set("b", String(Math.round(bearing)));
  }

  const qs = params.toString().replace(/%3A/gi, ":");
  return qs ? `${path}?${qs}` : path;
}

/**
 * Build the canonical shareable URL (`https://bolognawifimap.valorous.dev/@...`).
 */
export function buildCanonicalShareUrl(input: DeepLinkSerializeInput): string {
  return `${CANONICAL_ORIGIN}${buildDeepLinkRelativePath(input)}`;
}
