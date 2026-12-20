import type { LayerSpecification, StyleSpecification } from "maplibre-gl";
import { layers as protomapsLayers, namedFlavor } from "@protomaps/basemaps";
import Maps, { type MapsType } from "@/utils/maps";

const PROD_TILES_BASE_URL = "https://tiles.valorous.dev/bologna";

/**
 * Resolve base URL for Bologna PMTiles:
 * - Local dev (`npm run dev`): served from `data/tiles/` via Vite's Range-enabled dev middleware
 * - Production build (`npm run deploy`): served from your Cloudflare R2 custom domain `tiles.valorous.dev/bologna`
 */
function getTilesBaseUrl(): string {
  const override = import.meta.env.VITE_TILES_BASE_URL as string | undefined;
  if (override) return override.replace(/\/$/, "");
  if (import.meta.env.DEV) {
    return `${window.location.origin}/local-tiles/bologna`;
  }
  return PROD_TILES_BASE_URL;
}

/**
 * Build subtle 3D architectural Bologna buildings layer (Le Due Torri, San Petronio, palazzi)
 * using real OSM height tags inside `streets.pmtiles`.
 */
function build3dBuildingsLayer(dark: boolean): LayerSpecification {
  return {
    id: "bologna-buildings-3d",
    type: "fill-extrusion",
    source: "protomaps",
    "source-layer": "buildings",
    minzoom: 13.2,
    layout: {
      visibility: "visible",
    },
    paint: {
      "fill-extrusion-color": dark ? "#2a3140" : "#d8dee9",
      "fill-extrusion-height": [
        "interpolate",
        ["linear"],
        ["zoom"],
        13.2,
        0,
        14.2,
        ["coalesce", ["get", "height"], 11],
      ],
      "fill-extrusion-base": ["coalesce", ["get", "min_height"], 0],
      "fill-extrusion-opacity": dark ? 0.55 : 0.6,
    },
  };
}

/**
 * Build self-hosted MapLibre GL StyleSpecification for Bologna Streets (Light/Dark),
 * Bologna Terrain (with Mapterhorn DEM hillshade & 3D relief), and Satellite.
 */
export function getMapStyle(
  layer: MapsType,
  dark: boolean,
  show3dBuildings = false
): StyleSpecification {
  const baseUrl = getTilesBaseUrl();

  if (layer === Maps.Satellite) {
    // Temporary Esri satellite until Phase 2B (self-hosted Emilia-Romagna 20cm orthophotos on R2)
    return {
      version: 8,
      sources: {
        "esri-satellite": {
          type: "raster",
          tiles: [
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
          ],
          tileSize: 256,
          attribution: "&copy; Esri & contributors",
          maxzoom: 19,
        },
      },
      layers: [
        {
          id: "satellite-layer",
          type: "raster",
          source: "esri-satellite",
        },
      ],
    };
  }

  const flavorName = dark ? "dark" : "light";
  const baseLayers = protomapsLayers("protomaps", namedFlavor(flavorName), {
    lang: "en",
  }) as LayerSpecification[];

  const sources: StyleSpecification["sources"] = {
    protomaps: {
      type: "vector",
      url: `pmtiles://${baseUrl}/streets.pmtiles`,
      attribution:
        '<a href="https://protomaps.com">Protomaps</a> &copy; <a href="https://openstreetmap.org">OpenStreetMap</a>',
    },
  };

  const finalLayers: LayerSpecification[] = [...baseLayers];

  if (layer === Maps.Terrain) {
    sources["bologna-terrain"] = {
      type: "raster-dem",
      url: `pmtiles://${baseUrl}/terrain.pmtiles`,
      encoding: "terrarium",
      tileSize: 512,
      attribution: '<a href="https://mapterhorn.com/attribution">&copy; Mapterhorn</a>',
    };

    // Insert crisp GPU hillshading right above landcover/earth layers so Colli Bolognesi pop!
    const hillshadeLayer: LayerSpecification = {
      id: "bologna-hillshade",
      type: "hillshade",
      source: "bologna-terrain",
      paint: {
        "hillshade-exaggeration": dark ? 0.55 : 0.65,
        "hillshade-illumination-anchor": "viewport",
        "hillshade-shadow-color": dark ? "#07090f" : "#5c6b7e",
        "hillshade-highlight-color": dark ? "#4a5568" : "#ffffff",
        "hillshade-accent-color": dark ? "#2d3748" : "#8d9db3",
      },
    };

    const roadsIndex = finalLayers.findIndex((l) => l.id.includes("roads"));
    if (roadsIndex > 0) {
      finalLayers.splice(roadsIndex, 0, hillshadeLayer);
    } else {
      finalLayers.splice(2, 0, hillshadeLayer);
    }
  }

  if (show3dBuildings) {
    // Insert 3D architectural buildings right before road/place labels so labels stay readable
    const firstLabelIndex = finalLayers.findIndex((l) => l.type === "symbol");
    const buildings3d = build3dBuildingsLayer(dark);
    if (firstLabelIndex !== -1) {
      finalLayers.splice(firstLabelIndex, 0, buildings3d);
    } else {
      finalLayers.push(buildings3d);
    }
  }

  const style: StyleSpecification = {
    version: 8,
    glyphs: "https://protomaps.github.io/basemaps-assets/fonts/{fontstack}/{range}.pbf",
    sprite: `https://protomaps.github.io/basemaps-assets/sprites/v4/${flavorName}`,
    sources,
    layers: finalLayers,
  };

  if (layer === Maps.Terrain && show3dBuildings) {
    style.terrain = {
      source: "bologna-terrain",
      exaggeration: 1.35,
    };
  }

  return style;
}
