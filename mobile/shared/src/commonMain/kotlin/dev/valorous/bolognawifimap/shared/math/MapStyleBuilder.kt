package dev.valorous.bolognawifimap.shared.math

import dev.valorous.bolognawifimap.shared.model.MapStyleType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Shared MapLibre Style v8 JSON builder for Android (MapLibre Android 13.8+)
 * and iOS/macOS (MapLibre Native 6.10+).
 *
 * Uses native `pmtiles://` protocol directly against `tiles.valorous.dev/bologna/` PMTiles archives
 * and pre-registers all Bologna Wi-Fi Map GeoJSON overlay sources & layers so Android and iOS
 * only have to push updated GeoJSON strings!
 */
object MapStyleBuilder {
    const val TILES_BASE_URL = "https://tiles.valorous.dev/bologna"
    const val AREAS_SOURCE = "bologna-areas"
    const val MOVEMENTS_SOURCE = "bologna-movements"
    const val PACKETS_SOURCE = "bologna-packets"
    const val AMBIENT_SOURCE = "bologna-ambient"

    const val LAYER_AREAS_FILL = "bologna-areas-fill"
    const val LAYER_AREAS_EXTRUSION = "bologna-areas-extrusion"
    const val LAYER_AREAS_LINE = "bologna-areas-line"
    const val LAYER_AREAS_SELECTED_LINE = "bologna-areas-selected-line"
    const val LAYER_MOVEMENTS_LINE = "bologna-movements-line"
    const val LAYER_MOVEMENTS_SELECTED_LINE = "bologna-movements-selected-line"
    const val LAYER_AMBIENT_CIRCLE = "bologna-ambient-circle"
    const val LAYER_PACKETS_CIRCLE = "bologna-packets-circle"

    private val EMPTY_GEOJSON = buildJsonObject {
        put("type", "FeatureCollection")
        put("features", JsonArray(emptyList()))
    }

    fun buildStyleJson(
        mapStyle: MapStyleType,
        dark: Boolean,
        is3d: Boolean,
    ): String {
        val flavor = if (dark || mapStyle == MapStyleType.Satellite) "dark" else "light"

        val sources = buildJsonObject {
            put("protomaps", buildJsonObject {
                put("type", "vector")
                put("url", "pmtiles://$TILES_BASE_URL/streets.pmtiles")
                put("attribution", "Protomaps & OpenStreetMap")
            })

            if (mapStyle == MapStyleType.Satellite) {
                put("bologna-satellite-base", buildJsonObject {
                    put("type", "raster")
                    put("url", "pmtiles://$TILES_BASE_URL/satellite.pmtiles")
                    put("tileSize", 512)
                    put("attribution", "Ortofoto AGEA 2023 Regione Emilia-Romagna")
                })
                put("bologna-satellite-hd", buildJsonObject {
                    put("type", "raster")
                    put("url", "pmtiles://$TILES_BASE_URL/satellite_hd.pmtiles")
                    put("tileSize", 512)
                    put("bounds", buildJsonArray {
                        add(JsonPrimitive(11.24))
                        add(JsonPrimitive(44.45))
                        add(JsonPrimitive(11.425))
                        add(JsonPrimitive(44.57))
                    })
                })
            }

            if (mapStyle == MapStyleType.Terrain || (mapStyle == MapStyleType.Satellite && is3d)) {
                put("bologna-terrain", buildJsonObject {
                    put("type", "raster-dem")
                    put("url", "pmtiles://$TILES_BASE_URL/terrain.pmtiles")
                    put("encoding", "terrarium")
                    put("tileSize", 512)
                    put("attribution", "Mapterhorn")
                })
            }

            // Pre-registered GeoJSON overlay sources
            put(AREAS_SOURCE, buildJsonObject {
                put("type", "geojson")
                put("data", EMPTY_GEOJSON)
            })
            put(MOVEMENTS_SOURCE, buildJsonObject {
                put("type", "geojson")
                put("data", EMPTY_GEOJSON)
            })
            put(AMBIENT_SOURCE, buildJsonObject {
                put("type", "geojson")
                put("data", EMPTY_GEOJSON)
            })
            put(PACKETS_SOURCE, buildJsonObject {
                put("type", "geojson")
                put("data", EMPTY_GEOJSON)
            })
        }

        val layers = buildJsonArray {
            if (mapStyle == MapStyleType.Satellite) {
                add(buildJsonObject {
                    put("id", "background")
                    put("type", "background")
                    put("paint", buildJsonObject { put("background-color", "#0f131a") })
                })
                add(buildJsonObject {
                    put("id", "satellite-base-layer")
                    put("type", "raster")
                    put("source", "bologna-satellite-base")
                    put("paint", buildJsonObject { put("raster-fade-duration", 180) })
                })
                add(buildJsonObject {
                    put("id", "satellite-hd-layer")
                    put("type", "raster")
                    put("source", "bologna-satellite-hd")
                    put("minzoom", 15.5)
                    put("paint", buildJsonObject { put("raster-fade-duration", 180) })
                })
                if (is3d) {
                    add(build3dBuildingsLayer(dark = dark, satellite = true))
                }
                addLabelLayers(dark = true).forEach { add(it) }
            } else {
                addVectorBasemapLayers(dark = dark, withHillshade = mapStyle == MapStyleType.Terrain)
                    .forEach { add(it) }
                if (is3d) {
                    add(build3dBuildingsLayer(dark = dark, satellite = false))
                }
                addLabelLayers(dark = dark).forEach { add(it) }
            }

            // Overlay layers: Wi-Fi zones, ambient glow/ripples, movements, packets
            addOverlayLayers(dark = dark, is3d = is3d).forEach { add(it) }
        }

        val style = buildJsonObject {
            put("version", 8)
            put("glyphs", "https://protomaps.github.io/basemaps-assets/fonts/{fontstack}/{range}.pbf")
            put("sprite", "https://protomaps.github.io/basemaps-assets/sprites/v4/$flavor")
            put("sources", sources)
            put("layers", layers)
            if (is3d && (mapStyle == MapStyleType.Terrain || mapStyle == MapStyleType.Satellite)) {
                put("terrain", buildJsonObject {
                    put("source", "bologna-terrain")
                    put("exaggeration", if (mapStyle == MapStyleType.Terrain) 1.35 else 1.25)
                })
            }
        }
        return style.toString()
    }

