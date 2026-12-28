import type { Feature, FeatureCollection, LineString, Polygon } from "geojson";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
} from "@shared/types";
import mapOptionsFactory, {
  AREA_SCALE_REF,
  computeExtrusionHeight,
  movementNetFlowOptionsFactory,
  overviewAreaOptionsFactory,
  overviewPathOptionsFactory,
  travelTimePathOptionsFactory,
} from "@/scripts/mapOptionsFactory";
import View, { type ViewType } from "@/utils/views";
import type { MovementPathMode } from "@/utils/settings";
import maxValues from "@/utils/maxValues.json";
import {
  calculateDate,
  haversineDistanceMeters,
  sampleHourlyMedian,
  sampleHourlyValue,
} from "@/utils/utils";
import {
  getMovementDistanceMeters,
  getStreetRoute,
  getStreetRoutePolyline,
  type ResolvedStreetPolyline,
  type StreetRoutesBundle,
} from "@/scripts/streetRoutes";

export interface ZoneTravelTimeStats {
  avgIncomingSec: number;
  avgOutgoingSec: number;
  avgOverallSec: number;
  avgSpeedKmh: number;
  hasData: boolean;
}

/**
 * Compute passenger-weighted average incoming, outgoing, and overall travel time (seconds)
 * plus distance-weighted average speed (km/h) for a single zone at `(date, hour, minute)`.
 */
export function computeZoneTravelTime(params: {
  zoneId: string;
  areas: Area[];
  date: string;
  hour: number;
  minute: number;
  interpolated: boolean;
  movements: MovementsByDate;
  medians: MediansByDate;
  useStreetDistance?: boolean;
}): ZoneTravelTimeStats {
  const {
    zoneId,
    areas,
    date,
    hour,
    minute,
    interpolated,
    movements,
    medians,
    useStreetDistance = true,
  } = params;
  const dailyMed = medians[date];
  if (!dailyMed) {
    return { avgIncomingSec: 0, avgOutgoingSec: 0, avgOverallSec: 0, avgSpeedKmh: 0, hasData: false };
  }
  const dailyPass = movements[date];
  const nextDate = hour === 23 && interpolated && minute > 0 ? calculateDate(date, 1) : null;
  const nextDayMed = nextDate ? medians[nextDate] : undefined;
  const nextDayPass = nextDate ? movements[nextDate] : undefined;
  const areaById = new Map(areas.map((a) => [a.zone_id, a]));

  let inSum = 0;
  let inW = 0;
  let outSum = 0;
  let outW = 0;
  let totalDistW = 0;
  let totalSecW = 0;

  for (const fromId of Object.keys(dailyMed)) {
    const dests = dailyMed[fromId];
    if (!dests) continue;
    if (fromId === zoneId) {
      const fromArea = areaById.get(fromId);
      for (const toId of Object.keys(dests)) {
        if (toId === fromId) continue;
        const med = sampleHourlyMedian(
          dests[toId],
          hour,
          minute,
          interpolated,
          nextDayMed?.[fromId]?.[toId]?.[0]
        );
        if (!Number.isFinite(med) || med <= 0) continue;
        const pass = sampleHourlyValue(
          dailyPass?.[fromId]?.[toId],
          hour,
          minute,
          interpolated,
          nextDayPass?.[fromId]?.[toId]?.[0]
        );
        const w = Number.isFinite(pass) && pass > 0 ? pass : 1;
        outSum += med * w;
        outW += w;
        const toArea = areaById.get(toId);
        if (fromArea && toArea) {
          const dist = getMovementDistanceMeters(
            fromId,
            toId,
            fromArea.latitude,
            fromArea.longitude,
            toArea.latitude,
            toArea.longitude,
            useStreetDistance
          ).meters;
          if (dist > 0) {
            totalDistW += dist * w;
            totalSecW += med * w;
          }
        }
      }
    } else if (dests[zoneId]) {
      const med = sampleHourlyMedian(
        dests[zoneId],
        hour,
        minute,
        interpolated,
        nextDayMed?.[fromId]?.[zoneId]?.[0]
      );
      if (!Number.isFinite(med) || med <= 0) continue;
      const pass = sampleHourlyValue(
        dailyPass?.[fromId]?.[zoneId],
        hour,
        minute,
        interpolated,
        nextDayPass?.[fromId]?.[zoneId]?.[0]
      );
      const w = Number.isFinite(pass) && pass > 0 ? pass : 1;
      inSum += med * w;
      inW += w;
      const fromArea = areaById.get(fromId);
      const toArea = areaById.get(zoneId);
      if (fromArea && toArea) {
        const dist = getMovementDistanceMeters(
          fromId,
          zoneId,
          fromArea.latitude,
          fromArea.longitude,
          toArea.latitude,
          toArea.longitude,
          useStreetDistance
        ).meters;
        if (dist > 0) {
          totalDistW += dist * w;
          totalSecW += med * w;
        }
      }
    }
  }

  const totalW = inW + outW;
  return {
    avgIncomingSec: inW > 0 ? inSum / inW : 0,
    avgOutgoingSec: outW > 0 ? outSum / outW : 0,
    avgOverallSec: totalW > 0 ? (inSum + outSum) / totalW : 0,
    avgSpeedKmh: totalSecW > 0 ? (totalDistW / totalSecW) * 3.6 : 0,
    hasData: totalW > 0,
  };
}

