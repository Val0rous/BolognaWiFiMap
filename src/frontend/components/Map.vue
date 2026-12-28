<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, shallowRef, watch } from "vue";
import maplibregl from "maplibre-gl";
import type { Feature, FeatureCollection, Point } from "geojson";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
} from "@shared/types";
import Layers from "@/components/Layers.vue";
import MapCompass from "@/components/MapCompass.vue";
import View, { type ViewType } from "@/utils/views";
import Maps, { type MapsType } from "@/utils/maps";
import { isDark } from "@/utils/theme";
import { loadSavedMapCamera, saveMapCamera, settings } from "@/utils/settings";
import type { DeepLinkCamera } from "@/utils/deepLink";
import { canShowInstallButton, triggerInstallAction } from "@/utils/pwa";
import { getMapStyle } from "@/scripts/mapStyles";
import {
  buildAreasGeoJson,
  buildMovementsGeoJson,
  computeZoneTravelTime,
  evaluateQuadraticArc,
  type ActiveMovementArc,
  type ActiveZonePulse,
  type SelectedMovement,
} from "@/scripts/polygons";
import {
  overviewAreaOptionsFactory,
  overviewPathOptionsFactory,
} from "@/scripts/mapOptionsFactory";
import {
  evaluatePolyline,
  getStreetRoute,
  getStreetRoutePolyline,
  loadStreetRoutes,
  streetRoutes,
} from "@/scripts/streetRoutes";
import {
  calculateDate,
  formatDurationSeconds,
  haversineDistanceMeters,
  sampleHourlyMedian,
  sampleHourlyValue,
} from "@/utils/utils";
import { t } from "@/i18n";

const props = defineProps<{
  view: ViewType;
  maps: MapsType;
  date: string;
  hour: number;
  minute: number;
  areas: Area[];
  crowding: CrowdingByDate;
  attendance: AttendanceByDate;
  movements: MovementsByDate;
  medians: MediansByDate;
  selectedAreaId: string | null;
  selectedMovement: SelectedMovement | null;
  initialCamera?: DeepLinkCamera | null;
  suppressInitialCameraSave?: boolean;
}>();

const emit = defineEmits<{
  "update:maps": [newMap: MapsType];
  "select-area": [zoneId: string | null];
  "select-movement": [movement: SelectedMovement | null];
  "camera-change": [camera: DeepLinkCamera];
  share: [];
}>();

const accentColorVar = computed(() => {
  switch (props.view) {
    case View.Crowding:
      return "var(--view-crowding)";
    case View.Attendance:
      return "var(--view-attendance)";
    case View.Movements:
      return "var(--view-movements)";
    case View.Medians:
      return "var(--view-medians)";
    default:
      return "var(--view-areas)";
  }
});

const mapContainer = ref<HTMLDivElement | null>(null);
const map = shallowRef<maplibregl.Map | null>(null);
const mapBearing = ref<number>(0);
const mapPitch = ref<number>(settings.skyline3d ? 48 : 0);

const handleCompassRotate = (nextBearing: number) => {
  map.value?.setBearing(nextBearing);
};

const handleResetNorth = () => {
  map.value?.easeTo({ bearing: 0, duration: 420 });
};
let hoveredAreaId: string | number | null = null;
let hoveredArcKey: string | null = null;
let layersReady = false;

type HoverTarget =
  | { kind: "area"; zoneId: string; x: number; y: number }
  | { kind: "movement"; fromId: string; toId: string; x: number; y: number }
  | {
      kind: "corridor";
      streetName: string;
      fromId: string;
      toId: string;
      value: number;
      medianSec?: number;
      speedKmh?: number;
      x: number;
      y: number;
    };

const hoverTarget = ref<HoverTarget | null>(null);

const areaById = computed(() => new Map(props.areas.map((a) => [a.zone_id, a])));

const hoverTooltip = computed(() => {
  const target = hoverTarget.value;
  if (!target) return null;

  const interpolated = settings.dataMode === "interpolated";
  const nextDate =
    props.hour === 23 && interpolated && props.minute > 0 ? calculateDate(props.date, 1) : null;

  const containerW = mapContainer.value?.clientWidth ?? window.innerWidth;
  const clampedX = Math.max(110, Math.min(containerW - 110, target.x));
  const flipBelow = target.y < 120;
  const clampedY = flipBelow ? target.y + 18 : target.y - 14;

  if (target.kind === "corridor") {
    const fromName = areaById.value.get(target.fromId)?.zone_name ?? target.fromId;
    const toName = areaById.value.get(target.toId)?.zone_name ?? target.toId;
    const streetTitle = target.streetName || t("popup.unnamedStreet");
    const spdKmh = target.speedKmh ?? 0;
    const spdStr =
      spdKmh > 0
        ? spdKmh < 10
          ? `${spdKmh.toFixed(1)} km/h`
          : `${Math.round(spdKmh)} km/h`
        : "";
    const badge =
      props.view === View.Medians
        ? target.value > 0
          ? formatDurationSeconds(target.value)
          : t("sheet.noData")
        : `${target.value}`;
    const detail =
      props.view === View.Medians
        ? spdStr
          ? `${spdStr} · ${fromName} → ${toName}`
          : `${fromName} → ${toName}`
        : props.view === View.Areas
          ? [
              (target.medianSec ?? 0) > 0 ? formatDurationSeconds(target.medianSec!) : "",
              spdStr,
              `${fromName} → ${toName}`,
            ]
              .filter(Boolean)
              .join(" · ")
          : `${t("popup.corridorFlow")} · ${fromName} → ${toName}`;

    return {
      title: streetTitle,
      badge,
      detail,
      accent:
        props.view === View.Medians
          ? "var(--view-medians)"
          : props.view === View.Areas
            ? overviewPathOptionsFactory(target.value, spdKmh).color
            : "var(--view-movements)",
      x: clampedX,
      y: clampedY,
      flipBelow,
    };
  }

  if (target.kind === "movement") {
    const fromAreaObj = areaById.value.get(target.fromId);
    const toAreaObj = areaById.value.get(target.toId);
    const fromName = fromAreaObj?.zone_name ?? target.fromId;
    const toName = toAreaObj?.zone_name ?? target.toId;
    const passVal = sampleHourlyValue(
      props.movements[props.date]?.[target.fromId]?.[target.toId],
      props.hour,
      props.minute,
      interpolated,
      nextDate ? props.movements[nextDate]?.[target.fromId]?.[target.toId]?.[0] : undefined
    );
    const medVal = sampleHourlyMedian(
      props.medians[props.date]?.[target.fromId]?.[target.toId],
      props.hour,
      props.minute,
      interpolated,
      nextDate ? props.medians[nextDate]?.[target.fromId]?.[target.toId]?.[0] : undefined
    );
    const pass = Number.isFinite(passVal) && passVal > 0 ? Math.round(passVal) : 0;
    const med = Number.isFinite(medVal) && medVal > 0 ? Math.round(medVal) : 0;
    const routeDistM =
      (streetRoutes.value
        ? getStreetRoute(target.fromId, target.toId, streetRoutes.value)?.distMeters
        : undefined) ??
      (fromAreaObj && toAreaObj
        ? haversineDistanceMeters(
            fromAreaObj.latitude,
            fromAreaObj.longitude,
            toAreaObj.latitude,
            toAreaObj.longitude
          )
        : 0);
    const movSpeedKmh = routeDistM > 0 && med > 0 ? (routeDistM / med) * 3.6 : 0;
    const spdStr =
      movSpeedKmh > 0
        ? movSpeedKmh < 10
          ? `${movSpeedKmh.toFixed(1)} km/h`
          : `${Math.round(movSpeedKmh)} km/h`
        : "";

    let badge = "";
    let detail = "";
    if (props.view === View.Medians) {
      badge = med > 0 ? formatDurationSeconds(med) : t("sheet.noData");
      detail = [spdStr, pass > 0 ? `${pass} ${t("sheet.passengers").toLowerCase()}` : ""]
        .filter(Boolean)
        .join(" · ");
    } else {
      badge = pass > 0 ? `${pass}` : t("sheet.noData");
      detail =
        pass > 0
          ? [
              t("sheet.passengers").toLowerCase(),
              med > 0 ? formatDurationSeconds(med) : "",
              props.view === View.Areas ? spdStr : "",
            ]
              .filter(Boolean)
              .join(" · ")
          : "";
    }

    return {
      title: `${fromName} → ${toName}`,
      badge,
      detail,
      accent:
        props.view === View.Medians
          ? "var(--view-medians)"
          : props.view === View.Areas
            ? overviewPathOptionsFactory(pass, movSpeedKmh).color
            : "var(--view-movements)",
      x: clampedX,
      y: clampedY,
      flipBelow,
    };
  }

  const area = areaById.value.get(target.zoneId);
  if (!area) return null;

  const crowdVal = sampleHourlyValue(
    props.crowding[props.date]?.[area.zone_id],
    props.hour,
    props.minute,
    interpolated,
    nextDate ? props.crowding[nextDate]?.[area.zone_id]?.[0] : undefined
  );
  const attVal = sampleHourlyValue(
    props.attendance[props.date]?.[area.zone_id],
    props.hour,
    props.minute,
    interpolated,
    nextDate ? props.attendance[nextDate]?.[area.zone_id]?.[0] : undefined
  );
  const crowd = Number.isFinite(crowdVal) && crowdVal > 0 ? Math.round(crowdVal) : 0;
  const att = Number.isFinite(attVal) && attVal > 0 ? Math.round(attVal) : 0;

  let badge = "";
  let detail = "";
  let accent = accentColorVar.value;

  if (props.view === View.Crowding) {
    badge = crowd > 0 ? `${crowd}` : t("sheet.noData");
    detail = crowd > 0 ? t("sheet.crowding") : "";
  } else if (props.view === View.Attendance) {
    badge = att > 0 ? `${att}` : t("sheet.noData");
    detail = att > 0 ? t("sheet.attendance") : "";
  } else if (props.view === View.Movements) {
    const daily = props.movements[props.date];
    const nextDay = nextDate ? props.movements[nextDate] : undefined;
    let inflow = 0;
    let outflow = 0;
    if (daily) {
      for (const fromId of Object.keys(daily)) {
        const dests = daily[fromId];
        if (!dests) continue;
        if (fromId === area.zone_id) {
          for (const toId of Object.keys(dests)) {
            if (toId === fromId) continue;
            const v = sampleHourlyValue(
              dests[toId],
              props.hour,
              props.minute,
              interpolated,
              nextDay?.[fromId]?.[toId]?.[0]
            );
            if (Number.isFinite(v) && v > 0) outflow += v;
          }
        } else if (dests[area.zone_id]) {
          const v = sampleHourlyValue(
            dests[area.zone_id],
            props.hour,
            props.minute,
            interpolated,
            nextDay?.[fromId]?.[area.zone_id]?.[0]
          );
          if (Number.isFinite(v) && v > 0) inflow += v;
        }
      }
    }
    const total = inflow + outflow;
    if (total > 0) {
      const net = Math.round(inflow - outflow);
      badge = net > 0 ? `+${net}` : `${net}`;
      detail =
        net > 0
          ? t("sheet.filling")
          : net < 0
            ? t("sheet.emptying")
            : t("sheet.balanced");
    } else {
      badge = t("sheet.noData");
      detail = t("sheet.netFlow");
    }
  } else if (props.view === View.Medians) {
    // Touch streetRoutes.value so hover speed updates once street-routes.json loads
    void streetRoutes.value;
    const tt = computeZoneTravelTime({
      zoneId: area.zone_id,
      areas: props.areas,
      date: props.date,
      hour: props.hour,
      minute: props.minute,
      interpolated,
      movements: props.movements,
      medians: props.medians,
      useStreetDistance: settings.movementPathMode !== "arcs",
    });
    if (tt.hasData && tt.avgOverallSec > 0) {
      badge = formatDurationSeconds(Math.round(tt.avgOverallSec));
      const spd =
        tt.avgSpeedKmh > 0
          ? tt.avgSpeedKmh < 10
            ? `${tt.avgSpeedKmh.toFixed(1)} km/h`
            : `${Math.round(tt.avgSpeedKmh)} km/h`
          : "";
      detail = spd ? `${t("sheet.avgTrip")} · ${spd}` : t("sheet.avgTrip");
    } else {
      badge = t("sheet.noData");
      detail = t("sheet.avgTrip");
    }
  } else {
    accent = overviewAreaOptionsFactory(crowd, att).color;
    const daily = props.movements[props.date];
    const nextDay = nextDate ? props.movements[nextDate] : undefined;
    let inflow = 0;
    let outflow = 0;
    if (daily) {
      for (const fromId of Object.keys(daily)) {
        const dests = daily[fromId];
        if (!dests) continue;
        if (fromId === area.zone_id) {
          for (const toId of Object.keys(dests)) {
            if (toId === fromId) continue;
            const v = sampleHourlyValue(
              dests[toId],
              props.hour,
              props.minute,
              interpolated,
              nextDay?.[fromId]?.[toId]?.[0]
            );
            if (Number.isFinite(v) && v > 0) outflow += v;
          }
        } else if (dests[area.zone_id]) {
          const v = sampleHourlyValue(
            dests[area.zone_id],
            props.hour,
            props.minute,
            interpolated,
            nextDay?.[fromId]?.[area.zone_id]?.[0]
          );
          if (Number.isFinite(v) && v > 0) inflow += v;
        }
      }
    }
    const netPart =
      inflow + outflow > 0
        ? ` · ${Math.round(inflow - outflow) > 0 ? `+${Math.round(inflow - outflow)}` : Math.round(inflow - outflow)} ${t("sheet.netFlow").toLowerCase()}`
        : "";
    if (crowd > 0 && att > 0) {
      badge = `${crowd}`;
      detail = `${t("sheet.crowding")} · ${att} ${t("sheet.attendance")}${netPart}`;
    } else if (crowd > 0) {
      badge = `${crowd}`;
      detail = `${t("sheet.crowding")}${netPart}`;
    } else if (att > 0) {
      badge = `${att}`;
      detail = `${t("sheet.attendance")}${netPart}`;
    } else if (inflow + outflow > 0) {
      const net = Math.round(inflow - outflow);
      badge = net > 0 ? `+${net}` : `${net}`;
      detail = t("sheet.netFlow");
    } else {
      badge = t("sheet.noData");
      detail = "";
    }
  }

  return {
    title: area.zone_name,
    badge,
    detail,
    accent,
    x: clampedX,
    y: clampedY,
    flipBelow,
  };
});
let activeArcs: ActiveMovementArc[] = [];
let activePulses: ActiveZonePulse[] = [];
const arcPhases = new Map<string, number>();
const zonePhases = new Map<string, number>();
let animRafId: number | null = null;
let fromMarker: maplibregl.Marker | null = null;
let toMarker: maplibregl.Marker | null = null;

