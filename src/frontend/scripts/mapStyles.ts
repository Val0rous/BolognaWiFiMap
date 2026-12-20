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
    // Phase 2B: 100% self-hosted Regione Emilia-Romagna / AGEA 2023 20 cm/px orthophotos on R2!
    // Base pyramid covers the full Bologna metro (z10..z15, 512px = eff. z16);
    // Urban HD pyramid overlays all 81 Wi-Fi zones + 2km buffer (z16..z17, 512px = eff. z18 ~30cm/px),
    // topped with crisp hybrid street/place labels from our own `streets.pmtiles` + optional 3D terrain!
    const darkProtomaps = protomapsLayers("protomaps", namedFlavor("dark"), {
      lang: "it",
    }) as LayerSpecification[];
    const hybridLabelLayers = darkProtomaps.filter((l) => l.type === "symbol");

    const satSources: StyleSpecification["sources"] = {
      "bologna-satellite-base": {
        type: "raster",
        url: `pmtiles://${baseUrl}/satellite.pmtiles`,
        tileSize: 512,
        attribution:
          'Ortofoto AGEA 2023 &copy; <a href="https://geoportale.regione.emilia-romagna.it">Regione Emilia-Romagna</a>',
      },
      "bologna-satellite-hd": {
        type: "raster",
        url: `pmtiles://${baseUrl}/satellite_hd.pmtiles`,
        tileSize: 512,
        bounds: [11.24, 44.45, 11.425, 44.57],
      },
      protomaps: {
        type: "vector",
        url: `pmtiles://${baseUrl}/streets.pmtiles`,
        attribution:
          '&copy; <a href="https://openstreetmap.org">OpenStreetMap</a>',
      },
    };

    if (show3dBuildings) {
      satSources["bologna-terrain"] = {
        type: "raster-dem",
        url: `pmtiles://${baseUrl}/terrain.pmtiles`,
        encoding: "terrarium",
        tileSize: 512,
        attribution: '<a href="https://mapterhorn.com/attribution">&copy; Mapterhorn</a>',
      };
    }

    const satLayers: LayerSpecification[] = [
      {
        id: "satellite-base-layer",
        type: "raster",
        source: "bologna-satellite-base",
        paint: {
          "raster-fade-duration": 180,
        },
      },
      {
        id: "satellite-hd-layer",
        type: "raster",
        source: "bologna-satellite-hd",
        minzoom: 15.5,
        paint: {
          "raster-fade-duration": 180,
        },
      },
    ];

    if (show3dBuildings) {
      // Subtle translucent warm-terracotta 3D OSM building extrusions (Due Torri, San Petronio, palazzi)
      // letting the real 20cm aerial rooftop texture show through while giving true 3D city massing
      satLayers.push({
        id: "bologna-buildings-3d",
        type: "fill-extrusion",
        source: "protomaps",
        "source-layer": "buildings",
        minzoom: 13.2,
        paint: {
          "fill-extrusion-color": dark ? "#8c6252" : "#b9846c",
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
          "fill-extrusion-opacity": 0.36,
        },
      });
    }

    satLayers.push(...hybridLabelLayers);

    const satStyle: StyleSpecification = {
      version: 8,
      glyphs: "https://protomaps.github.io/basemaps-assets/fonts/{fontstack}/{range}.pbf",
      sprite: "https://protomaps.github.io/basemaps-assets/sprites/v4/dark",
      sources: satSources,
      layers: satLayers,
    };

    if (show3dBuildings) {
      satStyle.terrain = {
        source: "bologna-terrain",
        exaggeration: 1.25,
      };
    }

    return satStyle;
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
