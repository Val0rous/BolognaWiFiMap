import { shallowRef } from "vue";
import { haversineDistanceMeters } from "@/utils/utils";

export interface StreetSegment {
  /** OSM street name (empty string if unnamed path/plaza) */
  n: string;
  /** Length in meters */
  d: number;
  /** Simplified polyline coordinates [[lon, lat], ...] */
  c: [number, number][];
}

export interface StreetRoutesBundle {
  version: number;
  generatedAt: string;
  segments: StreetSegment[];
  /** Undirected pair `${a}|${b}` (a < b) -> { d: total meters, s: signed 1-based segment indices } */
  routes: Record<string, { d: number; s: number[] }>;
}

export interface ResolvedStreetPolyline {
  coords: [number, number][];
  cumDist: number[];
  totalDist: number;
  distMeters: number;
}

export const streetRoutes = shallowRef<StreetRoutesBundle | null>(null);

let loadPromise: Promise<StreetRoutesBundle | null> | null = null;
const polylineCache = new Map<string, ResolvedStreetPolyline>();

/**
 * Lazy-load precomputed Bologna OSM shortest-path street routes once per session.
 */
export function loadStreetRoutes(): Promise<StreetRoutesBundle | null> {
  if (streetRoutes.value) return Promise.resolve(streetRoutes.value);
  if (loadPromise) return loadPromise;

  loadPromise = fetch("/data/street-routes.json")
    .then((res) => {
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return res.json() as Promise<StreetRoutesBundle>;
    })
    .then((bundle) => {
      streetRoutes.value = bundle;
      polylineCache.clear();
      return bundle;
    })
    .catch((err) => {
      console.warn("Failed to load street-routes.json (falling back to curved arcs):", err);
      loadPromise = null;
      return null;
    });

  return loadPromise;
}

/**
 * Look up signed 1-based segment sequence and distance in meters for a directed pair `fromId -> toId`.
 */
export function getStreetRoute(
  fromId: string,
  toId: string,
  bundle: StreetRoutesBundle | null = streetRoutes.value
): { distMeters: number; signedSegs: number[] } | null {
  if (!bundle || fromId === toId) return null;
  const forward = fromId < toId;
  const key = forward ? `${fromId}|${toId}` : `${toId}|${fromId}`;
  const entry = bundle.routes[key];
  if (!entry || entry.s.length === 0) return null;

  if (forward) {
    return { distMeters: entry.d, signedSegs: entry.s };
  }
  const reversed = new Array<number>(entry.s.length);
  for (let i = 0; i < entry.s.length; i++) {
    reversed[i] = -entry.s[entry.s.length - 1 - i]!;
  }
  return { distMeters: entry.d, signedSegs: reversed };
}

/**
 * Stitch and cache the exact directional `[lon, lat][]` polyline + cumulative arc lengths
 * for a directed O-D pair `fromId -> toId`.
 */
export function getStreetRoutePolyline(
  fromId: string,
  toId: string,
  bundle: StreetRoutesBundle | null = streetRoutes.value
): ResolvedStreetPolyline | null {
  if (!bundle) return null;
  const cacheKey = `${fromId}->${toId}`;
  const cached = polylineCache.get(cacheKey);
  if (cached) return cached;

  const route = getStreetRoute(fromId, toId, bundle);
  if (!route) return null;

  const coords: [number, number][] = [];
  for (const signed of route.signedSegs) {
    const segIdx = Math.abs(signed) - 1;
    const seg = bundle.segments[segIdx];
    if (!seg || seg.c.length < 2) continue;

    if (signed > 0) {
      for (let i = 0; i < seg.c.length; i++) {
        const pt = seg.c[i]!;
        const prev = coords[coords.length - 1];
        if (!prev || prev[0] !== pt[0] || prev[1] !== pt[1]) {
          coords.push(pt);
        }
      }
    } else {
      for (let i = seg.c.length - 1; i >= 0; i--) {
        const pt = seg.c[i]!;
        const prev = coords[coords.length - 1];
        if (!prev || prev[0] !== pt[0] || prev[1] !== pt[1]) {
          coords.push(pt);
        }
      }
    }
  }

  if (coords.length < 2) return null;

  const cumDist: number[] = [0];
  let totalDist = 0;
  for (let i = 1; i < coords.length; i++) {
    const prev = coords[i - 1]!;
    const cur = coords[i]!;
    const segLen = Math.hypot(cur[0] - prev[0], cur[1] - prev[1]);
    totalDist += segLen;
    cumDist.push(totalDist);
  }
  if (totalDist <= 0) return null;

  const resolved: ResolvedStreetPolyline = {
    coords,
    cumDist,
    totalDist,
    distMeters: route.distMeters,
  };
  polylineCache.set(cacheKey, resolved);
  return resolved;
}

/**
 * Evaluate exact `[lon, lat]` at normalized fraction `t` in `[0, 1]` along a multi-vertex polyline.
 */
export function evaluatePolyline(
  coords: [number, number][],
  cumDist: number[],
  totalDist: number,
  t: number
): [number, number] {
  if (coords.length === 0) return [11.3426, 44.4949];
  if (coords.length === 1 || totalDist <= 0) return coords[0]!;
  if (t <= 0) return coords[0]!;
  if (t >= 1) return coords[coords.length - 1]!;

  const target = t * totalDist;
  let lo = 0;
  let hi = cumDist.length - 1;
  while (lo + 1 < hi) {
    const mid = (lo + hi) >> 1;
    if (cumDist[mid]! <= target) lo = mid;
    else hi = mid;
  }

  const d0 = cumDist[lo]!;
  const d1 = cumDist[hi]!;
  const frac = d1 > d0 ? (target - d0) / (d1 - d0) : 0;
  const p0 = coords[lo]!;
  const p1 = coords[hi]!;
  return [p0[0] + (p1[0] - p0[0]) * frac, p0[1] + (p1[1] - p0[1]) * frac];
}

/**
 * Compute movement distance in meters using precomputed shortest street path when enabled
 * (falling back gracefully to Haversine straight-line distance).
 */
export function getMovementDistanceMeters(
  fromId: string,
  toId: string,
  fromLat: number,
  fromLon: number,
  toLat: number,
  toLon: number,
  useStreetDistance: boolean
): { meters: number; isStreet: boolean } {
  if (useStreetDistance) {
    const route = getStreetRoute(fromId, toId);
    if (route && route.distMeters > 0) {
      return { meters: route.distMeters, isStreet: true };
    }
  }
  return {
    meters: haversineDistanceMeters(fromLat, fromLon, toLat, toLon),
    isStreet: false,
  };
}