const AREAS_SOURCE = "bologna-areas";
const MOVEMENTS_SOURCE = "bologna-movements";
const PACKETS_SOURCE = "bologna-packets";
const AMBIENT_SOURCE = "bologna-ambient";

function clearEndpointMarkers() {
  fromMarker?.remove();
  fromMarker = null;
  toMarker?.remove();
  toMarker = null;
}

type EndpointPlacement = "top" | "bottom" | "left" | "right";

function createEndpointBadgeElement(
  role: "from" | "to",
  zoneName: string,
  placement: EndpointPlacement
): HTMLDivElement {
  const wrap = document.createElement("div");
  wrap.className = `endpoint-marker endpoint-${role} place-${placement}`;

  const dot = document.createElement("span");
  dot.className = "endpoint-dot";

  const pill = document.createElement("span");
  pill.className = "endpoint-pill";

  const tag = document.createElement("span");
  tag.className = "endpoint-tag";
  tag.textContent = role === "from" ? t("sheet.fromBadge") : t("sheet.toBadge");

  const label = document.createElement("span");
  label.className = "endpoint-name";
  label.textContent = zoneName;

  pill.appendChild(tag);
  pill.appendChild(label);
  wrap.appendChild(dot);
  wrap.appendChild(pill);
  return wrap;
}

function syncEndpointMarkers() {
  clearEndpointMarkers();
  const m = map.value;
  const mov = props.selectedMovement;
  if (!m || !mov) return;

  const fromArea = props.areas.find((a) => a.zone_id === mov.fromId);
  const toArea = props.areas.find((a) => a.zone_id === mov.toId);
  if (!fromArea || !toArea) return;

  // Position FROM and TO label pills away from each other around their polygon-centered dots
  const dLat = fromArea.latitude - toArea.latitude;
  const dLon = (fromArea.longitude - toArea.longitude) * Math.cos((fromArea.latitude * Math.PI) / 180);
  let fromPlace: EndpointPlacement;
  let toPlace: EndpointPlacement;

  if (Math.abs(dLat) >= Math.abs(dLon) * 0.4) {
    fromPlace = dLat >= 0 ? "top" : "bottom";
    toPlace = dLat >= 0 ? "bottom" : "top";
  } else {
    fromPlace = dLon <= 0 ? "left" : "right";
    toPlace = dLon <= 0 ? "right" : "left";
  }

  fromMarker = new maplibregl.Marker({
    element: createEndpointBadgeElement("from", fromArea.zone_name, fromPlace),
    anchor: "center",
  })
    .setLngLat([fromArea.longitude, fromArea.latitude])
    .addTo(m);

  toMarker = new maplibregl.Marker({
    element: createEndpointBadgeElement("to", toArea.zone_name, toPlace),
    anchor: "center",
  })
    .setLngLat([toArea.longitude, toArea.latitude])
    .addTo(m);
}

// --- Unified Ambient WebGL Animation Loop ---
// Drives:
//   - Crowding: warm breathing glow halos over busy zones
//   - Attendance: expanding concentric footfall ripple rings from zone centroids
//   - Movements & Medians: refined directional packets scaling with passenger count & speed

function stopAmbientLoop() {
  if (animRafId !== null) {
    cancelAnimationFrame(animRafId);
    animRafId = null;
  }
}

function clearDynamicSources() {
  const m = map.value;
  if (!m || !layersReady) return;
  const empty: FeatureCollection<Point> = { type: "FeatureCollection", features: [] };
  (m.getSource(PACKETS_SOURCE) as maplibregl.GeoJSONSource | undefined)?.setData(empty);
  (m.getSource(AMBIENT_SOURCE) as maplibregl.GeoJSONSource | undefined)?.setData(empty);
}

function shouldRunAmbientLoop(): boolean {
  if (!settings.ambientAnimations) return false;
  if (props.view === View.Areas || props.view === View.Movements || props.view === View.Medians) {
    return activeArcs.length > 0;
  }
  if (props.view === View.Crowding || props.view === View.Attendance) {
    return activePulses.length > 0;
  }
  return false;
}

