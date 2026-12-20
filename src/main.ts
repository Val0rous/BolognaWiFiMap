import "maplibre-gl/dist/maplibre-gl.css";
import "@/styles/main.scss";

import { createApp } from "vue";
import maplibregl from "maplibre-gl";
import { Protocol } from "pmtiles";
import { initThemeSync } from "@/utils/theme";
import { initPwaInstall } from "@/utils/pwa";
import { cleanupOldApiCaches } from "@/utils/persistentCache";
import App from "./App.vue";

// Register MapLibre `pmtiles://` protocol once for self-hosted Bologna R2 / local PMTiles
const pmtilesProtocol = new Protocol();
maplibregl.addProtocol("pmtiles", pmtilesProtocol.tile);

initThemeSync();
initPwaInstall();
void cleanupOldApiCaches();
createApp(App).mount("#app");
