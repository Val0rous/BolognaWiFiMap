import type { StyleSpecification } from "maplibre-gl";
import Maps, { type MapsType } from "@/utils/maps";

/**
 * Keyless vector & raster basemap styles for MapLibre GL JS.
 * Phase 2 will swap Default (light/dark) directly to your self-hosted Bologna PMTiles on R2!
 */
export function getMapStyle(
  layer: MapsType,
  dark: boolean
): string | StyleSpecification {
  if (layer === Maps.Satellite) {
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

  if (layer === Maps.Terrain) {
    return {
      version: 8,
      sources: {
        "open-topo": {
          type: "raster",
          tiles: ["https://tile.opentopomap.org/{z}/{x}/{y}.png"],
          tileSize: 256,
          attribution: "&copy; OpenStreetMap contributors, SRTM | Style: &copy; OpenTopoMap",
          maxzoom: 17,
        },
      },
      layers: [
        {
          id: "terrain-layer",
          type: "raster",
          source: "open-topo",
        },
      ],
    };
  }

  // Default crisp vector styles (no API key required)
  return dark
    ? "https://basemaps.cartocdn.com/gl/dark-matter-gl-style/style.json"
    : "https://tiles.openfreemap.org/styles/positron";
}
