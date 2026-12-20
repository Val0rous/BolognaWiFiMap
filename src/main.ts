import "maplibre-gl/dist/maplibre-gl.css";
import "@/styles/main.scss";

import { createApp } from "vue";
import { initThemeSync } from "@/utils/theme";
import App from "./App.vue";

initThemeSync();
createApp(App).mount("#app");