    private fun build3dBuildingsLayer(dark: Boolean, satellite: Boolean): JsonObject {
        val color = when {
            satellite && dark -> "#8c6252"
            satellite -> "#b9846c"
            dark -> "#2a3140"
            else -> "#d8dee9"
        }
        val opacity = when {
            satellite -> 0.36
            dark -> 0.55
            else -> 0.6
        }
        return buildJsonObject {
            put("id", "bologna-buildings-3d")
            put("type", "fill-extrusion")
            put("source", "protomaps")
            put("source-layer", "buildings")
            put("minzoom", 13.2)
            put("paint", buildJsonObject {
                put("fill-extrusion-color", color)
                put("fill-extrusion-height", buildJsonArray {
                    add(JsonPrimitive("interpolate"))
                    add(buildJsonArray { add(JsonPrimitive("linear")) })
                    add(buildJsonArray { add(JsonPrimitive("zoom")) })
                    add(JsonPrimitive(13.2))
                    add(JsonPrimitive(0))
                    add(JsonPrimitive(14.2))
                    add(buildJsonArray {
                        add(JsonPrimitive("coalesce"))
                        add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("height")) })
                        add(JsonPrimitive(11))
                    })
                })
                put("fill-extrusion-base", buildJsonArray {
                    add(JsonPrimitive("coalesce"))
                    add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("min_height")) })
                    add(JsonPrimitive(0))
                })
                put("fill-extrusion-opacity", opacity)
            })
        }
    }

    private fun addVectorBasemapLayers(dark: Boolean, withHillshade: Boolean): List<JsonObject> {
        val bg = if (dark) "#131720" else "#eef1f6"
        val earth = if (dark) "#181d27" else "#f3f5f9"
        val park = if (dark) "#1d2d25" else "#d9edd8"
        val urban = if (dark) "#1c222e" else "#e9edf4"
        val water = if (dark) "#13293d" else "#a7d4f2"
        val buildingFill = if (dark) "#222938" else "#dfe5ef"
        val buildingLine = if (dark) "#2d3648" else "#cfd7e5"
        val roadCasing = if (dark) "#131822" else "#d0d7e3"
        val roadMajorCasing = if (dark) "#252c3b" else "#e2be79"
        val highwayCasing = if (dark) "#7a4c14" else "#d98d2b"
        val roadPath = if (dark) "#222938" else "#e6ebf3"
        val roadMinor = if (dark) "#283040" else "#ffffff"
        val roadMedium = if (dark) "#343e52" else "#ffffff"
        val roadMajor = if (dark) "#46536b" else "#fde9b8"
        val highway = if (dark) "#b87928" else "#f7b552"
        val rail = if (dark) "#394255" else "#c2cbd9"
        val boundary = if (dark) "#3f4b63" else "#b5c0d1"

        val list = ArrayList<JsonObject>()
        list.add(buildJsonObject {
            put("id", "background")
            put("type", "background")
            put("paint", buildJsonObject { put("background-color", bg) })
        })
        list.add(buildJsonObject {
            put("id", "earth")
            put("type", "fill")
            put("source", "protomaps")
            put("source-layer", "earth")
            put("paint", buildJsonObject { put("fill-color", earth) })
        })
        list.add(buildJsonObject {
            put("id", "landuse-urban")
            put("type", "fill")
            put("source", "protomaps")
            put("source-layer", "landuse")
            put("paint", buildJsonObject { put("fill-color", urban) })
        })
        list.add(buildJsonObject {
            put("id", "landcover-green")
            put("type", "fill")
            put("source", "protomaps")
            put("source-layer", "landcover")
            put("filter", buildJsonArray {
                add(JsonPrimitive("in"))
                add(JsonPrimitive("kind"))
                add(JsonPrimitive("forest"))
                add(JsonPrimitive("grassland"))
                add(JsonPrimitive("scrub"))
                add(JsonPrimitive("farmland"))
            })
            put("paint", buildJsonObject {
                put("fill-color", park)
                put("fill-opacity", 0.65)
            })
        })
        list.add(buildJsonObject {
            put("id", "landuse-parks")
            put("type", "fill")
            put("source", "protomaps")
            put("source-layer", "landuse")
            put("filter", buildJsonArray {
                add(JsonPrimitive("in"))
                add(JsonPrimitive("kind"))
                add(JsonPrimitive("park"))
                add(JsonPrimitive("forest"))
                add(JsonPrimitive("wood"))
                add(JsonPrimitive("garden"))
                add(JsonPrimitive("grass"))
                add(JsonPrimitive("meadow"))
                add(JsonPrimitive("nature_reserve"))
            })
            put("paint", buildJsonObject { put("fill-color", park) })
        })
        list.add(buildJsonObject {
            put("id", "water")
            put("type", "fill")
            put("source", "protomaps")
            put("source-layer", "water")
            put("paint", buildJsonObject { put("fill-color", water) })
        })

        if (withHillshade) {
            list.add(buildJsonObject {
                put("id", "bologna-hillshade")
                put("type", "hillshade")
                put("source", "bologna-terrain")
                put("paint", buildJsonObject {
                    put("hillshade-exaggeration", if (dark) 0.55 else 0.65)
                    put("hillshade-illumination-anchor", "viewport")
                    put("hillshade-shadow-color", if (dark) "#07090f" else "#5c6b7e")
                    put("hillshade-highlight-color", if (dark) "#4a5568" else "#ffffff")
                    put("hillshade-accent-color", if (dark) "#2d3748" else "#8d9db3")
                })
            })
        }

        list.add(buildJsonObject {
            put("id", "buildings")
            put("type", "fill")
            put("source", "protomaps")
            put("source-layer", "buildings")
            put("minzoom", 13)
            put("paint", buildJsonObject {
                put("fill-color", buildingFill)
                put("fill-outline-color", buildingLine)
                put("fill-opacity", 0.85)
            })
        })

        // Pedestrian paths & road casings for crisp Protomaps street legibility
        list.add(roadLayer("roads-path", "path", roadPath, 0.5, 2.2, 14))
        list.add(roadLayer("roads-minor-casing", "minor_road", roadCasing, 1.4, 5.4, 12))
        list.add(roadLayer("roads-medium-casing", "medium_road", roadCasing, 2.0, 7.6, 11))
        list.add(roadLayer("roads-major-casing", "major_road", roadMajorCasing, 2.8, 9.8, 9))
        list.add(roadLayer("roads-highway-casing", "highway", highwayCasing, 3.4, 12.0, 7))

        list.add(roadLayer("roads-minor", "minor_road", roadMinor, 0.8, 4.0, 12))
        list.add(roadLayer("roads-medium", "medium_road", roadMedium, 1.2, 6.0, 11))
        list.add(roadLayer("roads-major", "major_road", roadMajor, 1.8, 8.0, 9))
        list.add(roadLayer("roads-highway", "highway", highway, 2.2, 10.0, 7))

        list.add(buildJsonObject {
            put("id", "roads-rail")
            put("type", "line")
            put("source", "protomaps")
            put("source-layer", "roads")
            put("filter", buildJsonArray {
                add(JsonPrimitive("=="))
                add(JsonPrimitive("kind"))
                add(JsonPrimitive("rail"))
            })
            put("paint", buildJsonObject {
                put("line-color", rail)
                put("line-width", 1.2)
                put("line-dasharray", buildJsonArray { add(JsonPrimitive(3)); add(JsonPrimitive(3)) })
            })
        })

        list.add(buildJsonObject {
            put("id", "boundaries")
            put("type", "line")
            put("source", "protomaps")
            put("source-layer", "boundaries")
            put("paint", buildJsonObject {
                put("line-color", boundary)
                put("line-width", 1.0)
                put("line-opacity", 0.5)
            })
        })
        return list
    }

    private fun roadLayer(
        id: String,
        kind: String,
        color: String,
        minWidth: Double,
        maxWidth: Double,
        minZoom: Int,
    ): JsonObject = buildJsonObject {
        put("id", id)
        put("type", "line")
        put("source", "protomaps")
        put("source-layer", "roads")
        put("minzoom", minZoom)
        put("filter", buildJsonArray {
            add(JsonPrimitive("=="))
            add(JsonPrimitive("kind"))
            add(JsonPrimitive(kind))
        })
        put("layout", buildJsonObject {
            put("line-cap", "round")
            put("line-join", "round")
        })
        put("paint", buildJsonObject {
            put("line-color", color)
            put("line-width", buildJsonArray {
                add(JsonPrimitive("interpolate"))
                add(buildJsonArray { add(JsonPrimitive("exponential")); add(JsonPrimitive(1.5)) })
                add(buildJsonArray { add(JsonPrimitive("zoom")) })
                add(JsonPrimitive(minZoom))
                add(JsonPrimitive(minWidth))
                add(JsonPrimitive(18))
                add(JsonPrimitive(maxWidth))
            })
        })
    }

    private fun addLabelLayers(dark: Boolean): List<JsonObject> {
        val textColor = if (dark) "#d8dfec" else "#2b3445"
        val roadTextColor = if (dark) "#aeb8cb" else "#3e485c"
        val haloColor = if (dark) "#0d1118" else "#ffffff"

        val nameExpr = buildJsonArray {
            add(JsonPrimitive("coalesce"))
            add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("name:it")) })
            add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("name")) })
        }

        return listOf(
            buildJsonObject {
                put("id", "roads-labels")
                put("type", "symbol")
                put("source", "protomaps")
                put("source-layer", "roads")
                put("minzoom", 13.5)
                put("layout", buildJsonObject {
                    put("symbol-placement", "line")
                    put("text-font", buildJsonArray { add(JsonPrimitive("Noto Sans Regular")) })
                    put("text-field", nameExpr)
                    put("text-size", 11)
                })
                put("paint", buildJsonObject {
                    put("text-color", roadTextColor)
                    put("text-halo-color", haloColor)
                    put("text-halo-width", 1.2)
                })
            },
            buildJsonObject {
                put("id", "pois-labels")
                put("type", "symbol")
                put("source", "protomaps")
                put("source-layer", "pois")
                put("minzoom", 15)
                put("layout", buildJsonObject {
                    put("text-font", buildJsonArray { add(JsonPrimitive("Noto Sans Regular")) })
                    put("text-field", nameExpr)
                    put("text-size", 10.5)
                    put("text-optional", true)
                })
                put("paint", buildJsonObject {
                    put("text-color", roadTextColor)
                    put("text-halo-color", haloColor)
                    put("text-halo-width", 1.1)
                })
            },
            buildJsonObject {
                put("id", "places-labels")
                put("type", "symbol")
                put("source", "protomaps")
                put("source-layer", "places")
                put("minzoom", 10)
                put("layout", buildJsonObject {
                    put("text-font", buildJsonArray { add(JsonPrimitive("Noto Sans Medium")) })
                    put("text-field", nameExpr)
                    put("text-size", buildJsonArray {
                        add(JsonPrimitive("interpolate"))
                        add(buildJsonArray { add(JsonPrimitive("linear")) })
                        add(buildJsonArray { add(JsonPrimitive("zoom")) })
                        add(JsonPrimitive(10))
                        add(JsonPrimitive(11))
                        add(JsonPrimitive(15))
                        add(JsonPrimitive(14))
                    })
                })
                put("paint", buildJsonObject {
                    put("text-color", textColor)
                    put("text-halo-color", haloColor)
                    put("text-halo-width", 1.5)
                })
            },
        )
    }

    private fun addOverlayLayers(dark: Boolean, is3d: Boolean): List<JsonObject> {
        val selectedOutline = if (dark) "#ffffff" else "#111827"
        val layers = ArrayList<JsonObject>()

        // 1. Area polygons (2D flat fill OR 3D Living Skyline extrusion)
        if (!is3d) {
            layers.add(buildJsonObject {
                put("id", LAYER_AREAS_FILL)
                put("type", "fill")
                put("source", AREAS_SOURCE)
                put("paint", buildJsonObject {
                    put("fill-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("fillColor")) })
                    put("fill-opacity", buildJsonArray {
                        add(JsonPrimitive("case"))
                        add(buildJsonArray { add(JsonPrimitive("boolean")); add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("selected")) }); add(JsonPrimitive(false)) })
                        add(JsonPrimitive(0.76))
                        add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("fillOpacity")) })
                    })
                })
            })
        } else {
            layers.add(buildJsonObject {
                put("id", LAYER_AREAS_EXTRUSION)
                put("type", "fill-extrusion")
                put("source", AREAS_SOURCE)
                put("paint", buildJsonObject {
                    put("fill-extrusion-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("fillColor")) })
                    put("fill-extrusion-height", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("extrusionHeight")) })
                    put("fill-extrusion-base", 0)
                    put("fill-extrusion-opacity", 0.78)
                })
            })
        }

        // 2. Area crisp borders
        layers.add(buildJsonObject {
            put("id", LAYER_AREAS_LINE)
            put("type", "line")
            put("source", AREAS_SOURCE)
            put("paint", buildJsonObject {
                put("line-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("strokeColor")) })
                put("line-width", 1.6)
                put("line-opacity", 0.9)
            })
        })

        // 3. Selected area highlight border
        layers.add(buildJsonObject {
            put("id", LAYER_AREAS_SELECTED_LINE)
            put("type", "line")
            put("source", AREAS_SOURCE)
            put("filter", buildJsonArray {
                add(JsonPrimitive("=="))
                add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("selected")) })
                add(JsonPrimitive(true))
            })
            put("paint", buildJsonObject {
                put("line-color", selectedOutline)
                put("line-width", 3.2)
            })
        })

        // 4. Ambient Crowding glow & Attendance ripples
        layers.add(buildJsonObject {
            put("id", LAYER_AMBIENT_CIRCLE)
            put("type", "circle")
            put("source", AMBIENT_SOURCE)
            put("paint", buildJsonObject {
                put("circle-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("color")) })
                put("circle-radius", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("radius")) })
                put("circle-opacity", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("opacity")) })
                put("circle-blur", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("blur")) })
                put("circle-stroke-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("color")) })
                put("circle-stroke-width", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("strokeWidth")) })
                put("circle-stroke-opacity", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("strokeOpacity")) })
            })
        })

        // 5. Movements / Street Arteries / Arcs lines
        layers.add(buildJsonObject {
            put("id", LAYER_MOVEMENTS_LINE)
            put("type", "line")
            put("source", MOVEMENTS_SOURCE)
            put("filter", buildJsonArray {
                add(JsonPrimitive("!="))
                add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("selected")) })
                add(JsonPrimitive(true))
            })
            put("layout", buildJsonObject {
                put("line-cap", "round")
                put("line-join", "round")
            })
            put("paint", buildJsonObject {
                put("line-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("color")) })
                put("line-width", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("weight")) })
                put("line-opacity", buildJsonArray {
                    add(JsonPrimitive("case"))
                    add(buildJsonArray { add(JsonPrimitive("boolean")); add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("dimmed")) }); add(JsonPrimitive(false)) })
                    add(JsonPrimitive(0.18))
                    add(JsonPrimitive(0.84))
                })
            })
        })

        // 6. Selected movement path highlight
        layers.add(buildJsonObject {
            put("id", LAYER_MOVEMENTS_SELECTED_LINE)
            put("type", "line")
            put("source", MOVEMENTS_SOURCE)
            put("filter", buildJsonArray {
                add(JsonPrimitive("=="))
                add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("selected")) })
                add(JsonPrimitive(true))
            })
            put("layout", buildJsonObject {
                put("line-cap", "round")
                put("line-join", "round")
            })
            put("paint", buildJsonObject {
                put("line-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("color")) })
                put("line-width", buildJsonArray {
                    add(JsonPrimitive("+"))
                    add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("weight")) })
                    add(JsonPrimitive(2.2))
                })
                put("line-opacity", 1.0)
            })
        })

        // 7. Animated directional movement packets
        layers.add(buildJsonObject {
            put("id", LAYER_PACKETS_CIRCLE)
            put("type", "circle")
            put("source", PACKETS_SOURCE)
            put("paint", buildJsonObject {
                put("circle-color", "#ffffff")
                put("circle-radius", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("radius")) })
                put("circle-opacity", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("opacity")) })
                put("circle-stroke-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("color")) })
                put("circle-stroke-width", 2.0)
            })
        })

        return layers
    }
}
