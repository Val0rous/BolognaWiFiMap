import type { Feature, FeatureCollection, LineString, Polygon } from "geojson";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
} from "@shared/types";
import mapOptionsFactory, { movementNetFlowOptionsFactory } from "@/scripts/mapOptionsFactory";
import View, { type ViewType } from "@/utils/views";
import maxValues from "@/utils/maxValues.json";
import { calculateDate, haversineDistanceMeters, sampleHourlyValue } from "@/utils/utils";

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
}

export interface MovementFeatureProps {
  arc_key: string;
  from_id: string;
  to_id: string;
  from_name: string;
  to_name: string;
  color: string;
  weight: number;
  value: number;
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
    selectedAreaId,
    selectedMovement,
  } = params;

  const nextDate = hour === 23 && interpolated && minute > 0 ? calculateDate(date, 1) : null;

  // Precompute hourly (or interpolated) inflow & outflow per zone for Movements / Medians
  const zoneInflow = new Map<string, number>();
  const zoneOutflow = new Map<string, number>();
  let maxAbsNetFlow = 0;
  let maxTotalFlow = 0;

  if (view === View.Movements || view === View.Medians) {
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
      for (const area of areas) {
        const inf = zoneInflow.get(area.zone_id) ?? 0;
        const outf = zoneOutflow.get(area.zone_id) ?? 0;
        const net = inf - outf;
        if (Math.abs(net) > maxAbsNetFlow) maxAbsNetFlow = Math.abs(net);
        if (inf + outf > maxTotalFlow) maxTotalFlow = inf + outf;
      }
    }
  }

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
        intensity = Math.min(1, Math.sqrt(value / maxValues.Crowding));
        extrusionHeight = 14 + intensity * 380;
        if (intensity > 0.12) {
          pulses.push({
            zoneId: area.zone_id,
            coord: [area.longitude, area.latitude],
            color: opts.fillColor,
            intensity,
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
        intensity = Math.min(1, Math.sqrt(value / maxValues.Attendance));
        extrusionHeight = 14 + intensity * 380;
        if (intensity > 0.12) {
          pulses.push({
            zoneId: area.zone_id,
            coord: [area.longitude, area.latitude],
            color: opts.fillColor,
            intensity,
          });
        }
      } else {
        extrusionHeight = 6;
      }
    } else if (view === View.Movements || view === View.Medians) {
      const inflow = zoneInflow.get(area.zone_id) ?? 0;
      const outflow = zoneOutflow.get(area.zone_id) ?? 0;
      const netFlow = inflow - outflow;
      const totalFlow = inflow + outflow;
      value = totalFlow > 0 ? netFlow : NaN;
      opts = movementNetFlowOptionsFactory(view, netFlow, totalFlow, maxAbsNetFlow);
      if (totalFlow > 0) {
        intensity = Math.min(1, Math.sqrt(totalFlow / Math.max(maxTotalFlow, 100)));
        extrusionHeight = 14 + intensity * 320;
      } else {
        extrusionHeight = 6;
      }
    } else {
      extrusionHeight = 28;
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
  } = params;

  if (view !== View.Movements && view !== View.Medians) {
    return { geoJson: { type: "FeatureCollection", features: [] }, arcs: [] };
  }

  const dailyMap = view === View.Movements ? movements[date] : medians[date];
  if (!dailyMap) {
    return { geoJson: { type: "FeatureCollection", features: [] }, arcs: [] };
  }

  const nextDate = hour === 23 && interpolated && minute > 0 ? calculateDate(date, 1) : null;
  const nextDailyMap = nextDate
    ? view === View.Movements
      ? movements[nextDate]
      : medians[nextDate]
    : undefined;

  const areaById = new Map(areas.map((a) => [a.zone_id, a]));
  const features: Feature<LineString, MovementFeatureProps>[] = [];
  const arcs: ActiveMovementArc[] = [];
  const hasSelection = selectedMovement !== null;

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
      const value = sampleHourlyValue(hourly, hour, minute, interpolated, nextH0);
      if (!Number.isFinite(value) || value <= 0.5) continue;

      const arcKey = `${fromId}::${toId}`;
      const opts = mapOptionsFactory(view, value, true);
      const isSelected =
        selectedMovement?.fromId === fromId && selectedMovement?.toId === toId;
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
      const medianSeconds = sampleHourlyValue(
        medSeries,
        hour,
        minute,
        interpolated,
        nextDate ? medians[nextDate]?.[fromId]?.[toId]?.[0] : undefined
      );
      const distanceMeters = haversineDistanceMeters(
        fromArea.latitude,
        fromArea.longitude,
        toArea.latitude,
        toArea.longitude
      );

      features.push({
        type: "Feature",
        properties: {
          arc_key: arcKey,
          from_id: fromId,
          to_id: toId,
          from_name: fromArea.zone_name,
          to_name: toArea.zone_name,
          color: opts.color,
          weight: opts.weight,
          value,
          selected: isSelected,
          dimmed: isDimmed,
          hovered: isHovered,
        },
        geometry: {
          type: "LineString",
          coordinates: buildCurvedLine(fromCoord, toCoord),
        },
      });

      arcs.push({
        arcKey,
        from: fromCoord,
        to: toCoord,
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

  features.sort((a, b) => {
    const score = (p: MovementFeatureProps) => (p.selected ? 2 : p.hovered ? 1 : 0);
    return score(a.properties) - score(b.properties);
  });

  return { geoJson: { type: "FeatureCollection", features }, arcs };
}