function startAmbientLoop() {
  stopAmbientLoop();
  if (!shouldRunAmbientLoop()) {
    clearDynamicSources();
    return;
  }

  let lastFrameMs = performance.now();

  const tick = (nowMs: number) => {
    animRafId = requestAnimationFrame(tick);
    if (document.hidden) {
      lastFrameMs = nowMs;
      return;
    }
    const rawDt = nowMs - lastFrameMs;
    if (rawDt < 32) return;
    const dtMs = Math.min(rawDt, 80); // Clamp frame delta so tab switches never jump
    lastFrameMs = nowMs;

    const m = map.value;
    if (!m || !layersReady) return;

    if (props.view === View.Areas || props.view === View.Movements || props.view === View.Medians) {
      const src = m.getSource(PACKETS_SOURCE) as maplibregl.GeoJSONSource | undefined;
      if (!src) return;

      const features: Feature<Point>[] = [];
      for (let i = 0; i < activeArcs.length; i++) {
        const arc = activeArcs[i]!;
        const count = arc.dimmed
          ? 1
          : arc.passengers >= 180
            ? 4
            : arc.passengers >= 70
              ? 3
              : arc.passengers >= 20
                ? 2
                : 1;

        let periodMs = 3600;
        if (arc.medianSeconds > 0 && arc.distanceMeters > 0) {
          const speedMps = arc.distanceMeters / arc.medianSeconds;
          const speedNorm = Math.max(0, Math.min(1, Math.sqrt(speedMps / 3.2)));
          periodMs = 5800 - speedNorm * 4000;
        } else {
          periodMs = 3200 + ((i * 271) % 1000);
        }

        const passNorm = Math.min(1, Math.sqrt(Math.max(0, arc.passengers) / 250));
        const baseRadius = arc.selected
          ? 2.8 + passNorm * 0.7
          : arc.dimmed
            ? 1.2
            : 1.5 + passNorm * 1.1;

        // Real-world packet radius (meters) with proximity guardrails across both street & arc modes
        let packetRadiusM = 0;
        if (!arc.dimmed && (arc.distanceMeters <= 0 || arc.distanceMeters >= 130)) {
          let meters = arc.selected ? 3.1 : 2.0 + Math.min(0.95, arc.weight * 0.14);
          if (settings.fullStreetWidth) meters *= 1.24;
          if (arc.distanceMeters > 0) {
            const distScale = Math.min(1, Math.max(0.45, (arc.distanceMeters - 110) / 170));
            meters = Math.min(meters * distScale, arc.distanceMeters * 0.015);
          }
          if (meters >= 1.3) {
            packetRadiusM = Math.round(meters * 10) / 10;
          }
        }

        // Incremental phase integration avoids phase jumps when periodMs interpolates smoothly!
        const prevPhase = arcPhases.get(arc.arcKey) ?? ((i * 0.37) % 1);
        const phase = (prevPhase + dtMs / periodMs) % 1;
        arcPhases.set(arc.arcKey, phase);

        for (let k = 0; k < count; k++) {
          const tParam = (phase + k / count) % 1;
          const coord = arc.polyline
            ? evaluatePolyline(
                arc.polyline.coords,
                arc.polyline.cumDist,
                arc.polyline.totalDist,
                tParam
              )
            : evaluateQuadraticArc(arc.from, arc.to, tParam);
          const edgeFade = Math.min(tParam / 0.1, (1 - tParam) / 0.1, 1);
          const opacity = (arc.dimmed ? 0.22 : 0.92) * edgeFade;

          features.push({
            type: "Feature",
            properties: {
              color: arc.color,
              radius: baseRadius,
              packet_radius_m: packetRadiusM,
              opacity,
              selected: arc.selected,
            },
            geometry: { type: "Point", coordinates: coord },
          });
        }
      }

      src.setData({ type: "FeatureCollection", features });
      (m.getSource(AMBIENT_SOURCE) as maplibregl.GeoJSONSource | undefined)?.setData({
        type: "FeatureCollection",
        features: [],
      });
    } else if (props.view === View.Crowding) {
      // Crowding: warm breathing glow aura pulsing smoothly on packed zones
      const src = m.getSource(AMBIENT_SOURCE) as maplibregl.GeoJSONSource | undefined;
      if (!src) return;

      const features: Feature<Point>[] = [];
      for (let i = 0; i < activePulses.length; i++) {
        const z = activePulses[i]!;
        const periodMs = 3600 - z.intensity * 1800;
        const prevPhase = zonePhases.get(z.zoneId) ?? ((i * 0.19) % 1);
        const phase = (prevPhase + dtMs / periodMs) % 1;
        zonePhases.set(z.zoneId, phase);

        const breathe = (Math.sin(phase * Math.PI * 2) + 1) / 2;
        const glowRadiusM =
          z.radiusMeters * (1.15 + 0.45 * z.intensity + breathe * (0.22 + 0.18 * z.intensity));

        features.push({
          type: "Feature",
          properties: {
            kind: "glow",
            color: z.color,
            radius: 7 + z.intensity * 12 + breathe * (2.5 + z.intensity * 4.5),
            radius_m: Math.round(glowRadiusM * 10) / 10,
            opacity: (0.12 + z.intensity * 0.22) * (0.55 + 0.45 * breathe),
          },
          geometry: { type: "Point", coordinates: z.coord },
        });
      }

      src.setData({ type: "FeatureCollection", features });
      (m.getSource(PACKETS_SOURCE) as maplibregl.GeoJSONSource | undefined)?.setData({
        type: "FeatureCollection",
        features: [],
      });
    } else if (props.view === View.Attendance) {
      // Attendance: thin expanding footfall ripple rings radiating outward from zone centroids
      const src = m.getSource(AMBIENT_SOURCE) as maplibregl.GeoJSONSource | undefined;
      if (!src) return;

      const features: Feature<Point>[] = [];
      for (let i = 0; i < activePulses.length; i++) {
        const z = activePulses[i]!;
        const periodMs = 3400 - z.intensity * 1400;
        const ringCount = z.intensity > 0.55 ? 2 : 1;
        const prevPhase = zonePhases.get(z.zoneId) ?? ((i * 0.29) % 1);
        const phase = (prevPhase + dtMs / periodMs) % 1;
        zonePhases.set(z.zoneId, phase);

        const minRadiusM = z.radiusMeters * 0.22;
        const maxRadiusM = z.radiusMeters * (1.15 + 0.55 * z.intensity);

        for (let r = 0; r < ringCount; r++) {
          const p = (phase + r / ringCount) % 1;
          const eased = 1 - Math.pow(1 - p, 2);
          const maxRadius = 8 + z.intensity * 16;
          const rippleRadiusM = minRadiusM + eased * (maxRadiusM - minRadiusM);
          const fade = Math.sin(p * Math.PI) * (1 - p * 0.6);

          features.push({
            type: "Feature",
            properties: {
              kind: "ripple",
              color: z.color,
              radius: 2.5 + eased * maxRadius,
              radius_m: Math.round(rippleRadiusM * 10) / 10,
              opacity: Math.max(0, fade * (0.28 + z.intensity * 0.48)),
            },
            geometry: { type: "Point", coordinates: z.coord },
          });
        }
      }

      src.setData({ type: "FeatureCollection", features });
      (m.getSource(PACKETS_SOURCE) as maplibregl.GeoJSONSource | undefined)?.setData({
        type: "FeatureCollection",
        features: [],
      });
    }
  };

  animRafId = requestAnimationFrame(tick);
}

function syncSkylineMode() {
  const m = map.value;
  if (!m || !layersReady) return;

  const is3d = settings.skyline3d;
  if (m.getLayer("areas-extrusion")) {
    m.setLayoutProperty("areas-extrusion", "visibility", is3d ? "visible" : "none");
  }
  if (m.getLayer("areas-fill")) {
    // Keep flat fill slightly muted underneath 3D extrusions so base footprint stays sharp
    m.setPaintProperty("areas-fill", "fill-opacity", is3d
      ? 0.25
      : [
          "case",
          ["boolean", ["get", "selected"], false],
          0.78,
          ["boolean", ["feature-state", "hover"], false],
          0.68,
          ["get", "fillOpacity"],
        ]
    );
  }
}

function syncGeoJsonSources() {
  const m = map.value;
  if (!m || !layersReady) return;

  const interpolated = settings.dataMode === "interpolated";
  const areasSource = m.getSource(AREAS_SOURCE) as maplibregl.GeoJSONSource | undefined;
  const movementsSource = m.getSource(MOVEMENTS_SOURCE) as maplibregl.GeoJSONSource | undefined;

  if (areasSource) {
    const builtAreas = buildAreasGeoJson({
      areas: props.areas,
      view: props.view,
      date: props.date,
      hour: props.hour,
      minute: props.minute,
      interpolated,
      crowding: props.crowding,
      attendance: props.attendance,
      movements: props.movements,
      medians: props.medians,
      selectedAreaId: props.selectedAreaId,
      selectedMovement: props.selectedMovement,
    });
    areasSource.setData(builtAreas.geoJson);
    activePulses = builtAreas.pulses;
  }

  if (movementsSource) {
    const builtMov = buildMovementsGeoJson({
      areas: props.areas,
      view: props.view,
      date: props.date,
      hour: props.hour,
      minute: props.minute,
      interpolated,
      movements: props.movements,
      medians: props.medians,
      selectedMovement: props.selectedMovement,
      hoveredArcKey,
      pathMode: settings.movementPathMode,
      fullStreetWidth: settings.fullStreetWidth,
      streetRoutes: streetRoutes.value,
    });
    movementsSource.setData(builtMov.geoJson);
    activeArcs = builtMov.arcs;
  }

  if (shouldRunAmbientLoop()) {
    if (animRafId === null) startAmbientLoop();
  } else {
    stopAmbientLoop();
    clearDynamicSources();
  }
}