export interface AreaFeatureProps {
  zone_id: string;
  zone_name: string;
  fillColor: string;
  strokeColor: string;
  fillOpacity: number;
  value: number;
  intensity: number; // Normalized 0..1 intensity for ambient animations
  extrusionHeight: number; // Meters for 3D Living Skyline mode
  selected: boolean;
  endpointRole: "from" | "to" | "";
}

export interface ActiveZonePulse {
  zoneId: string;
  coord: [number, number];
  color: string;
  intensity: number; // 0..1
  radiusMeters: number; // Characteristic polygon radius (meters) for real-world zoom scaling
}

export interface MovementFeatureProps {
  arc_key: string;
  from_id: string;
  to_id: string;
  from_name: string;
  to_name: string;
  street_name: string;
  is_corridor: boolean;
  color: string;
  weight: number;
  street_width_m: number;
  value: number;
  median_sec: number;
  speed_kmh: number;
  selected: boolean;
  dimmed: boolean;
  hovered: boolean;
}

export interface SelectedMovement {
  fromId: string;
  toId: string;
}

export interface ActiveMovementArc {
  arcKey: string;
  from: [number, number];
  to: [number, number];
  polyline?: ResolvedStreetPolyline;
  color: string;
  weight: number;
  passengers: number;
  medianSeconds: number;
  distanceMeters: number;
  selected: boolean;
  dimmed: boolean;
}

const ARC_CURVATURE = 0.14;

/**
 * Evaluate a point at parameter t in [0, 1] along the curved quadratic arc from `from` -> `to`.
 */
export function evaluateQuadraticArc(
  from: [number, number],
  to: [number, number],
  t: number
): [number, number] {
  const [x1, y1] = from;
  const [x2, y2] = to;
  const dx = x2 - x1;
  const dy = y2 - y1;
  if (Math.hypot(dx, dy) < 1e-7) return from;

  const midX = (x1 + x2) / 2 + dy * ARC_CURVATURE;
  const midY = (y1 + y2) / 2 - dx * ARC_CURVATURE;

  const inv = 1 - t;
  return [
    inv * inv * x1 + 2 * inv * t * midX + t * t * x2,
    inv * inv * y1 + 2 * inv * t * midY + t * t * y2,
  ];
}

function buildCurvedLine(
  from: [number, number],
  to: [number, number],
  steps = 16
): [number, number][] {
  const coords: [number, number][] = [];
  for (let i = 0; i <= steps; i++) {
    coords.push(evaluateQuadraticArc(from, to, i / steps));
  }
  return coords;
}

/**
 * Anchor a street polyline cleanly to the exact polygon centroids [fromCoord, ..., toCoord]
 * so the selected path and its animated packets start/end dead-center on the FROM/TO dots.
 */
function anchorPolylineToCentroids(
  polyline: ResolvedStreetPolyline | null,
  fromCoord: [number, number],
  toCoord: [number, number]
): ResolvedStreetPolyline | null {
  if (!polyline || polyline.coords.length < 2) return null;
  const coords: [number, number][] = [];
  const first = polyline.coords[0]!;
  const last = polyline.coords[polyline.coords.length - 1]!;

  if (Math.hypot(first[0] - fromCoord[0], first[1] - fromCoord[1]) > 1e-5) {
    coords.push(fromCoord);
  }
  for (const pt of polyline.coords) coords.push(pt);
  if (Math.hypot(last[0] - toCoord[0], last[1] - toCoord[1]) > 1e-5) {
    coords.push(toCoord);
  }

  const cumDist: number[] = [0];
  let totalDist = 0;
  for (let i = 1; i < coords.length; i++) {
    const p0 = coords[i - 1]!;
    const p1 = coords[i]!;
    totalDist += Math.hypot(p1[0] - p0[0], p1[1] - p0[1]);
    cumDist.push(totalDist);
  }
  if (totalDist <= 0) return polyline;
  return {
    coords,
    cumDist,
    totalDist,
    distMeters: polyline.distMeters,
  };
}

/**
 * Build GeoJSON FeatureCollection + active zone pulse metadata for all Bologna WiFi area polygons.
 * Supports both Raw hourly and Interpolated minute-by-minute sampling, plus 3D Living Skyline heights!
 */
