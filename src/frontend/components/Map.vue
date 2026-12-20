<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from "vue";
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
import View, { type ViewType } from "@/utils/views";
import type { MapsType } from "@/utils/maps";
import { isDark } from "@/utils/theme";
import { settings } from "@/utils/settings";
import { getMapStyle } from "@/scripts/mapStyles";
import {
  buildAreasGeoJson,
  buildMovementsGeoJson,
  evaluateQuadraticArc,
  type ActiveMovementArc,
  type ActiveZonePulse,
  type SelectedMovement,
} from "@/scripts/polygons";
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
}>();

const emit = defineEmits<{
  "update:maps": [newMap: MapsType];
  "select-area": [zoneId: string | null];
  "select-movement": [movement: SelectedMovement | null];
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
let hoveredAreaId: string | number | null = null;
let hoveredArcKey: string | null = null;
let layersReady = false;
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

function createEndpointBadgeElement(
  role: "from" | "to",
  zoneName: string
): HTMLDivElement {
  const wrap = document.createElement("div");
  wrap.className = `endpoint-marker endpoint-${role}`;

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

  fromMarker = new maplibregl.Marker({
    element: createEndpointBadgeElement("from", fromArea.zone_name),
    anchor: "center",
  })
    .setLngLat([fromArea.longitude, fromArea.latitude])
    .addTo(m);

  toMarker = new maplibregl.Marker({
    element: createEndpointBadgeElement("to", toArea.zone_name),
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
  if (props.view === View.Movements || props.view === View.Medians) {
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

    if (props.view === View.Movements || props.view === View.Medians) {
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

        // Incremental phase integration avoids phase jumps when periodMs interpolates smoothly!
        const prevPhase = arcPhases.get(arc.arcKey) ?? ((i * 0.37) % 1);
        const phase = (prevPhase + dtMs / periodMs) % 1;
        arcPhases.set(arc.arcKey, phase);

        for (let k = 0; k < count; k++) {
          const tParam = (phase + k / count) % 1;
          const coord = evaluateQuadraticArc(arc.from, arc.to, tParam);
          const edgeFade = Math.min(tParam / 0.1, (1 - tParam) / 0.1, 1);
          const opacity = (arc.dimmed ? 0.22 : 0.92) * edgeFade;

          features.push({
            type: "Feature",
            properties: {
              color: arc.color,
              radius: baseRadius,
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

        features.push({
          type: "Feature",
          properties: {
            kind: "glow",
            color: z.color,
            radius: 10 + z.intensity * 22 + breathe * (5 + z.intensity * 8),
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

        for (let r = 0; r < ringCount; r++) {
          const p = (phase + r / ringCount) % 1;
          const eased = 1 - Math.pow(1 - p, 2);
          const maxRadius = 10 + z.intensity * 24;
          const fade = Math.sin(p * Math.PI) * (1 - p * 0.6);

          features.push({
            type: "Feature",
            properties: {
              kind: "ripple",
              color: z.color,
              radius: 3 + eased * maxRadius,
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

  // Crowding warm breathing glow (drawn softly beneath polygons/outlines)
  if (!m.getLayer("areas-crowding-glow")) {
    m.addLayer({
      id: "areas-crowding-glow",
      type: "circle",
      source: AMBIENT_SOURCE,
      filter: ["==", ["get", "kind"], "glow"],
      paint: {
        "circle-radius": [
          "interpolate",
          ["linear"],
          ["zoom"],
          12.6,
          ["get", "radius"],
          16,
          ["*", ["get", "radius"], 1.85],
        ],
        "circle-color": ["get", "color"],
        "circle-opacity": ["get", "opacity"],
        "circle-blur": 0.9,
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

  // Attendance expanding ripple rings
  if (!m.getLayer("areas-attendance-ripples")) {
    m.addLayer({
      id: "areas-attendance-ripples",
      type: "circle",
      source: AMBIENT_SOURCE,
      filter: ["==", ["get", "kind"], "ripple"],
      paint: {
        "circle-radius": [
          "interpolate",
          ["linear"],
          ["zoom"],
          12.6,
          ["get", "radius"],
          16,
          ["*", ["get", "radius"], 1.8],
        ],
        "circle-color": "transparent",
        "circle-stroke-color": ["get", "color"],
        "circle-stroke-width": 1.6,
        "circle-stroke-opacity": ["get", "opacity"],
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
          ["linear"],
          ["zoom"],
          12.6,
          [
            "case",
            ["boolean", ["get", "selected"], false],
            ["+", ["get", "weight"], 6],
            ["+", ["get", "weight"], 3.5],
          ],
          15.5,
          [
            "case",
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 1.45], 7.5],
            ["+", ["*", ["get", "weight"], 1.45], 4.5],
          ],
          18,
          [
            "case",
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 2], 9],
            ["+", ["*", ["get", "weight"], 2], 5.5],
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
          ["linear"],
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
          15.5,
          [
            "case",
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 1.45], 3.2],
            ["boolean", ["get", "hovered"], false],
            ["+", ["*", ["get", "weight"], 1.45], 1.8],
            ["*", ["get", "weight"], 1.45],
          ],
          18,
          [
            "case",
            ["boolean", ["get", "selected"], false],
            ["+", ["*", ["get", "weight"], 2], 4],
            ["boolean", ["get", "hovered"], false],
            ["+", ["*", ["get", "weight"], 2], 2.2],
            ["*", ["get", "weight"], 2],
          ],
        ],
        "line-opacity": [
          "case",
          ["boolean", ["get", "selected"], false],
          1,
          ["boolean", ["get", "hovered"], false],
          0.98,
          ["boolean", ["get", "dimmed"], false],
          0.18,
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
          ["linear"],
          ["zoom"],
          12.6,
          ["*", ["get", "radius"], 1.75],
          15.5,
          ["*", ["get", "radius"], 2.55],
          18,
          ["*", ["get", "radius"], 3.4],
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
          ["linear"],
          ["zoom"],
          12.6,
          ["get", "radius"],
          15.5,
          ["*", ["get", "radius"], 1.45],
          18,
          ["*", ["get", "radius"], 1.95],
        ],
        "circle-color": "#FFFFFF",
        "circle-stroke-color": ["get", "color"],
        "circle-stroke-width": [
          "interpolate",
          ["linear"],
          ["zoom"],
          12.6,
          1.0,
          18,
          1.8,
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
  syncSkylineMode();
  syncGeoJsonSources();
  syncEndpointMarkers();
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

  let maxZoom = 15;
  if (approxArea < 0.000001) maxZoom = 18;
  else if (approxArea < 0.00001) maxZoom = 16.5;

  m.fitBounds(bounds, {
    padding: { top: 96, right: 32, bottom: 260, left: 32 },
    maxZoom,
    duration: 550,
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

  m.fitBounds(bounds, {
    padding: { top: 110, right: 64, bottom: 290, left: 64 },
    maxZoom: 16,
    duration: 550,
  });
}

onMounted(() => {
  if (!mapContainer.value) return;

  const m = new maplibregl.Map({
    container: mapContainer.value,
    style: getMapStyle(props.maps, isDark.value),
    center: [11.3426, 44.4949],
    zoom: 12.6,
    pitch: settings.skyline3d ? 48 : 0,
    minZoom: 10,
    maxZoom: 19,
    scrollZoom: true,
    doubleClickZoom: true,
    touchZoomRotate: true,
    touchPitch: true,
    attributionControl: false,
  });

  m.addControl(new maplibregl.NavigationControl({ showCompass: false }), "top-right");
  m.addControl(new maplibregl.AttributionControl({ compact: true }), "top-left");

  map.value = m;

  m.on("style.load", () => {
    mountDataLayers(m);
  });

  const handleAreaHover = (e: maplibregl.MapLayerMouseEvent) => {
    m.getCanvas().style.cursor = "pointer";
    const feat = e.features?.[0];
    if (!feat || feat.id === undefined) return;
    if (hoveredAreaId !== null && hoveredAreaId !== feat.id) {
      m.setFeatureState({ source: AREAS_SOURCE, id: hoveredAreaId }, { hover: false });
    }
    hoveredAreaId = feat.id;
    m.setFeatureState({ source: AREAS_SOURCE, id: hoveredAreaId }, { hover: true });
  };

  const handleAreaLeave = () => {
    if (!hoveredArcKey) m.getCanvas().style.cursor = "";
    if (hoveredAreaId !== null) {
      m.setFeatureState({ source: AREAS_SOURCE, id: hoveredAreaId }, { hover: false });
      hoveredAreaId = null;
    }
  };

  m.on("mousemove", "areas-fill", handleAreaHover);
  m.on("mouseleave", "areas-fill", handleAreaLeave);
  m.on("mousemove", "areas-extrusion", handleAreaHover);
  m.on("mouseleave", "areas-extrusion", handleAreaLeave);

  m.on("mousemove", "movements-hit", (e) => {
    m.getCanvas().style.cursor = "pointer";
    const key = String(e.features?.[0]?.properties?.["arc_key"] ?? "");
    if (key && key !== hoveredArcKey) {
      hoveredArcKey = key;
      syncGeoJsonSources();
    }
  });

  m.on("mouseleave", "movements-hit", () => {
    if (hoveredAreaId === null) m.getCanvas().style.cursor = "";
    if (hoveredArcKey !== null) {
      hoveredArcKey = null;
      syncGeoJsonSources();
    }
  });

  m.on("click", (e) => {
    if (props.view === View.Movements || props.view === View.Medians) {
      const movHits = m.queryRenderedFeatures(e.point, { layers: ["movements-hit"] });
      const hit = movHits[0];
      if (hit?.properties) {
        const fromId = String(hit.properties["from_id"] ?? "");
        const toId = String(hit.properties["to_id"] ?? "");
        if (fromId && toId) {
          emit("select-area", null);
          emit("select-movement", { fromId, toId });
          fitMovementBounds(fromId, toId);
          return;
        }
      }
    }

    const queryLayers = settings.skyline3d ? ["areas-extrusion", "areas-fill"] : ["areas-fill"];
    const areaHits = m.queryRenderedFeatures(e.point, { layers: queryLayers });
    const areaHit = areaHits[0];
    if (areaHit?.properties) {
      const zoneId = String(areaHit.properties["zone_id"] ?? "");
      if (zoneId) {
        emit("select-movement", null);
        emit("select-area", zoneId);
        fitAreaBounds(zoneId);
        return;
      }
    }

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
  m.setStyle(getMapStyle(newLayer, dark));
});

// Smooth camera pitch tilt & extrusion visibility when 3D Living Skyline setting toggles
watch(
  () => settings.skyline3d,
  (enabled) => {
    syncSkylineMode();
    map.value?.easeTo({
      pitch: enabled ? 48 : 0,
      bearing: enabled ? -14 : 0,
      duration: 600,
    });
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

// React to data, view, date, hour, minute, dataMode, or selection changes
watch(
  [
    () => props.areas,
    () => props.view,
    () => props.date,
    () => props.hour,
    () => props.minute,
    () => settings.dataMode,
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
  () => props.selectedMovement,
  (mov) => {
    if (mov) fitMovementBounds(mov.fromId, mov.toId);
  }
);
</script>

<template>
  <div class="map-shell">
    <div ref="mapContainer" class="map-canvas" />
    <Layers :current-map="maps" @map-change="emit('update:maps', $event)" />
    <div class="skyline-fab">
      <button
        :class="{ active: settings.skyline3d }"
        :style="
          settings.skyline3d
            ? { backgroundColor: accentColorVar, borderColor: accentColorVar }
            : undefined
        "
        :aria-pressed="settings.skyline3d"
        :title="t('settings.skyline3d')"
        @click="settings.skyline3d = !settings.skyline3d"
      >
        3D
      </button>
    </div>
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
</style>

<style lang="scss">
// MapLibre HTML endpoint badges for selected movement FROM -> TO
.endpoint-marker {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  pointer-events: none;
  transform: translateY(-2px);

  .endpoint-dot {
    width: 12px;
    height: 12px;
    border-radius: 50%;
    flex-shrink: 0;
    border: 2.5px solid #ffffff;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.4);
  }

  .endpoint-pill {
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

  .endpoint-tag {
    padding: 1px 6px;
    border-radius: 9999px;
    font-size: 9.5px;
    font-weight: 800;
    letter-spacing: 0.04em;
    color: #ffffff;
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