function mountDataLayers(m: maplibregl.Map) {
  layersReady = false;

  if (!m.getSource(AREAS_SOURCE)) {
    m.addSource(AREAS_SOURCE, {
      type: "geojson",
      promoteId: "zone_id",
      data: { type: "FeatureCollection", features: [] },
    });
  }

  if (!m.getSource(MOVEMENTS_SOURCE)) {
    m.addSource(MOVEMENTS_SOURCE, {
      type: "geojson",
      data: { type: "FeatureCollection", features: [] },
    });
  }

  if (!m.getSource(PACKETS_SOURCE)) {
    m.addSource(PACKETS_SOURCE, {
      type: "geojson",
      data: { type: "FeatureCollection", features: [] },
    });
  }

  if (!m.getSource(AMBIENT_SOURCE)) {
    m.addSource(AMBIENT_SOURCE, {
      type: "geojson",
      data: { type: "FeatureCollection", features: [] },
    });
  }

  // Crowding warm breathing glow (drawn softly beneath polygons/outlines, base-2 real-world zoom scaling)
  if (!m.getLayer("areas-crowding-glow")) {
    m.addLayer({
      id: "areas-crowding-glow",
      type: "circle",
      source: AMBIENT_SOURCE,
      filter: ["==", ["get", "kind"], "glow"],
      paint: {
        "circle-radius": [
          "interpolate",
          ["exponential", 2],
          ["zoom"],
          10,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 14, ["max", ["*", ["get", "radius"], 0.24], ["*", ["get", "radius_m"], 0.0183]]],
            ["*", ["get", "radius"], 0.24],
          ],
          11.5,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 28, ["max", ["*", ["get", "radius"], 0.52], ["*", ["get", "radius_m"], 0.0519]]],
            ["*", ["get", "radius"], 0.52],
          ],
          12.6,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 54, ["max", ["get", "radius"], ["*", ["get", "radius_m"], 0.1112]]],
            ["get", "radius"],
          ],
          14.5,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 130, ["max", ["*", ["get", "radius"], 1.35], ["*", ["get", "radius_m"], 0.415]]],
            ["*", ["get", "radius"], 1.35],
          ],
          16.5,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 210, ["*", ["get", "radius_m"], 1.66]],
            ["*", ["get", "radius"], 1.8],
          ],
          18,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 260, ["*", ["get", "radius_m"], 4.695]],
            ["*", ["get", "radius"], 2.3],
          ],
          19.5,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 300, ["*", ["get", "radius_m"], 13.28]],
            ["*", ["get", "radius"], 2.8],
          ],
        ],
        "circle-color": ["get", "color"],
        "circle-opacity": ["get", "opacity"],
        "circle-blur": 0.9,
        "circle-pitch-alignment": "map",
        "circle-pitch-scale": "map",
      },
    });
  }

  // Flat 2D polygon fill with smooth GPU color & opacity transitions
  if (!m.getLayer("areas-fill")) {
    m.addLayer({
      id: "areas-fill",
      type: "fill",
      source: AREAS_SOURCE,
      paint: {
        "fill-color": ["get", "fillColor"],
        "fill-color-transition": { duration: 220 },
        "fill-opacity": [
          "case",
          ["boolean", ["get", "selected"], false],
          0.78,
          ["boolean", ["feature-state", "hover"], false],
          0.68,
          ["get", "fillOpacity"],
        ],
        "fill-opacity-transition": { duration: 220 },
      },
    });
  }

  // Optional 3D Living Skyline extrusion across ALL 4 data views!
  if (!m.getLayer("areas-extrusion")) {
    m.addLayer({
      id: "areas-extrusion",
      type: "fill-extrusion",
      source: AREAS_SOURCE,
      layout: {
        visibility: settings.skyline3d ? "visible" : "none",
      },
      paint: {
        "fill-extrusion-color": ["get", "fillColor"],
        "fill-extrusion-color-transition": { duration: 220 },
        "fill-extrusion-height": ["get", "extrusionHeight"],
        "fill-extrusion-height-transition": { duration: 280 },
        "fill-extrusion-base": 0,
        "fill-extrusion-opacity": 0.84,
      },
    });
  }

  if (!m.getLayer("areas-outline")) {
    m.addLayer({
      id: "areas-outline",
      type: "line",
      source: AREAS_SOURCE,
      paint: {
        "line-color": [
          "case",
          ["==", ["get", "endpointRole"], "from"],
          "#22C55E",
          ["==", ["get", "endpointRole"], "to"],
          "#F43F5E",
          ["boolean", ["get", "selected"], false],
          isDark.value ? "#FFFFFF" : "#111827",
          ["get", "strokeColor"],
        ],
        "line-width": [
          "case",
          ["!=", ["get", "endpointRole"], ""],
          3.2,
          ["boolean", ["get", "selected"], false],
          3,
          ["boolean", ["feature-state", "hover"], false],
          2.2,
          1.2,
        ],
      },
    });
  }

  // Attendance expanding ripple rings (base-2 real-world zoom scaling + zoom-scaled stroke)
  if (!m.getLayer("areas-attendance-ripples")) {
    m.addLayer({
      id: "areas-attendance-ripples",
      type: "circle",
      source: AMBIENT_SOURCE,
      filter: ["==", ["get", "kind"], "ripple"],
      paint: {
        "circle-radius": [
          "interpolate",
          ["exponential", 2],
          ["zoom"],
          10,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 12, ["max", ["*", ["get", "radius"], 0.24], ["*", ["get", "radius_m"], 0.0183]]],
            ["*", ["get", "radius"], 0.24],
          ],
          11.5,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 24, ["max", ["*", ["get", "radius"], 0.52], ["*", ["get", "radius_m"], 0.0519]]],
            ["*", ["get", "radius"], 0.52],
          ],
          12.6,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 48, ["max", ["get", "radius"], ["*", ["get", "radius_m"], 0.1112]]],
            ["get", "radius"],
          ],
          14.5,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 120, ["max", ["*", ["get", "radius"], 1.25], ["*", ["get", "radius_m"], 0.415]]],
            ["*", ["get", "radius"], 1.25],
          ],
          16.5,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 195, ["*", ["get", "radius_m"], 1.66]],
            ["*", ["get", "radius"], 1.7],
          ],
          18,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 245, ["*", ["get", "radius_m"], 4.695]],
            ["*", ["get", "radius"], 2.2],
          ],
          19.5,
          [
            "case",
            [">", ["coalesce", ["get", "radius_m"], 0], 0],
            ["min", 280, ["*", ["get", "radius_m"], 13.28]],
            ["*", ["get", "radius"], 2.6],
          ],
        ],
        "circle-color": "transparent",
        "circle-stroke-color": ["get", "color"],
        "circle-stroke-width": [
          "interpolate",
          ["linear"],
          ["zoom"],
          10,
          1.0,
          12.6,
          1.5,
          16,
          2.2,
          19.5,
          3.0,
        ],
        "circle-stroke-opacity": ["get", "opacity"],
        "circle-pitch-alignment": "map",
        "circle-pitch-scale": "map",
      },
    });
  }

  // High-contrast casing behind selected or hovered movement arc
  if (!m.getLayer("movements-casing")) {
    m.addLayer({
      id: "movements-casing",
      type: "line",
      source: MOVEMENTS_SOURCE,
      filter: ["any", ["==", ["get", "selected"], true], ["==", ["get", "hovered"], true]],
      layout: {
        "line-cap": "round",
        "line-join": "round",
      },
      paint: {
        "line-color": isDark.value ? "#FFFFFF" : "#111827",
        "line-width": [
          "interpolate",
          ["exponential", 2],
          ["zoom"],
          12.6,
          [
            "case",
            ["boolean", ["get", "selected"], false],
            ["+", ["get", "weight"], 6],
            ["+", ["get", "weight"], 3.5],
          ],
          15.0,
          [
            "case",
            [">", ["coalesce", ["get", "street_width_m"], 0], 0],
            [
              "+",
              ["max", ["*", ["get", "weight"], 1.1], ["*", ["get", "street_width_m"], 0.42]],
              ["case", ["boolean", ["get", "selected"], false], 6.5, 4],
            ],
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 1.35], 7],
            ["+", ["*", ["get", "weight"], 1.35], 4.2],
          ],
          16.5,
          [
            "case",
            [">", ["coalesce", ["get", "street_width_m"], 0], 0],
            [
              "+",
              ["min", 16, ["*", ["get", "street_width_m"], 1.15]],
              ["case", ["boolean", ["get", "selected"], false], 6.5, 4],
            ],
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 1.65], 8],
            ["+", ["*", ["get", "weight"], 1.65], 4.8],
          ],
          18,
          [
            "case",
            [">", ["coalesce", ["get", "street_width_m"], 0], 0],
            [
              "+",
              ["min", 24, ["*", ["get", "street_width_m"], 2.35]],
              ["case", ["boolean", ["get", "selected"], false], 7, 4.5],
            ],
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 2], 9],
            ["+", ["*", ["get", "weight"], 2], 5.5],
          ],
          19.5,
          [
            "case",
            [">", ["coalesce", ["get", "street_width_m"], 0], 0],
            [
              "+",
              ["min", 30, ["*", ["get", "street_width_m"], 3.4]],
              ["case", ["boolean", ["get", "selected"], false], 7.5, 5],
            ],
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 2.2], 9.5],
            ["+", ["*", ["get", "weight"], 2.2], 6],
          ],
        ],
        "line-opacity": [
          "case",
          ["boolean", ["get", "selected"], false],
          0.9,
          0.45,
        ],
      },
    });
  }

  if (!m.getLayer("movements-line")) {
    m.addLayer({
      id: "movements-line",
      type: "line",
      source: MOVEMENTS_SOURCE,
      layout: {
        "line-cap": "round",
        "line-join": "round",
      },
      paint: {
        "line-color": ["get", "color"],
        "line-width": [
          "interpolate",
          ["exponential", 2],
          ["zoom"],
          12.6,
          [
            "case",
            ["boolean", ["get", "selected"], false],
            ["+", ["get", "weight"], 2.6],
            ["boolean", ["get", "hovered"], false],
            ["+", ["get", "weight"], 1.4],
            ["get", "weight"],
          ],
          15.0,
          [
            "case",
            [">", ["coalesce", ["get", "street_width_m"], 0], 0],
            [
              "+",
              ["max", ["*", ["get", "weight"], 1.1], ["*", ["get", "street_width_m"], 0.42]],
              [
                "case",
                ["boolean", ["get", "selected"], false],
                2,
                ["boolean", ["get", "hovered"], false],
                1,
                0,
              ],
            ],
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 1.35], 3],
            ["boolean", ["get", "hovered"], false],
            ["+", ["*", ["get", "weight"], 1.35], 1.6],
            ["*", ["get", "weight"], 1.35],
          ],
          16.5,
          [
            "case",
            [">", ["coalesce", ["get", "street_width_m"], 0], 0],
            [
              "+",
              ["min", 16, ["*", ["get", "street_width_m"], 1.15]],
              [
                "case",
                ["boolean", ["get", "selected"], false],
                1.8,
                ["boolean", ["get", "hovered"], false],
                1,
                0,
              ],
            ],
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 1.65], 3.5],
            ["boolean", ["get", "hovered"], false],
            ["+", ["*", ["get", "weight"], 1.65], 2],
            ["*", ["get", "weight"], 1.65],
          ],
          18,
          [
            "case",
            [">", ["coalesce", ["get", "street_width_m"], 0], 0],
            [
              "+",
              ["min", 24, ["*", ["get", "street_width_m"], 2.35]],
              [
                "case",
                ["boolean", ["get", "selected"], false],
                2,
                ["boolean", ["get", "hovered"], false],
                1.2,
                0,
              ],
            ],
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 2], 4],
            ["boolean", ["get", "hovered"], false],
            ["+", ["*", ["get", "weight"], 2], 2.2],
            ["*", ["get", "weight"], 2],
          ],
          19.5,
          [
            "case",
            [">", ["coalesce", ["get", "street_width_m"], 0], 0],
            [
              "+",
              ["min", 30, ["*", ["get", "street_width_m"], 3.4]],
              [
                "case",
                ["boolean", ["get", "selected"], false],
                2,
                ["boolean", ["get", "hovered"], false],
                1.2,
                0,
              ],
            ],
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 2.2], 4.2],
            ["boolean", ["get", "hovered"], false],
            ["+", ["*", ["get", "weight"], 2.2], 2.4],
            ["*", ["get", "weight"], 2.2],
          ],
        ],
        "line-opacity": [
          "case",
          ["boolean", ["get", "selected"], false],
          ["case", [">", ["coalesce", ["get", "street_width_m"], 0], 0], 0.9, 1],
          ["boolean", ["get", "hovered"], false],
          0.96,
          ["boolean", ["get", "dimmed"], false],
          0.18,
          [">", ["coalesce", ["get", "street_width_m"], 0], 0],
          0.72,
          0.84,
        ],
      },
    });
  }

  if (!m.getLayer("movements-packets-halo")) {
    m.addLayer({
      id: "movements-packets-halo",
      type: "circle",
      source: PACKETS_SOURCE,
      paint: {
        "circle-radius": [
          "interpolate",
          ["exponential", 2],
          ["zoom"],
          12.6,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["max", ["*", ["get", "radius"], 1.75], ["min", 8.5, ["*", ["get", "packet_radius_m"], 0.42]]],
            ["*", ["get", "radius"], 1.75],
          ],
          15.0,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["max", ["*", ["get", "radius"], 2.3], ["min", 11.5, ["*", ["get", "packet_radius_m"], 1.05]]],
            ["*", ["get", "radius"], 2.3],
          ],
          16.5,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["min", 15, ["*", ["get", "packet_radius_m"], 2.4]],
            ["*", ["get", "radius"], 2.8],
          ],
          18,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["min", 19.5, ["*", ["get", "packet_radius_m"], 4.4]],
            ["*", ["get", "radius"], 3.4],
          ],
          19.5,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["min", 24, ["*", ["get", "packet_radius_m"], 6.0]],
            ["*", ["get", "radius"], 3.8],
          ],
        ],
        "circle-color": ["get", "color"],
        "circle-opacity": ["*", ["get", "opacity"], 0.26],
        "circle-blur": 0.65,
      },
    });
  }

  if (!m.getLayer("movements-packets-core")) {
    m.addLayer({
      id: "movements-packets-core",
      type: "circle",
      source: PACKETS_SOURCE,
      paint: {
        "circle-radius": [
          "interpolate",
          ["exponential", 2],
          ["zoom"],
          12.6,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["max", ["get", "radius"], ["min", 4.5, ["*", ["get", "packet_radius_m"], 0.22]]],
            ["get", "radius"],
          ],
          15.0,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["max", ["*", ["get", "radius"], 1.2], ["min", 5.8, ["*", ["get", "packet_radius_m"], 0.55]]],
            ["*", ["get", "radius"], 1.3],
          ],
          16.5,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["min", 7.6, ["*", ["get", "packet_radius_m"], 1.25]],
            ["*", ["get", "radius"], 1.55],
          ],
          18,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["min", 9.8, ["*", ["get", "packet_radius_m"], 2.35]],
            ["*", ["get", "radius"], 1.85],
          ],
          19.5,
          [
            "case",
            [">", ["coalesce", ["get", "packet_radius_m"], 0], 0],
            ["min", 12, ["*", ["get", "packet_radius_m"], 3.2]],
            ["*", ["get", "radius"], 2.05],
          ],
        ],
        "circle-color": "#FFFFFF",
        "circle-stroke-color": ["get", "color"],
        "circle-stroke-width": [
          "interpolate",
          ["linear"],
          ["zoom"],
          12.6,
          1.1,
          16.5,
          1.7,
          19.5,
          2.3,
        ],
        "circle-opacity": ["get", "opacity"],
        "circle-stroke-opacity": ["get", "opacity"],
      },
    });
  }

  if (!m.getLayer("movements-hit")) {
    m.addLayer({
      id: "movements-hit",
      type: "line",
      source: MOVEMENTS_SOURCE,
      paint: {
        "line-width": 18,
        "line-opacity": 0,
      },
    });
  }

  layersReady = true;
  syncPlaceLabelsVisibility();
  syncSkylineMode();
  syncGeoJsonSources();
  syncEndpointMarkers();
}