export function buildAreasGeoJson(params: {
  areas: Area[];
  view: ViewType;
  date: string;
  hour: number;
  minute: number;
  interpolated: boolean;
  crowding: CrowdingByDate;
  attendance: AttendanceByDate;
  movements: MovementsByDate;
  medians: MediansByDate;
  selectedAreaId: string | null;
  selectedMovement: SelectedMovement | null;
}): {
  geoJson: FeatureCollection<Polygon, AreaFeatureProps>;
  pulses: ActiveZonePulse[];
} {
  const {
    areas,
    view,
    date,
    hour,
    minute,
    interpolated,
    crowding,
    attendance,
    movements,
    medians,
    selectedAreaId,
    selectedMovement,
  } = params;

  const nextDate = hour === 23 && interpolated && minute > 0 ? calculateDate(date, 1) : null;

  // Precompute hourly (or interpolated) inflow & outflow per zone for Movements
  const zoneInflow = new Map<string, number>();
  const zoneOutflow = new Map<string, number>();

  if (view === View.Movements) {
    const dailyPass = movements[date];
    const nextDayPass = nextDate ? movements[nextDate] : undefined;
    if (dailyPass) {
      for (const fromId of Object.keys(dailyPass)) {
        const destinations = dailyPass[fromId];
        if (!destinations) continue;
        for (const toId of Object.keys(destinations)) {
          if (fromId === toId) continue;
          const nextH0 = nextDayPass?.[fromId]?.[toId]?.[0];
          const pass = sampleHourlyValue(destinations[toId], hour, minute, interpolated, nextH0);
          if (!Number.isFinite(pass) || pass <= 0) continue;
          zoneOutflow.set(fromId, (zoneOutflow.get(fromId) ?? 0) + pass);
          zoneInflow.set(toId, (zoneInflow.get(toId) ?? 0) + pass);
        }
      }
    }
  }

  // Precompute passenger-weighted average travel time (seconds) per zone for Travel time (Medians)
  const zoneMedWeightedSum = new Map<string, number>();
  const zoneMedWeight = new Map<string, number>();

  if (view === View.Medians) {
    const dailyMed = medians[date];
    const dailyPass = movements[date];
    const nextDayMed = nextDate ? medians[nextDate] : undefined;
    const nextDayPass = nextDate ? movements[nextDate] : undefined;
    if (dailyMed) {
      for (const fromId of Object.keys(dailyMed)) {
        const destinations = dailyMed[fromId];
        if (!destinations) continue;
        for (const toId of Object.keys(destinations)) {
          if (fromId === toId) continue;
          const med = sampleHourlyMedian(
            destinations[toId],
            hour,
            minute,
            interpolated,
            nextDayMed?.[fromId]?.[toId]?.[0]
          );
          if (!Number.isFinite(med) || med <= 0) continue;
          const pass = sampleHourlyValue(
            dailyPass?.[fromId]?.[toId],
            hour,
            minute,
            interpolated,
            nextDayPass?.[fromId]?.[toId]?.[0]
          );
          const w = Number.isFinite(pass) && pass > 0 ? pass : 1;
          zoneMedWeightedSum.set(fromId, (zoneMedWeightedSum.get(fromId) ?? 0) + med * w);
          zoneMedWeight.set(fromId, (zoneMedWeight.get(fromId) ?? 0) + w);
          zoneMedWeightedSum.set(toId, (zoneMedWeightedSum.get(toId) ?? 0) + med * w);
          zoneMedWeight.set(toId, (zoneMedWeight.get(toId) ?? 0) + w);
        }
      }
    }
  }

  const cosBolognaLat = Math.cos((44.4949 * Math.PI) / 180);
  const computeZoneRadiusMeters = (area: Area): number => {
    if (!area.coordinates.length) return 44;
    let sum = 0;
    for (const [lat, lon] of area.coordinates) {
      const dy = (lat - area.latitude) * 111_320;
      const dx = (lon - area.longitude) * 111_320 * cosBolognaLat;
      sum += Math.hypot(dx, dy);
    }
    const mean = sum / area.coordinates.length;
    return Math.max(22, Math.min(320, Math.round(mean)));
  };

  const pulses: ActiveZonePulse[] = [];

  const features: Feature<Polygon, AreaFeatureProps>[] = areas.map((area) => {
    let value = NaN;
    let intensity = 0;
    let extrusionHeight = 20;
    let opts = mapOptionsFactory(view, NaN, false);

    if (view === View.Crowding) {
      const nextH0 = nextDate ? crowding[nextDate]?.[area.zone_id]?.[0] : undefined;
      value = sampleHourlyValue(
        crowding[date]?.[area.zone_id],
        hour,
        minute,
        interpolated,
        nextH0
      );
      opts = mapOptionsFactory(view, value, false);
      if (Number.isFinite(value) && value > 0) {
        intensity = Math.min(1, Math.sqrt(value / AREA_SCALE_REF.Crowding));
        extrusionHeight = computeExtrusionHeight(value, AREA_SCALE_REF.Crowding);
        if (intensity > 0.2) {
          pulses.push({
            zoneId: area.zone_id,
            coord: [area.longitude, area.latitude],
            color: opts.fillColor,
            intensity,
            radiusMeters: computeZoneRadiusMeters(area),
          });
        }
      } else {
        extrusionHeight = 6;
      }
    } else if (view === View.Attendance) {
      const nextH0 = nextDate ? attendance[nextDate]?.[area.zone_id]?.[0] : undefined;
      value = sampleHourlyValue(
        attendance[date]?.[area.zone_id],
        hour,
        minute,
        interpolated,
        nextH0
      );
      opts = mapOptionsFactory(view, value, false);
      if (Number.isFinite(value) && value > 0) {
        intensity = Math.min(1, Math.sqrt(value / AREA_SCALE_REF.Attendance));
        extrusionHeight = computeExtrusionHeight(value, AREA_SCALE_REF.Attendance);
        if (intensity > 0.2) {
          pulses.push({
            zoneId: area.zone_id,
            coord: [area.longitude, area.latitude],
            color: opts.fillColor,
            intensity,
            radiusMeters: computeZoneRadiusMeters(area),
          });
        }
      } else {
        extrusionHeight = 6;
      }
    } else if (view === View.Movements) {
      const inflow = zoneInflow.get(area.zone_id) ?? 0;
      const outflow = zoneOutflow.get(area.zone_id) ?? 0;
      const netFlow = inflow - outflow;
      const totalFlow = inflow + outflow;
      value = totalFlow > 0 ? netFlow : NaN;
      opts = movementNetFlowOptionsFactory(view, netFlow, totalFlow);
      if (totalFlow > 0) {
        intensity = Math.min(1, Math.sqrt(totalFlow / AREA_SCALE_REF.ZoneTotalFlow));
        extrusionHeight = computeExtrusionHeight(totalFlow, AREA_SCALE_REF.ZoneTotalFlow);
      } else {
        extrusionHeight = 6;
      }
    } else if (view === View.Medians) {
      const wSum = zoneMedWeight.get(area.zone_id) ?? 0;
      const avgMed = wSum > 0 ? (zoneMedWeightedSum.get(area.zone_id) ?? 0) / wSum : NaN;
      value = avgMed;
      opts = mapOptionsFactory(view, avgMed, false);
      if (Number.isFinite(avgMed) && avgMed > 0) {
        intensity = Math.min(1, Math.sqrt(avgMed / AREA_SCALE_REF.ZoneAvgMedian));
        extrusionHeight = computeExtrusionHeight(avgMed, AREA_SCALE_REF.ZoneAvgMedian);
      } else {
        extrusionHeight = 6;
      }
    } else {
      // Overview (`View.Areas`): Crowding (Orange) -> Attendance (Red) by normalized dominance
      const cVal = sampleHourlyValue(
        crowding[date]?.[area.zone_id],
        hour,
        minute,
        interpolated,
        nextDate ? crowding[nextDate]?.[area.zone_id]?.[0] : undefined
      );
      const aVal = sampleHourlyValue(
        attendance[date]?.[area.zone_id],
        hour,
        minute,
        interpolated,
        nextDate ? attendance[nextDate]?.[area.zone_id]?.[0] : undefined
      );
      const cRatio = Number.isFinite(cVal) && cVal > 0 ? cVal / AREA_SCALE_REF.Crowding : 0;
      const aRatio = Number.isFinite(aVal) && aVal > 0 ? aVal / AREA_SCALE_REF.Attendance : 0;
      const presenceRatio = cRatio > 0 || aRatio > 0 ? (cRatio + aRatio) / 2 : NaN;
      value = presenceRatio;
      opts = overviewAreaOptionsFactory(cVal, aVal);
      if (Number.isFinite(presenceRatio) && presenceRatio > 0) {
        intensity = Math.min(1, Math.sqrt(presenceRatio));
        extrusionHeight = computeExtrusionHeight(presenceRatio, 1.0);
      } else {
        extrusionHeight = 6;
      }
    }

    // DB stores coordinates as [lat, lon]; GeoJSON requires [lon, lat]
    const ring: [number, number][] = area.coordinates.map(([lat, lon]) => [lon, lat]);
    if (ring.length > 0) {
      const first = ring[0]!;
      const last = ring[ring.length - 1]!;
      if (first[0] !== last[0] || first[1] !== last[1]) {
        ring.push(first);
      }
    }

    let endpointRole: "from" | "to" | "" = "";
    if (selectedMovement?.fromId === area.zone_id) endpointRole = "from";
    else if (selectedMovement?.toId === area.zone_id) endpointRole = "to";

    return {
      type: "Feature",
      id: area.zone_id,
      properties: {
        zone_id: area.zone_id,
        zone_name: area.zone_name,
        fillColor: opts.fillColor,
        strokeColor: opts.color,
        fillOpacity: opts.fillOpacity,
        value: Number.isNaN(value) ? -1 : value,
        intensity,
        extrusionHeight,
        selected: selectedAreaId === area.zone_id || endpointRole !== "",
        endpointRole,
      },
      geometry: {
        type: "Polygon",
        coordinates: [ring],
      },
    };
  });

  return { geoJson: { type: "FeatureCollection", features }, pulses };
}

