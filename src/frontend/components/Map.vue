<script setup lang="ts">
import { onMounted, ref, shallowRef, watch } from "vue";
import L from "leaflet";
import type {
  Area,
  AttendanceByDate,
  CrowdingByDate,
  MediansByDate,
  MovementsByDate,
} from "@shared/types";
import ViewButtons from "@/components/ViewButtons.vue";
import Layers from "@/components/Layers.vue";
import type { ViewType } from "@/utils/views";
import Maps, { type MapsType } from "@/utils/maps";
import { fetchAreas, fetchCrowdingAttendance, fetchMovements } from "@/scripts/api";
import {
  setupPolygons,
  updatePolygons,
  type MapDataStore,
} from "@/scripts/polygons";

const props = defineProps<{
  view: ViewType;
  maps: MapsType;
  date: string;
  hour: number;
}>();

const emit = defineEmits<{
  "update:view": [newView: ViewType];
  "update:maps": [newMap: MapsType];
}>();

const setView = (newView: ViewType) => {
  emit("update:view", newView);
};

const setMapLayer = (newLayer: MapsType) => {
  emit("update:maps", newLayer);
};

const areas = ref<Area[]>([]);
const crowding = ref<CrowdingByDate>({});
const attendance = ref<AttendanceByDate>({});
const movements = ref<MovementsByDate>({});
const medians = ref<MediansByDate>({});
const polygons = shallowRef<Record<string, L.Polygon>>({});
const polylines = shallowRef<L.Polyline[]>([]);
const clickedPolygon = shallowRef<L.Polygon | null>(null);

const map = shallowRef<L.Map>();
const mapContainer = ref<HTMLDivElement>();
const tileLayer = shallowRef<L.TileLayer | null>(null);

const data: MapDataStore = {
  areas,
  crowding,
  attendance,
  movements,
  medians,
  polygons,
  polylines,
  clickedPolygon,
};

// Keyless raster layers for Phase 1 (replaced by self-hosted R2 PMTiles + MapLibre GL in Phase 2)
const mapStyle = {
  openStreetMap: "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",
  esriStreets:
    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}",
  esriSatellite:
    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
  esriTopographic:
    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}",
} as const;

const attributions = {
  openStreetMap:
    '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
  esri: '&copy; <a href="https://www.esri.com/">Esri</a> & contributors',
} as const;

function resolveTileUrl(layer: MapsType): string {
  switch (layer) {
    case Maps.Default:
      return mapStyle.esriStreets;
    case Maps.Satellite:
      return mapStyle.esriSatellite;
    case Maps.Terrain:
      return mapStyle.esriTopographic;
    default:
      return mapStyle.openStreetMap;
  }
}

function attachTileLayer(mapInstance: L.Map, layer: MapsType): void {
  if (tileLayer.value) {
    mapInstance.removeLayer(tileLayer.value);
  }

  let fellBack = false;
  const primary = L.tileLayer(resolveTileUrl(layer), {
    minZoom: 2,
    maxZoom: 19,
    attribution: attributions.esri,
  }).addTo(mapInstance);

  primary.on("tileerror", (e) => {
    if (fellBack) return;
    fellBack = true;
    console.error("Map tile failed. Switching to OpenStreetMap...", e);
    mapInstance.removeLayer(primary);
    tileLayer.value = L.tileLayer(mapStyle.openStreetMap, {
      minZoom: 2,
      maxZoom: 19,
      attribution: attributions.openStreetMap,
    }).addTo(mapInstance);
  });

  tileLayer.value = primary;
}

onMounted(async () => {
  if (!mapContainer.value) return;

  const mapInstance = L.map(mapContainer.value).setView([44.4949, 11.3426], 13);
  map.value = mapInstance;
  attachTileLayer(mapInstance, props.maps);
  mapInstance.zoomControl.setPosition("topright");

  // Prevent scroll propagation for view buttons
  const buttonContainer = document.querySelector<HTMLElement>(".view-buttons");
  if (buttonContainer) {
    L.DomEvent.disableScrollPropagation(buttonContainer);
  }

  await Promise.all([
    fetchAreas(areas),
    fetchCrowdingAttendance(props.date, crowding, attendance),
    fetchMovements(props.date, movements, medians),
  ]);

  setupPolygons(props, data, map);
});

watch(
  () => props.maps,
  (newMapLayer) => {
    if (!map.value) return;
    attachTileLayer(map.value, newMapLayer);
  }
);

watch(
  [() => props.view, () => props.date, () => props.hour],
  async ([newView, newDate, newHour], [, oldDate]) => {
    await updatePolygons(props, data, map, newView, newDate, newHour, oldDate);
  }
);
</script>

<template>
  <div ref="mapContainer" class="map">
    <ViewButtons :current-view="view" @view-change="setView" />
    <Layers :current-map="maps" @map-change="setMapLayer" />
  </div>
</template>

<style lang="scss" scoped>
.map {
  height: 100%;
  width: 100%;
  box-sizing: border-box;
}
</style>