function syncPlaceLabelsVisibility(visible: boolean = settings.showPlaceLabels) {
  const m = map.value;
  if (!m || !m.getLayer("pois")) return;
  m.setLayoutProperty("pois", "visibility", visible ? "visible" : "none");
}

function getFitPadding(kind: "area" | "movement"): maplibregl.PaddingOptions {
  const isDesktop = window.innerWidth >= 960;
  if (!isDesktop) {
    // Mobile: center the selection vertically between the bottom of the TopBar (10 + 56 = 66px)
    // and the top edge of the open BottomSheet.
    const sheetEl = document.querySelector<HTMLElement>(".m3e-sheet");
    const sheetHeight =
      sheetEl && sheetEl.offsetHeight > 0
        ? sheetEl.offsetHeight
        : Math.round(Math.min(window.innerHeight * 0.62, 520));
    const topBarExtent = 66;
    const vMargin = kind === "movement" ? 24 : 18;
    const hMargin = Math.min(56, Math.max(24, Math.floor((window.innerWidth - 180) / 2)));
    return {
      top: topBarExtent + vMargin,
      right: hMargin,
      bottom: sheetHeight + vMargin,
      left: hMargin,
    };
  }

  // Desktop: center the selection horizontally in the total viewport width (equal left/right padding)
  // while keeping vertical breathing room between TopBar and BottomDock.
  const sideMargin = kind === "movement" ? 120 : 96;

  return {
    top: kind === "movement" ? 104 : 92,
    right: sideMargin,
    bottom: kind === "movement" ? 200 : 184,
    left: sideMargin,
  };
}

let savedCamera: { center: [number, number]; zoom: number } | null = null;

function captureCameraBeforeFocus() {
  const m = map.value;
  if (!m || savedCamera !== null) return;
  const c = m.getCenter();
  savedCamera = { center: [c.lng, c.lat], zoom: m.getZoom() };
}

function restorePreviousCamera() {
  const m = map.value;
  if (!m || !savedCamera) {
    savedCamera = null;
    return;
  }
  const target = savedCamera;
  savedCamera = null;
  m.easeTo({
    center: target.center,
    zoom: target.zoom,
    duration: 500,
  });
}

function getCamera(): DeepLinkCamera {
  const m = map.value;
  if (!m) {
    const fallback = props.initialCamera ?? loadSavedMapCamera();
    return {
      lat: fallback.lat,
      lon: fallback.lon,
      zoom: fallback.zoom,
      bearing: props.initialCamera?.bearing ?? 0,
    };
  }
  const c = m.getCenter();
  return {
    lat: c.lat,
    lon: c.lng,
    zoom: m.getZoom(),
    bearing: m.getBearing(),
  };
}

/**
 * Grab a clean copy of the WebGL MapLibre canvas on demand without enabling
 * `preserveDrawingBuffer: true` permanently (zero FPS penalty during normal browsing).
 * Supports a temporary `showPlaceLabels` override that immediately restores the live map.
 */