const WIDE_PLACE_RE =
  /^(piazza|piazzale|largo|rotonda|tangenziale|autostrada|raccordo|svincolo|parcheggio|stazione)\b/i;
const NARROW_LANE_RE =
  /^(vicolo|galleria|passaggio|corte|chiasso|voltone|sottopass|scal|sentiero|percorso)/i;
const BOULEVARD_RE = /^(viale|corso|circonvallazione|strada maggiore)\b/i;

/**
 * Estimate real-world street width (meters) for full-width street path rendering.
 * Returns 0 (falls back to standard compact line width) when endpoints are very close (< 130 m)
 * or the corridor crosses a wide plaza/ring highway where full width would hurt legibility.
 */
function estimateStreetWidthMeters(
  streetName: string,
  routeDistMeters: number,
  isCorridor: boolean
): number {
  if (routeDistMeters > 0 && routeDistMeters < 130) return 0;
  const name = streetName.trim();
  if (name && WIDE_PLACE_RE.test(name)) return 0;

  let meters = 7.5;
  if (name && NARROW_LANE_RE.test(name)) {
    meters = 4.6;
  } else if (name && BOULEVARD_RE.test(name)) {
    meters = 9.5;
  } else if (!name) {
    meters = isCorridor ? 5.8 : 7.5;
  }

  if (routeDistMeters > 0) {
    const distScale = Math.min(1, Math.max(0.45, (routeDistMeters - 110) / 170));
    meters = Math.min(meters * distScale, routeDistMeters * 0.045);
    if (meters < 4.0) return 0;
  }
  return Math.round(meters * 10) / 10;
}