function captureMapCanvas(options?: { showPlaceLabels?: boolean }): Promise<HTMLCanvasElement | null> {
  const m = map.value;
  if (!m) return Promise.resolve(null);
  const targetPois = options?.showPlaceLabels ?? settings.showPlaceLabels;
  const needsPoiOverride = targetPois !== settings.showPlaceLabels && Boolean(m.getLayer("pois"));

  return new Promise((resolve) => {
    let settled = false;
    const restore = () => {
      if (needsPoiOverride) {
        syncPlaceLabelsVisibility(settings.showPlaceLabels);
      }
    };
    const grabFrame = () => {
      const finish = () => {
        if (settled) return;
        settled = true;
        let copy: HTMLCanvasElement | null = null;
        try {
          const src = m.getCanvas();
          if (src && src.width > 0 && src.height > 0) {
            const c = document.createElement("canvas");
            c.width = src.width;
            c.height = src.height;
            const ctx = c.getContext("2d");
            if (ctx) {
              ctx.drawImage(src, 0, 0);
              copy = c;
            }
          }
        } catch {
          copy = null;
        } finally {
          restore();
        }
        resolve(copy);
      };
      m.once("render", finish);
      m.triggerRepaint();
      window.setTimeout(() => {
        if (!settled) {
          settled = true;
          restore();
          resolve(null);
        }
      }, 1200);
    };

    if (needsPoiOverride) {
      syncPlaceLabelsVisibility(targetPois);
      m.triggerRepaint();
      // Hiding POIs settles on the next frame; temporarily revealing them waits past MapLibre's 300ms symbol fade
      const settleMs = targetPois ? 340 : 40;
      window.setTimeout(grabFrame, settleMs);
    } else {
      grabFrame();
    }
  });
}

function getRawMapCanvas(): HTMLCanvasElement | null {
  return map.value?.getCanvas() ?? null;
}

function setPoiVisibilityOverride(show: boolean | null): Promise<void> {
  const m = map.value;
  if (!m || !m.getLayer("pois")) return Promise.resolve();
  const target = show === null ? settings.showPlaceLabels : show;
  const currentVis = m.getLayoutProperty("pois", "visibility");
  const currentShown = currentVis !== "none";
  syncPlaceLabelsVisibility(target);
  m.triggerRepaint();
  if (target === currentShown) return Promise.resolve();
  const settleMs = target ? 340 : 40;
  return new Promise((resolve) => window.setTimeout(resolve, settleMs));
}

function subscribeMapRender(cb: (canvas: HTMLCanvasElement) => void): () => void {
  const m = map.value;
  if (!m) return () => {};
  const handler = () => {
    const c = m.getCanvas();
    if (c && c.width > 0 && c.height > 0) cb(c);
  };
  m.on("render", handler);
  return () => {
    m.off("render", handler);
  };
}

function triggerMapRepaint() {
  map.value?.triggerRepaint();
}

defineExpose({
  restorePreviousCamera,
  getCamera,
  captureMapCanvas,
  getRawMapCanvas,
  setPoiVisibilityOverride,
  subscribeMapRender,
  triggerMapRepaint,
});

function scheduleFitArea(zoneId: string) {
  captureCameraBeforeFocus();
  void nextTick(() => fitAreaBounds(zoneId));
}

function scheduleFitMovement(fromId: string, toId: string) {
  captureCameraBeforeFocus();
  void nextTick(() => fitMovementBounds(fromId, toId));
}

function fitAreaBounds(zoneId: string) {
  const m = map.value;
  if (!m) return;
  const area = props.areas.find((a) => a.zone_id === zoneId);
  if (!area || area.coordinates.length === 0) return;

  const bounds = new maplibregl.LngLatBounds();
  for (const [lat, lon] of area.coordinates) {
    bounds.extend([lon, lat]);
  }
  const ne = bounds.getNorthEast();
  const sw = bounds.getSouthWest();
  const approxArea = Math.abs((ne.lat - sw.lat) * (ne.lng - sw.lng));

  // Balanced neighborhood-preserving zoom caps (avoids over-zooming tiny zones to z18)
  let maxZoom = 15.0;
  if (approxArea < 0.0000015) maxZoom = 16.6;
  else if (approxArea < 0.000015) maxZoom = 15.8;

  m.fitBounds(bounds, {
    padding: getFitPadding("area"),
    bearing: m.getBearing(),
    maxZoom,
    duration: 500,
  });
}

function fitMovementBounds(fromId: string, toId: string) {
  const m = map.value;
  if (!m) return;
  const fromArea = props.areas.find((a) => a.zone_id === fromId);
  const toArea = props.areas.find((a) => a.zone_id === toId);
  if (!fromArea || !toArea) return;

  const bounds = new maplibregl.LngLatBounds()
    .extend([fromArea.longitude, fromArea.latitude])
    .extend([toArea.longitude, toArea.latitude]);

  if (settings.movementPathMode !== "arcs" && streetRoutes.value) {
    const polyline = getStreetRoutePolyline(fromId, toId, streetRoutes.value);
    if (polyline) {
      for (const pt of polyline.coords) {
        bounds.extend(pt);
      }
    }
  }

  m.fitBounds(bounds, {
    padding: getFitPadding("movement"),
    bearing: m.getBearing(),
    maxZoom: 16.0,
    duration: 500,
  });
}

onMounted(() => {
  if (!mapContainer.value) return;

  const initCam = props.initialCamera ?? loadSavedMapCamera();
  let allowCameraSave = !props.suppressInitialCameraSave;
  const initBearing = props.initialCamera?.bearing ?? 0;
  const m = new maplibregl.Map({
    container: mapContainer.value,
    style: getMapStyle(props.maps, isDark.value, settings.skyline3d),
    center: [initCam.lon, initCam.lat],
    zoom: initCam.zoom,
    bearing: initBearing,
    pitch: settings.skyline3d ? 48 : 0,
    minZoom: 10.5,
    maxZoom: 19,
    maxBounds: [
      [11.13, 44.37],
      [11.57, 44.63],
    ],
    scrollZoom: true,
    doubleClickZoom: true,
    dragRotate: true,
    pitchWithRotate: true,
    touchZoomRotate: true,
    touchPitch: true,
    maxPitch: 68,
    attributionControl: false,
  });

  m.touchZoomRotate.enableRotation();
  m.addControl(new maplibregl.NavigationControl({ showCompass: false }), "top-right");

  const syncCameraOrientation = () => {
    mapBearing.value = m.getBearing();
    mapPitch.value = m.getPitch();
  };
  syncCameraOrientation();
  m.on("rotate", syncCameraOrientation);
  m.on("pitch", syncCameraOrientation);
  m.on("dragstart", () => {
    allowCameraSave = true;
  });
  m.on("wheel", () => {
    allowCameraSave = true;
  });
  m.on("moveend", () => {
    syncCameraOrientation();
    const c = m.getCenter();
    const z = m.getZoom();
    const b = m.getBearing();
    emit("camera-change", { lat: c.lat, lon: c.lng, zoom: z, bearing: b });
    if (allowCameraSave && !props.selectedAreaId && !props.selectedMovement && savedCamera === null) {
      saveMapCamera(c.lat, c.lng, z);
    }
  });

  map.value = m;

  m.on("style.load", () => {
    mountDataLayers(m);
  });

  const AREA_PROXIMITY_PX = 10;

  const getActiveAreaLayers = (): string[] => {
    const candidates = settings.skyline3d ? ["areas-extrusion", "areas-fill"] : ["areas-fill"];
    return candidates.filter((id) => Boolean(m.getLayer(id)));
  };

  /**
   * Two-stage spatial lookup for Wi-Fi zones:
   * 1. Exact point hit inside a polygon (always wins).
   * 2. Small-area discoverability halo (±10px) picking the nearest zone centroid.
   */
  const findAreaAtPoint = (point: maplibregl.Point): string | null => {
    if (!layersReady) return null;
    const layers = getActiveAreaLayers();
    if (layers.length === 0) return null;

    const exact = m.queryRenderedFeatures(point, { layers });
    const exactId = String(exact[0]?.properties?.["zone_id"] ?? "");
    if (exactId) return exactId;

    const bbox: [maplibregl.PointLike, maplibregl.PointLike] = [
      [point.x - AREA_PROXIMITY_PX, point.y - AREA_PROXIMITY_PX],
      [point.x + AREA_PROXIMITY_PX, point.y + AREA_PROXIMITY_PX],
    ];
    const nearby = m.queryRenderedFeatures(bbox, { layers });
    if (nearby.length === 0) return null;

    let bestZoneId: string | null = null;
    let bestDistSq = Infinity;
    const seen = new Set<string>();

    for (const feat of nearby) {
      const zoneId = String(feat.properties?.["zone_id"] ?? "");
      if (!zoneId || seen.has(zoneId)) continue;
      seen.add(zoneId);
      const area = areaById.value.get(zoneId);
      if (!area) continue;
      const projected = m.project([area.longitude, area.latitude]);
      const dx = projected.x - point.x;
      const dy = projected.y - point.y;
      const distSq = dx * dx + dy * dy;
      if (distSq < bestDistSq) {
        bestDistSq = distSq;
        bestZoneId = zoneId;
      }
    }

    return bestZoneId;
  };

  const setHoveredArea = (zoneId: string | null) => {
    if (hoveredAreaId === zoneId) return;
    if (hoveredAreaId !== null && layersReady && m.getSource(AREAS_SOURCE)) {
      m.setFeatureState({ source: AREAS_SOURCE, id: hoveredAreaId }, { hover: false });
    }
    hoveredAreaId = zoneId;
    if (hoveredAreaId !== null && layersReady && m.getSource(AREAS_SOURCE)) {
      m.setFeatureState({ source: AREAS_SOURCE, id: hoveredAreaId }, { hover: true });
    }
  };

  const setHoveredArc = (arcKey: string | null) => {
    if (hoveredArcKey === arcKey) return;
    hoveredArcKey = arcKey;
    syncGeoJsonSources();
  };

  const clearHoverState = () => {
    m.getCanvas().style.cursor = "";
    setHoveredArea(null);
    setHoveredArc(null);
    hoverTarget.value = null;
  };

  m.on("mousemove", (e) => {
    if (!layersReady) return;

    if (
      (props.view === View.Areas || props.view === View.Movements || props.view === View.Medians) &&
      m.getLayer("movements-hit")
    ) {
      const movHits = m.queryRenderedFeatures(e.point, { layers: ["movements-hit"] });
      const hit = movHits[0];
      if (hit?.properties) {
        const key = String(hit.properties["arc_key"] ?? "");
        const fromId = String(hit.properties["from_id"] ?? "");
        const toId = String(hit.properties["to_id"] ?? "");
        const isCorridor = Boolean(hit.properties["is_corridor"]);
        if (key && fromId && toId) {
          m.getCanvas().style.cursor = "pointer";
          setHoveredArea(null);
          setHoveredArc(key);
          if (isCorridor) {
            hoverTarget.value = {
              kind: "corridor",
              streetName: String(hit.properties["street_name"] ?? ""),
              fromId,
              toId,
              value: Number(hit.properties["value"] ?? 0),
              medianSec: Number(hit.properties["median_sec"] ?? 0),
              speedKmh: Number(hit.properties["speed_kmh"] ?? 0),
              x: e.point.x,
              y: e.point.y,
            };
          } else {
            hoverTarget.value = {
              kind: "movement",
              fromId,
              toId,
              x: e.point.x,
              y: e.point.y,
            };
          }
          return;
        }
      }
    }

    setHoveredArc(null);

    const zoneId = findAreaAtPoint(e.point);
    if (zoneId) {
      m.getCanvas().style.cursor = "pointer";
      setHoveredArea(zoneId);
      hoverTarget.value = {
        kind: "area",
        zoneId,
        x: e.point.x,
        y: e.point.y,
      };
      return;
    }

    clearHoverState();
  });

  m.getCanvas().addEventListener("mouseleave", clearHoverState);
  m.on("dragstart", clearHoverState);
  m.on("zoomstart", clearHoverState);

  // Mobile long-press preview: hold on any area (~380ms) to show the same brief recap card as desktop hover
  let longPressTimer: ReturnType<typeof setTimeout> | null = null;
  let previewAutoHideTimer: ReturnType<typeof setTimeout> | null = null;
  let longPressStartX = 0;
  let longPressStartY = 0;
  let suppressNextClickUntil = 0;

  const cancelLongPress = () => {
    if (longPressTimer) {
      clearTimeout(longPressTimer);
      longPressTimer = null;
    }
  };

  const clearPreviewWithTimer = () => {
    if (previewAutoHideTimer) {
      clearTimeout(previewAutoHideTimer);
      previewAutoHideTimer = null;
    }
    clearHoverState();
  };

  const canvasEl = m.getCanvas();
  canvasEl.addEventListener(
    "touchstart",
    (e: TouchEvent) => {
      cancelLongPress();
      clearPreviewWithTimer();
      if (e.touches.length !== 1 || !layersReady) return;
      const touch = e.touches[0]!;
      const rect = canvasEl.getBoundingClientRect();
      const px = touch.clientX - rect.left;
      const py = touch.clientY - rect.top;
      longPressStartX = touch.clientX;
      longPressStartY = touch.clientY;

      longPressTimer = setTimeout(() => {
        longPressTimer = null;
        const tipY = Math.max(82, py - 24);
        const scheduleAutoHide = () => {
          suppressNextClickUntil = performance.now() + 450;
          if (typeof navigator !== "undefined" && typeof navigator.vibrate === "function") {
            navigator.vibrate(12);
          }
          previewAutoHideTimer = setTimeout(() => {
            previewAutoHideTimer = null;
            clearHoverState();
          }, 3800);
        };

        // 1. Check movement arcs / street corridors first (matching desktop hover)
        if (
          (props.view === View.Areas || props.view === View.Movements || props.view === View.Medians) &&
          m.getLayer("movements-hit")
        ) {
          const hitPad = 14;
          const movHits = m.queryRenderedFeatures(
            [
              [px - hitPad, py - hitPad],
              [px + hitPad, py + hitPad],
            ],
            { layers: ["movements-hit"] }
          );
          const hit = movHits[0];
          if (hit?.properties) {
            const key = String(hit.properties["arc_key"] ?? "");
            const fromId = String(hit.properties["from_id"] ?? "");
            const toId = String(hit.properties["to_id"] ?? "");
            const isCorridor = Boolean(hit.properties["is_corridor"]);
            if (key && fromId && toId) {
              setHoveredArea(null);
              setHoveredArc(key);
              if (isCorridor) {
                hoverTarget.value = {
                  kind: "corridor",
                  streetName: String(hit.properties["street_name"] ?? ""),
                  fromId,
                  toId,
                  value: Number(hit.properties["value"] ?? 0),
                  medianSec: Number(hit.properties["median_sec"] ?? 0),
                  speedKmh: Number(hit.properties["speed_kmh"] ?? 0),
                  x: px,
                  y: tipY,
                };
              } else {
                hoverTarget.value = {
                  kind: "movement",
                  fromId,
                  toId,
                  x: px,
                  y: tipY,
                };
              }
              scheduleAutoHide();
              return;
            }
          }
        }

        // 2. Fallback to areas (including 3D elevated polygons)
        const zoneId = findAreaAtPoint(new maplibregl.Point(px, py));
        if (!zoneId) return;
        setHoveredArc(null);
        setHoveredArea(zoneId);
        hoverTarget.value = {
          kind: "area",
          zoneId,
          x: px,
          y: tipY,
        };
        scheduleAutoHide();
      }, 380);
    },
    { passive: true }
  );

  canvasEl.addEventListener(
    "touchmove",
    (e: TouchEvent) => {
      if (!longPressTimer) return;
      if (e.touches.length !== 1) {
        cancelLongPress();
        return;
      }
      const touch = e.touches[0]!;
      const dx = touch.clientX - longPressStartX;
      const dy = touch.clientY - longPressStartY;
      if (dx * dx + dy * dy > 100) {
        cancelLongPress();
      }
    },
    { passive: true }
  );

  canvasEl.addEventListener("touchend", cancelLongPress, { passive: true });
  canvasEl.addEventListener("touchcancel", cancelLongPress, { passive: true });

  m.on("click", (e) => {
    if (performance.now() < suppressNextClickUntil) return;
    clearPreviewWithTimer();
    if (
      (props.view === View.Areas || props.view === View.Movements || props.view === View.Medians) &&
      m.getLayer("movements-hit")
    ) {
      const movHits = m.queryRenderedFeatures(e.point, { layers: ["movements-hit"] });
      const hit = movHits[0];
      if (hit?.properties) {
        const fromId = String(hit.properties["from_id"] ?? "");
        const toId = String(hit.properties["to_id"] ?? "");
        if (fromId && toId) {
          const sameMov =
            props.selectedMovement?.fromId === fromId &&
            props.selectedMovement?.toId === toId;
          emit("select-area", null);
          emit("select-movement", { fromId, toId });
          if (sameMov) scheduleFitMovement(fromId, toId);
          return;
        }
      }
    }

    const zoneId = findAreaAtPoint(e.point);
    if (zoneId) {
      const sameArea = props.selectedAreaId === zoneId;
      emit("select-movement", null);
      emit("select-area", zoneId);
      if (sameArea) scheduleFitArea(zoneId);
      return;
    }

    // Dismissing by tapping empty map leaves the user at their current camera position
    savedCamera = null;
    emit("select-area", null);
    emit("select-movement", null);
  });
});

onBeforeUnmount(() => {
  stopAmbientLoop();
  clearEndpointMarkers();
  map.value?.remove();
  map.value = null;
});

// React to basemap layer or light/dark theme change
watch([() => props.maps, isDark], ([newLayer, dark]) => {
  const m = map.value;
  if (!m) return;
  layersReady = false;
  hoveredAreaId = null;
  hoveredArcKey = null;
  hoverTarget.value = null;
  m.setStyle(getMapStyle(newLayer, dark, settings.skyline3d));
});

// Smooth camera pitch tilt, 3D architectural buildings, 3D terrain relief & Wi-Fi extrusion toggle
watch(
  () => settings.skyline3d,
  (enabled) => {
    const m = map.value;
    if (!m) return;

    // Reload self-hosted style to attach/detach 3D architectural buildings & 3D terrain relief cleanly across all styles
    layersReady = false;
    hoveredAreaId = null;
    hoveredArcKey = null;
    hoverTarget.value = null;
    m.setStyle(getMapStyle(props.maps, isDark.value, enabled));

    m.easeTo({
      pitch: enabled ? 48 : 0,
      bearing: enabled ? -14 : 0,
      duration: 600,
    });
  }
);

watch(
  () => settings.showPlaceLabels,
  (visible) => {
    syncPlaceLabelsVisibility(visible);
  }
);

watch(
  () => settings.ambientAnimations,
  () => {
    if (shouldRunAmbientLoop()) {
      startAmbientLoop();
    } else {
      stopAmbientLoop();
      clearDynamicSources();
    }
  }
);

// Lazy-load Bologna OSM street routes whenever needed (Overview / Passengers / Travel time)
watch(
  [() => props.view, () => settings.movementPathMode],
  ([v, mode]) => {
    if (mode !== "arcs" && (v === View.Areas || v === View.Movements || v === View.Medians)) {
      void loadStreetRoutes();
    }
  },
  { immediate: true }
);

// React to data, view, date, hour, minute, dataMode, pathMode, streetRoutes, or selection changes
watch(
  [
    () => props.areas,
    () => props.view,
    () => props.date,
    () => props.hour,
    () => props.minute,
    () => settings.dataMode,
    () => settings.movementPathMode,
    () => settings.fullStreetWidth,
    () => streetRoutes.value,
    () => props.crowding,
    () => props.attendance,
    () => props.movements,
    () => props.medians,
    () => props.selectedAreaId,
    () => props.selectedMovement,
  ],
  () => {
    syncGeoJsonSources();
    syncEndpointMarkers();
  },
  { deep: false }
);

watch(
  () => props.selectedAreaId,
  (zoneId) => {
    if (zoneId) scheduleFitArea(zoneId);
  }
);

watch(
  () => props.selectedMovement,
  (mov) => {
    if (mov) scheduleFitMovement(mov.fromId, mov.toId);
  }
);
</script>