/**
 * Build GeoJSON FeatureCollection + active arc metadata for Movements / Medians views.
 */
export function buildMovementsGeoJson(params: {
  areas: Area[];
  view: ViewType;
  date: string;
  hour: number;
  minute: number;
  interpolated: boolean;
  movements: MovementsByDate;
  medians: MediansByDate;
  selectedMovement: SelectedMovement | null;
  hoveredArcKey: string | null;
  pathMode?: MovementPathMode;
  fullStreetWidth?: boolean;
  streetRoutes?: StreetRoutesBundle | null;
}): {
  geoJson: FeatureCollection<LineString, MovementFeatureProps>;
  arcs: ActiveMovementArc[];
} {
  const {
    areas,
    view,
    date,
    hour,
    minute,
    interpolated,
    movements,
    medians,
    selectedMovement,
    hoveredArcKey,
    pathMode = "arcs",
    fullStreetWidth = false,
    streetRoutes = null,
  } = params;

  if (view !== View.Areas && view !== View.Movements && view !== View.Medians) {
    return { geoJson: { type: "FeatureCollection", features: [] }, arcs: [] };
  }

  const dailyMap = view === View.Medians ? medians[date] : movements[date];
  if (!dailyMap) {
    return { geoJson: { type: "FeatureCollection", features: [] }, arcs: [] };
  }

  const nextDate = hour === 23 && interpolated && minute > 0 ? calculateDate(date, 1) : null;
  const nextDailyMap = nextDate
    ? view === View.Medians
      ? medians[nextDate]
      : movements[nextDate]
    : undefined;

  const areaById = new Map(areas.map((a) => [a.zone_id, a]));
  const features: Feature<LineString, MovementFeatureProps>[] = [];
  const arcs: ActiveMovementArc[] = [];
  const hasSelection = selectedMovement !== null;
  const effectiveMode: MovementPathMode = streetRoutes ? pathMode : "arcs";

  // --- STREET ARTERIES MODE: aggregate all active flows onto Bologna's real street segments ---
  if (effectiveMode === "arteries" && streetRoutes) {
    interface CorridorBucket {
      passengers: number;
      weightedMedianSum: number;
      medianWeight: number;
      weightedSpeedSum: number;
      speedWeight: number;
      topFromId: string;
      topToId: string;
      topFromName: string;
      topToName: string;
      topDistMeters: number;
      topScore: number;
    }

    const buckets = new Map<number, CorridorBucket>();
    const packetCandidates: ActiveMovementArc[] = [];
    let selectedEntry: {
      fromId: string;
      toId: string;
      fromArea: Area;
      toArea: Area;
      value: number;
      passengers: number;
      medianSeconds: number;
    } | null = null;

    for (const fromId of Object.keys(dailyMap)) {
      const fromArea = areaById.get(fromId);
      const destinations = dailyMap[fromId];
      if (!fromArea || !destinations) continue;

      for (const toId of Object.keys(destinations)) {
        if (fromId === toId) continue;
        const toArea = areaById.get(toId);
        const hourly = destinations[toId];
        if (!toArea || !hourly) continue;

        const nextH0 = nextDailyMap?.[fromId]?.[toId]?.[0];
        const value = sampleHourlyValue(
          hourly,
          hour,
          minute,
          interpolated,
          nextH0,
          view === View.Medians
        );
        const isSelected =
          selectedMovement?.fromId === fromId && selectedMovement?.toId === toId;
        if ((!Number.isFinite(value) || value <= 0.5) && !isSelected) continue;

        const passSeries = movements[date]?.[fromId]?.[toId];
        const medSeries = medians[date]?.[fromId]?.[toId];
        const rawPass = sampleHourlyValue(
          passSeries,
          hour,
          minute,
          interpolated,
          nextDate ? movements[nextDate]?.[fromId]?.[toId]?.[0] : undefined
        );
        const rawMed = sampleHourlyMedian(
          medSeries,
          hour,
          minute,
          interpolated,
          nextDate ? medians[nextDate]?.[fromId]?.[toId]?.[0] : undefined
        );
        const passengers = Number.isFinite(rawPass) && rawPass > 0 ? rawPass : value > 0 ? value : 0;
        const medianSeconds = Number.isFinite(rawMed) && rawMed > 0 ? rawMed : 0;

        if (isSelected) {
          selectedEntry = {
            fromId,
            toId,
            fromArea,
            toArea,
            value: Number.isFinite(value) && value > 0 ? value : 0,
            passengers,
            medianSeconds,
          };
        }

        if (!Number.isFinite(value) || value <= 0.5) continue;

        const route = getStreetRoute(fromId, toId, streetRoutes);
        if (!route) continue;
        const routeSpeedKmh =
          route.distMeters > 0 && medianSeconds > 0
            ? (route.distMeters / medianSeconds) * 3.6
            : 0;

        for (const signed of route.signedSegs) {
          const segIdx = Math.abs(signed) - 1;
          let b = buckets.get(segIdx);
          if (!b) {
            b = {
              passengers: 0,
              weightedMedianSum: 0,
              medianWeight: 0,
              weightedSpeedSum: 0,
              speedWeight: 0,
              topFromId: fromId,
              topToId: toId,
              topFromName: fromArea.zone_name,
              topToName: toArea.zone_name,
              topDistMeters: route.distMeters,
              topScore: -1,
            };
            buckets.set(segIdx, b);
          }
          b.passengers += passengers;
          if (medianSeconds > 0) {
            const w = Math.max(1, passengers);
            b.weightedMedianSum += medianSeconds * w;
            b.medianWeight += w;
            if (routeSpeedKmh > 0) {
              b.weightedSpeedSum += routeSpeedKmh * w;
              b.speedWeight += w;
            }
          }
          const score = view === View.Medians ? medianSeconds : passengers;
          if (score > b.topScore) {
            b.topScore = score;
            b.topFromId = fromId;
            b.topToId = toId;
            b.topFromName = fromArea.zone_name;
            b.topToName = toArea.zone_name;
            b.topDistMeters = route.distMeters;
          }
        }

        if (!hasSelection) {
          const polyline = getStreetRoutePolyline(fromId, toId, streetRoutes);
          if (polyline) {
            const opts =
              view === View.Areas
                ? overviewPathOptionsFactory(passengers, routeSpeedKmh)
                : view === View.Medians
                  ? travelTimePathOptionsFactory(routeSpeedKmh)
                  : mapOptionsFactory(view, value, true);
            packetCandidates.push({
              arcKey: `${fromId}::${toId}`,
              from: [fromArea.longitude, fromArea.latitude],
              to: [toArea.longitude, toArea.latitude],
              polyline,
              color: opts.color,
              weight: opts.weight,
              passengers,
              medianSeconds,
              distanceMeters: polyline.distMeters,
              selected: false,
              dimmed: false,
            });
          }
        }
      }
    }

    // Also handle a selected movement whose value is 0 at the current hour
    if (selectedMovement && !selectedEntry) {
      const fromArea = areaById.get(selectedMovement.fromId);
      const toArea = areaById.get(selectedMovement.toId);
      if (fromArea && toArea) {
        selectedEntry = {
          fromId: selectedMovement.fromId,
          toId: selectedMovement.toId,
          fromArea,
          toArea,
          value: 0,
          passengers: 0,
          medianSeconds: 0,
        };
      }
    }

    // Scale corridor passenger totals cleanly against citywide corridor peak
    let peakCorridorPass = maxValues.Movements * 1.4;
    for (const b of buckets.values()) {
      if (b.passengers > peakCorridorPass) peakCorridorPass = b.passengers;
    }

    for (const [segIdx, b] of buckets.entries()) {
      const seg = streetRoutes.segments[segIdx];
      if (!seg || seg.c.length < 2) continue;

      const avgMed = b.medianWeight > 0 ? b.weightedMedianSum / b.medianWeight : 0;
      const avgSpeedKmh = b.speedWeight > 0 ? b.weightedSpeedSum / b.speedWeight : 0;
      const metricVal = view === View.Medians ? avgMed : b.passengers;
      if (metricVal <= 0.5) continue;

      const scaledVal =
        view === View.Medians
          ? avgMed
          : (b.passengers / peakCorridorPass) * maxValues.Movements;
      const opts =
        view === View.Areas
          ? overviewPathOptionsFactory(scaledVal, avgSpeedKmh)
          : view === View.Medians
            ? travelTimePathOptionsFactory(avgSpeedKmh)
            : mapOptionsFactory(view, scaledVal, true);
      const arcKey = `seg:${segIdx}`;
      const isHovered = hoveredArcKey === arcKey;

      features.push({
        type: "Feature",
        properties: {
          arc_key: arcKey,
          from_id: b.topFromId,
          to_id: b.topToId,
          from_name: b.topFromName,
          to_name: b.topToName,
          street_name: seg.n,
          is_corridor: true,
          color: opts.color,
          weight: Math.min(7.5, Math.max(2.2, opts.weight * 1.05)),
          street_width_m: fullStreetWidth
            ? estimateStreetWidthMeters(seg.n, b.topDistMeters, true)
            : 0,
          value: Math.round(metricVal),
          median_sec: Math.round(avgMed),
          speed_kmh: Math.round(avgSpeedKmh * 10) / 10,
          selected: false,
          dimmed: hasSelection,
          hovered: isHovered,
        },
        geometry: {
          type: "LineString",
          coordinates: seg.c,
        },
      });
    }

    // Render highlighted shortest street path + continuous packets for the selected O-D flow
    if (selectedEntry) {
      const { fromId, toId, fromArea, toArea, value, passengers, medianSeconds } = selectedEntry;
      const fromCoord: [number, number] = [fromArea.longitude, fromArea.latitude];
      const toCoord: [number, number] = [toArea.longitude, toArea.latitude];
      const polyline = anchorPolylineToCentroids(
        getStreetRoutePolyline(fromId, toId, streetRoutes),
        fromCoord,
        toCoord
      );
      const selDistMeters =
        polyline?.distMeters ??
        haversineDistanceMeters(
          fromArea.latitude,
          fromArea.longitude,
          toArea.latitude,
          toArea.longitude
        );
      const selSpeedKmh =
        selDistMeters > 0 && medianSeconds > 0 ? (selDistMeters / medianSeconds) * 3.6 : 0;
      const opts =
        view === View.Areas
          ? overviewPathOptionsFactory(passengers > 0 ? passengers : 1, selSpeedKmh)
          : view === View.Medians
            ? travelTimePathOptionsFactory(selSpeedKmh)
            : mapOptionsFactory(view, value > 0 ? value : 1, true);
      const arcKey = `${fromId}::${toId}`;

      features.push({
        type: "Feature",
        properties: {
          arc_key: arcKey,
          from_id: fromId,
          to_id: toId,
          from_name: fromArea.zone_name,
          to_name: toArea.zone_name,
          street_name: "",
          is_corridor: false,
          color: opts.color,
          weight: Math.max(3.6, opts.weight),
          street_width_m:
            fullStreetWidth && polyline
              ? estimateStreetWidthMeters("", polyline.distMeters, false)
              : 0,
          value,
          median_sec: Math.round(medianSeconds),
          speed_kmh: Math.round(selSpeedKmh * 10) / 10,
          selected: true,
          dimmed: false,
          hovered: hoveredArcKey === arcKey,
        },
        geometry: {
          type: "LineString",
          coordinates: polyline ? polyline.coords : buildCurvedLine(fromCoord, toCoord),
        },
      });

      if (passengers > 0 || value > 0) {
        arcs.push({
          arcKey,
          from: fromCoord,
          to: toCoord,
          polyline: polyline ?? undefined,
          color: opts.color,
          weight: Math.max(3.6, opts.weight),
          passengers: passengers > 0 ? passengers : value,
          medianSeconds,
          distanceMeters:
            polyline?.distMeters ??
            haversineDistanceMeters(
              fromArea.latitude,
              fromArea.longitude,
              toArea.latitude,
              toArea.longitude
            ),
          selected: true,
          dimmed: false,
        });
      }
    } else {
      // Unselected arteries overview:
      // - Movements: busiest 32 street routes by passengers
      // - Travel time (Medians): longest-duration 32 active corridors (preferring >= 5 passengers to filter 1-trip noise)
      if (view === View.Medians) {
        const activePool = packetCandidates.filter((c) => c.passengers >= 5);
        const pool = activePool.length >= 12 ? activePool : packetCandidates;
        pool.sort((a, b) => b.medianSeconds - a.medianSeconds);
        for (const cand of pool.slice(0, 32)) {
          arcs.push(cand);
        }
      } else {
        packetCandidates.sort((a, b) => b.passengers - a.passengers);
        for (const cand of packetCandidates.slice(0, 32)) {
          arcs.push(cand);
        }
      }
    }

    features.sort((a, b) => {
      const score = (p: MovementFeatureProps) =>
        p.selected ? 3 : p.hovered ? 2 : p.dimmed ? 0 : 1 + p.weight * 0.01;
      return score(a.properties) - score(b.properties);
    });

    return { geoJson: { type: "FeatureCollection", features }, arcs };
  }

  // --- HYBRID & CLASSIC ARCS MODES ---
  let renderedSelected = false;

  for (const fromId of Object.keys(dailyMap)) {
    const fromArea = areaById.get(fromId);
    const destinations = dailyMap[fromId];
    if (!fromArea || !destinations) continue;

    for (const toId of Object.keys(destinations)) {
      if (fromId === toId) continue;
      const toArea = areaById.get(toId);
      const hourly = destinations[toId];
      if (!toArea || !hourly) continue;

      const nextH0 = nextDailyMap?.[fromId]?.[toId]?.[0];
      const value = sampleHourlyValue(
        hourly,
        hour,
        minute,
        interpolated,
        nextH0,
        view === View.Medians
      );
      const isSelected =
        selectedMovement?.fromId === fromId && selectedMovement?.toId === toId;
      if ((!Number.isFinite(value) || value <= 0.5) && !isSelected) continue;

      if (isSelected) renderedSelected = true;

      const arcKey = `${fromId}::${toId}`;
      const safeVal = Number.isFinite(value) && value > 0 ? value : 1;
      const isHovered = hoveredArcKey === arcKey;
      const isDimmed = hasSelection && !isSelected;

      const fromCoord: [number, number] = [fromArea.longitude, fromArea.latitude];
      const toCoord: [number, number] = [toArea.longitude, toArea.latitude];

      const passSeries = movements[date]?.[fromId]?.[toId];
      const medSeries = medians[date]?.[fromId]?.[toId];
      const passengers = sampleHourlyValue(
        passSeries,
        hour,
        minute,
        interpolated,
        nextDate ? movements[nextDate]?.[fromId]?.[toId]?.[0] : undefined
      );
      const medianSeconds = sampleHourlyMedian(
        medSeries,
        hour,
        minute,
        interpolated,
        nextDate ? medians[nextDate]?.[fromId]?.[toId]?.[0] : undefined
      );
      // In Hybrid mode, the selected flow snaps onto Bologna's real shortest street route!
      const useStreetForFlow = effectiveMode === "hybrid" && isSelected && streetRoutes !== null;
      const polyline = useStreetForFlow
        ? anchorPolylineToCentroids(
            getStreetRoutePolyline(fromId, toId, streetRoutes),
            fromCoord,
            toCoord
          )
        : null;

      const distanceMeters =
        polyline?.distMeters ??
        (streetRoutes ? getStreetRoute(fromId, toId, streetRoutes)?.distMeters : undefined) ??
        haversineDistanceMeters(
          fromArea.latitude,
          fromArea.longitude,
          toArea.latitude,
          toArea.longitude
        );
      const safeMedSec = Number.isFinite(medianSeconds) && medianSeconds > 0 ? medianSeconds : 0;
      const speedKmh = distanceMeters > 0 && safeMedSec > 0 ? (distanceMeters / safeMedSec) * 3.6 : 0;
      const opts =
        view === View.Areas
          ? overviewPathOptionsFactory(
              Number.isFinite(passengers) && passengers > 0 ? passengers : safeVal,
              speedKmh
            )
          : view === View.Medians
            ? travelTimePathOptionsFactory(speedKmh)
            : mapOptionsFactory(view, safeVal, true);

      features.push({
        type: "Feature",
        properties: {
          arc_key: arcKey,
          from_id: fromId,
          to_id: toId,
          from_name: fromArea.zone_name,
          to_name: toArea.zone_name,
          street_name: "",
          is_corridor: false,
          color: opts.color,
          weight: isSelected ? Math.max(3.4, opts.weight) : opts.weight,
          street_width_m:
            fullStreetWidth && polyline
              ? estimateStreetWidthMeters("", polyline.distMeters, false)
              : 0,
          value: Number.isFinite(value) ? value : 0,
          median_sec: safeMedSec > 0 ? Math.round(safeMedSec) : 0,
          speed_kmh: Math.round(speedKmh * 10) / 10,
          selected: isSelected,
          dimmed: isDimmed,
          hovered: isHovered,
        },
        geometry: {
          type: "LineString",
          coordinates: polyline ? polyline.coords : buildCurvedLine(fromCoord, toCoord),
        },
      });

      if (Number.isFinite(value) && value > 0.5) {
        arcs.push({
          arcKey,
          from: fromCoord,
          to: toCoord,
          polyline: polyline ?? undefined,
          color: opts.color,
          weight: opts.weight,
          passengers: Number.isFinite(passengers) ? passengers : value,
          medianSeconds: Number.isFinite(medianSeconds) ? medianSeconds : 0,
          distanceMeters,
          selected: isSelected,
          dimmed: isDimmed,
        });
      }
    }
  }

  // Keep selected street path visible in Hybrid mode even if current hour has 0 trips
  if (effectiveMode === "hybrid" && selectedMovement && !renderedSelected && streetRoutes) {
    const fromArea = areaById.get(selectedMovement.fromId);
    const toArea = areaById.get(selectedMovement.toId);
    if (fromArea && toArea) {
      const fromCoord: [number, number] = [fromArea.longitude, fromArea.latitude];
      const toCoord: [number, number] = [toArea.longitude, toArea.latitude];
      const polyline = anchorPolylineToCentroids(
        getStreetRoutePolyline(selectedMovement.fromId, selectedMovement.toId, streetRoutes),
        fromCoord,
        toCoord
      );
      const opts =
        view === View.Areas
          ? overviewPathOptionsFactory(1, 0)
          : view === View.Medians
            ? travelTimePathOptionsFactory(0)
            : mapOptionsFactory(view, 1, true);
      features.push({
        type: "Feature",
        properties: {
          arc_key: `${selectedMovement.fromId}::${selectedMovement.toId}`,
          from_id: selectedMovement.fromId,
          to_id: selectedMovement.toId,
          from_name: fromArea.zone_name,
          to_name: toArea.zone_name,
          street_name: "",
          is_corridor: false,
          color: opts.color,
          weight: 3.4,
          street_width_m:
            fullStreetWidth && polyline
              ? estimateStreetWidthMeters("", polyline.distMeters, false)
              : 0,
          value: 0,
          median_sec: 0,
          speed_kmh: 0,
          selected: true,
          dimmed: false,
          hovered: false,
        },
        geometry: {
          type: "LineString",
          coordinates: polyline ? polyline.coords : buildCurvedLine(fromCoord, toCoord),
        },
      });
    }
  }

  features.sort((a, b) => {
    const score = (p: MovementFeatureProps) => (p.selected ? 2 : p.hovered ? 1 : 0);
    return score(a.properties) - score(b.properties);
  });

  return { geoJson: { type: "FeatureCollection", features }, arcs };
}