<template>
  <div class="map-shell">
    <div ref="mapContainer" class="map-canvas" />
    <div
      v-if="hoverTooltip"
      class="map-hover-tooltip"
      :class="{ 'flip-below': hoverTooltip.flipBelow }"
      :style="{ left: `${hoverTooltip.x}px`, top: `${hoverTooltip.y}px` }"
      role="status"
      aria-live="off"
    >
      <span class="tooltip-dot" :style="{ backgroundColor: hoverTooltip.accent }" />
      <div class="tooltip-content">
        <span class="tooltip-title">{{ hoverTooltip.title }}</span>
        <span v-if="hoverTooltip.badge || hoverTooltip.detail" class="tooltip-meta">
          <strong v-if="hoverTooltip.badge" class="tooltip-value">{{ hoverTooltip.badge }}</strong>
          <span v-if="hoverTooltip.detail" class="tooltip-detail">{{ hoverTooltip.detail }}</span>
        </span>
      </div>
    </div>
    <Layers :current-map="maps" @map-change="emit('update:maps', $event)" />
    <div class="skyline-fab">
      <button
        :aria-pressed="settings.skyline3d"
        :aria-label="t('settings.skyline3d')"
        :title="t('settings.skyline3d')"
        @click="settings.skyline3d = !settings.skyline3d"
      >
        <svg
          v-if="settings.skyline3d"
          width="24"
          height="24"
          viewBox="0 -960 960 960"
          fill="currentColor"
          aria-hidden="true"
        >
          <path
            d="M530-279q-17 0-28.5-11.5T490-319v-321q0-17 11.5-28.5T530-680h93q97 0 148.5 51.5T823-480q0 97-52 149t-148 52h-93Zm35-72h55q66 0 97-31.5t31-97.5q0-66-31-97.5T620-609h-55v258Zm-289 81q-45 0-78-17.5T149-340q-7-14-1-29t20-22q14-7 28.5-1.5T219-373q8 16 22.5 24.5T276-340q28 0 45-15.5t17-42.5q0-26-18-43t-51-17h-2q-14 0-23-9t-9-23q0-14 9-23t23-9q30 0 45-14t15-37q0-23-14.5-36.5T274-623q-18 0-31 8t-21 22q-7 14-21 18t-28-3q-14-7-18-21t3-28q6-12 14.5-21.5T192-666q16-11 37-17t46-6q55 0 89.5 27.5T399-581q0 30-13.5 50.5T350-496v4q30 11 46 39t16 61q0 59-37.5 90.5T276-270Z"
          />
        </svg>
        <svg
          v-else
          width="24"
          height="24"
          viewBox="0 -960 960 960"
          fill="currentColor"
          aria-hidden="true"
        >
          <path
            d="M376-279H172q-11 0-18-7t-7-18v-32q0-5 1.5-10.5t6.5-8.5q51-41 84.5-68.5T292-478q16-22 24-41.5t8-46.5q0-23-17-39.5T266-622q-17 0-29.5 9.5T216-589q-7 13-20.5 18t-26.5-1q-14-7-17-22t3-29q14-32 45.5-49.5T266-690q63 0 97.5 32t34.5 90q0 37-14 69t-36 61q-23 31-46.5 50.5T249-346l2 3h125q14 0 23 9t9 23q0 14-9 23t-23 9Zm152-1q-17 0-28.5-11.5T488-320v-321q0-17 11.5-28.5T528-681h94q97 0 148.5 52T822-480q0 97-52 148.5T622-280h-94Zm36-72h54q66 0 97.5-31t31.5-97q0-66-31.5-97.5T618-609h-54v257Z"
          />
        </svg>
      </button>
    </div>
    <div class="share-fab">
      <button
        :title="t('share.mapTooltip')"
        :aria-label="t('share.mapTooltip')"
        @click="emit('share')"
      >
        <svg width="19" height="19" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
          <path
            d="M720-80q-50 0-85-35t-35-85q0-7 1-14.5t3-13.5L322-392q-17 15-38 23.5t-44 8.5q-50 0-85-35t-35-85q0-50 35-85t85-35q23 0 44 8.5t38 23.5l282-164q-2-6-3-13.5t-1-14.5q0-50 35-85t85-35q50 0 85 35t35 85q0 50-35 85t-85 35q-23 0-44-8.5T638-672L356-508q2 6 3 13.5t1 14.5q0 7-1 14.5t-3 13.5l282 164q17-15 38-23.5t44-8.5q50 0 85 35t35 85q0 50-35 85t-85 35Zm0-640q17 0 28.5-11.5T760-760q0-17-11.5-28.5T720-800q-17 0-28.5 11.5T680-760q0 17 11.5 28.5T720-720ZM240-440q17 0 28.5-11.5T280-480q0-17-11.5-28.5T240-520q-17 0-28.5 11.5T200-480q0 17 11.5 28.5T240-440Zm480 280q17 0 28.5-11.5T760-200q0-17-11.5-28.5T720-240q-17 0-28.5 11.5T680-200q0 17 11.5 28.5T720-160Z"
          />
        </svg>
      </button>
    </div>
    <div v-if="canShowInstallButton" class="install-fab">
      <button
        :title="t('pwa.installTitle')"
        :aria-label="t('pwa.installTitle')"
        @click="triggerInstallAction"
      >
        <svg width="20" height="20" viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true">
          <path
            d="M480-320 280-520l56-58 104 104v-326h80v326l104-104 56 58-200 200ZM240-160q-33 0-56.5-23.5T160-240v-120h80v120h480v-120h80v120q0 33-23.5 56.5T720-160H240Z"
          />
        </svg>
      </button>
    </div>
    <MapCompass
      :bearing="mapBearing"
      :pitch="mapPitch"
      :has-install-below-3d="canShowInstallButton"
      @rotate="handleCompassRotate"
      @reset-north="handleResetNorth"
    />
  </div>
</template>

<style lang="scss" scoped>
.map-shell {
  position: relative;
  width: 100%;
  height: 100%;
  touch-action: none;
}

.map-canvas {
  width: 100%;
  height: 100%;
  touch-action: none;
}

.map-hover-tooltip {
  position: absolute;
  z-index: 16;
  pointer-events: none;
  transform: translate(-50%, -100%);
  display: inline-flex;
  align-items: center;
  gap: 8px;
  max-width: 260px;
  padding: 7px 11px;
  border-radius: 14px;
  background: var(--md-surface-container-low);
  backdrop-filter: blur(16px) saturate(1.4);
  -webkit-backdrop-filter: blur(16px) saturate(1.4);
  border: 1px solid var(--md-outline-variant);
  box-shadow: var(--md-shadow-fab);
  color: var(--md-on-surface);
  will-change: left, top;

  &.flip-below {
    transform: translate(-50%, 0);
  }

  .tooltip-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    flex-shrink: 0;
  }

  .tooltip-content {
    display: flex;
    flex-direction: column;
    min-width: 0;
    gap: 1px;
  }

  .tooltip-title {
    font-family: var(--font-display);
    font-size: 12.5px;
    font-weight: 700;
    line-height: 1.25;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .tooltip-meta {
    display: inline-flex;
    align-items: baseline;
    gap: 5px;
    font-size: 11px;
    line-height: 1.25;
    font-variant-numeric: tabular-nums;
    white-space: nowrap;
  }

  .tooltip-value {
    font-weight: 700;
    color: var(--md-on-surface);
  }

  .tooltip-detail {
    color: var(--md-on-surface-variant);
    font-weight: 500;
  }
}
</style>

<style lang="scss">
// MapLibre HTML endpoint badges for selected movement FROM -> TO
// Zero-sized wrapper anchored at the exact polygon centroid so the dot is dead-center
// and the label pill floats neatly around it without shifting the dot off-center.
.endpoint-marker {
  position: relative;
  width: 0;
  height: 0;
  pointer-events: none;

  .endpoint-dot {
    position: absolute;
    left: 0;
    top: 0;
    transform: translate(-50%, -50%);
    width: 13px;
    height: 13px;
    border-radius: 50%;
    border: 2.5px solid #ffffff;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.45);
  }

  .endpoint-pill {
    position: absolute;
    display: inline-flex;
    align-items: center;
    gap: 5px;
    padding: 4px 9px 4px 5px;
    border-radius: 9999px;
    background: var(--md-surface-container-low);
    backdrop-filter: blur(14px);
    -webkit-backdrop-filter: blur(14px);
    border: 1px solid var(--md-outline-variant);
    box-shadow: var(--md-shadow-fab);
    font-family: var(--font-sans);
    font-size: 11.5px;
    font-weight: 600;
    color: var(--md-on-surface);
    white-space: nowrap;
  }

  &.place-top .endpoint-pill {
    left: 0;
    bottom: 12px;
    transform: translateX(-50%);
  }

  &.place-bottom .endpoint-pill {
    left: 0;
    top: 12px;
    transform: translateX(-50%);
  }

  &.place-left .endpoint-pill {
    right: 12px;
    top: 0;
    transform: translateY(-50%);
  }

  &.place-right .endpoint-pill {
    left: 12px;
    top: 0;
    transform: translateY(-50%);
  }

  .endpoint-tag {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    box-sizing: border-box;
    width: 44px;
    padding: 1px 4px;
    border-radius: 9999px;
    font-size: 9.5px;
    font-weight: 800;
    letter-spacing: 0.04em;
    color: #ffffff;
    flex-shrink: 0;
  }

  .endpoint-name {
    max-width: 160px;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  &.endpoint-from {
    .endpoint-dot,
    .endpoint-tag {
      background: #16a34a;
    }
  }

  &.endpoint-to {
    .endpoint-dot,
    .endpoint-tag {
      background: #e11d48;
    }
  }
}
</style>
