package dev.valorous.bolognawifimap.shared.math

import dev.valorous.bolognawifimap.shared.model.MapStyleType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Shared MapLibre Style v8 JSON builder for Android (MapLibre Android 13.8+)
 * and iOS/macOS (MapLibre Native 6.10+).
 *
 * Uses native `pmtiles://` protocol directly against `bologna-tiles.valorous.dev` PMTiles archives
 * and pre-registers all Bologna Wi-Fi Map GeoJSON overlay sources & layers so Android and iOS
 * only have to push updated GeoJSON strings!
 */
object MapStyleBuilder {
    const val TILES_BASE_URL = "https://bologna-tiles.valorous.dev"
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
    const val LAYER_CROWDING_GLOW = "areas-crowding-glow"
    const val LAYER_ATTENDANCE_RIPPLES = "areas-attendance-ripples"
    const val LAYER_PACKETS_CIRCLE = "bologna-packets-circle"

    private val EMPTY_GEOJSON = buildJsonObject {
        put("type", "FeatureCollection")
        put("features", JsonArray(emptyList()))
    }

    private val lightBasemapLayers: List<JsonObject> by lazy {
        Json.parseToJsonElement(ProtomapsBasemapLayers.LIGHT_LAYERS_JSON)
            .jsonArray
            .map { it.jsonObject }
    }

    private val darkBasemapLayers: List<JsonObject> by lazy {
        Json.parseToJsonElement(ProtomapsBasemapLayers.DARK_LAYERS_JSON)
            .jsonArray
            .map { it.jsonObject }
    }

    private val satelliteLabelLayers: List<JsonObject> by lazy {
        Json.parseToJsonElement(ProtomapsBasemapLayers.SATELLITE_LABELS_JSON)
            .jsonArray
            .map { it.jsonObject }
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

        val finalLayers = ArrayList<JsonObject>(96)
        if (mapStyle == MapStyleType.Satellite) {
            finalLayers.add(buildJsonObject {
                put("id", "background")
                put("type", "background")
                put("paint", buildJsonObject { put("background-color", "#0f131a") })
            })
            finalLayers.add(buildJsonObject {
                put("id", "satellite-base-layer")
                put("type", "raster")
                put("source", "bologna-satellite-base")
                put("paint", buildJsonObject { put("raster-fade-duration", 180) })
            })
            finalLayers.add(buildJsonObject {
                put("id", "satellite-hd-layer")
                put("type", "raster")
                put("source", "bologna-satellite-hd")
                put("minzoom", 15.5)
                put("paint", buildJsonObject { put("raster-fade-duration", 180) })
            })
            if (is3d) {
                finalLayers.add(build3dBuildingsLayer(dark = dark, satellite = true))
            }
            // Exact official Protomaps v4 dark Italian symbol label layers (matching Web mapStyles.ts)
            finalLayers.addAll(satelliteLabelLayers)
        } else {
            // Exact official Protomaps v4 light/dark basemap layers (matching Web mapStyles.ts)
            finalLayers.addAll(if (dark) darkBasemapLayers else lightBasemapLayers)

            if (mapStyle == MapStyleType.Terrain) {
                val hillshade = buildHillshadeLayer(dark = dark)
                val roadsIdx = finalLayers.indexOfFirst {
                    it["id"]?.jsonPrimitive?.content?.contains("roads") == true
                }
                if (roadsIdx > 0) {
                    finalLayers.add(roadsIdx, hillshade)
                } else {
                    finalLayers.add(minOf(2, finalLayers.size), hillshade)
                }
            }

            if (is3d) {
                // Insert 3D architectural buildings right before road/place labels (matching Web mapStyles.ts)
                val firstSymbolIdx = finalLayers.indexOfFirst {
                    it["type"]?.jsonPrimitive?.content == "symbol"
                }
                val buildings3d = build3dBuildingsLayer(dark = dark, satellite = false)
                if (firstSymbolIdx >= 0) {
                    finalLayers.add(firstSymbolIdx, buildings3d)
                } else {
                    finalLayers.add(buildings3d)
                }
            }
        }

        // Overlay layers: Wi-Fi zones, ambient glow/ripples, movements, packets
        finalLayers.addAll(addOverlayLayers(dark = dark, is3d = is3d))

        val style = buildJsonObject {
            put("version", 8)
            put("glyphs", "https://protomaps.github.io/basemaps-assets/fonts/{fontstack}/{range}.pbf")
            put("sprite", "https://protomaps.github.io/basemaps-assets/sprites/v4/$flavor")
            put("sources", sources)
            put("layers", JsonArray(finalLayers))
            if (is3d && (mapStyle == MapStyleType.Terrain || mapStyle == MapStyleType.Satellite)) {
                put("terrain", buildJsonObject {
                    put("source", "bologna-terrain")
                    put("exaggeration", if (mapStyle == MapStyleType.Terrain) 1.35 else 1.25)
                })
            }
        }
        return style.toString()
    }

    private fun buildHillshadeLayer(dark: Boolean): JsonObject = buildJsonObject {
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

    private fun addOverlayLayers(dark: Boolean, is3d: Boolean): List<JsonObject> {
        val selectedOutline = if (dark) "#ffffff" else "#111827"
        val layers = ArrayList<JsonObject>()

        // 0. Crowding warm breathing glow (drawn softly beneath polygons/outlines, base-2 real-world zoom scaling)
        layers.add(buildJsonObject {
            put("id", LAYER_CROWDING_GLOW)
            put("type", "circle")
            put("source", AMBIENT_SOURCE)
            put("filter", buildJsonArray {
                add(JsonPrimitive("=="))
                add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("kind")) })
                add(JsonPrimitive("glow"))
            })
            put("paint", buildJsonObject {
                put("circle-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("color")) })
                put("circle-radius", buildAmbientRadiusExpr(isGlow = true))
                put("circle-opacity", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("opacity")) })
                put("circle-blur", 0.9)
                put("circle-pitch-alignment", "map")
                put("circle-pitch-scale", "map")
            })
        })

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

        // 4. Attendance expanding ripple rings (above polygon borders, base-2 real-world zoom scaling)
        layers.add(buildJsonObject {
            put("id", LAYER_ATTENDANCE_RIPPLES)
            put("type", "circle")
            put("source", AMBIENT_SOURCE)
            put("filter", buildJsonArray {
                add(JsonPrimitive("=="))
                add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("kind")) })
                add(JsonPrimitive("ripple"))
            })
            put("paint", buildJsonObject {
                put("circle-color", "rgba(0, 0, 0, 0)")
                put("circle-opacity", 0.0)
                put("circle-radius", buildAmbientRadiusExpr(isGlow = false))
                put("circle-stroke-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("color")) })
                put("circle-stroke-width", buildJsonArray {
                    add(JsonPrimitive("interpolate"))
                    add(buildJsonArray { add(JsonPrimitive("linear")) })
                    add(buildJsonArray { add(JsonPrimitive("zoom")) })
                    add(JsonPrimitive(10.0))
                    add(JsonPrimitive(1.0))
                    add(JsonPrimitive(12.6))
                    add(JsonPrimitive(1.5))
                    add(JsonPrimitive(16.0))
                    add(JsonPrimitive(2.2))
                    add(JsonPrimitive(19.5))
                    add(JsonPrimitive(3.0))
                })
                put("circle-stroke-opacity", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("opacity")) })
                put("circle-pitch-alignment", "map")
                put("circle-pitch-scale", "map")
            })
        })

        // 5. Movements / Street Arteries / Arcs lines (supports real-world full street widths when street_width_m > 0)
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
                put("line-width", buildMovementWidthExpr(selectedBoost = 0.0))
                put("line-opacity", buildJsonArray {
                    add(JsonPrimitive("case"))
                    add(buildJsonArray { add(JsonPrimitive("boolean")); add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("dimmed")) }); add(JsonPrimitive(false)) })
                    add(JsonPrimitive(0.18))
                    add(buildJsonArray { add(JsonPrimitive(">")); add(buildJsonArray { add(JsonPrimitive("coalesce")); add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("street_width_m")) }); add(JsonPrimitive(0)) }); add(JsonPrimitive(0)) })
                    add(JsonPrimitive(0.72))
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
                put("line-width", buildMovementWidthExpr(selectedBoost = 2.2))
                put("line-opacity", buildJsonArray {
                    add(JsonPrimitive("case"))
                    add(buildJsonArray { add(JsonPrimitive(">")); add(buildJsonArray { add(JsonPrimitive("coalesce")); add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("street_width_m")) }); add(JsonPrimitive(0)) }); add(JsonPrimitive(0)) })
                    add(JsonPrimitive(0.9))
                    add(JsonPrimitive(1.0))
                })
            })
        })

        // 7. Animated directional movement packets (exponential real-world zoom scaling + proximity cap)
        layers.add(buildJsonObject {
            put("id", LAYER_PACKETS_CIRCLE)
            put("type", "circle")
            put("source", PACKETS_SOURCE)
            put("paint", buildJsonObject {
                put("circle-color", "#ffffff")
                put("circle-radius", buildPacketRadiusExpr())
                put("circle-opacity", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("opacity")) })
                put("circle-stroke-color", buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("color")) })
                put("circle-stroke-width", buildJsonArray {
                    add(JsonPrimitive("interpolate"))
                    add(buildJsonArray { add(JsonPrimitive("linear")) })
                    add(buildJsonArray { add(JsonPrimitive("zoom")) })
                    add(JsonPrimitive(12.6))
                    add(JsonPrimitive(1.2))
                    add(JsonPrimitive(16.5))
                    add(JsonPrimitive(1.8))
                    add(JsonPrimitive(19.5))
                    add(JsonPrimitive(2.4))
                })
            })
        })

        return layers
    }

    /**
     * Exponential base-2 zoom-interpolated radius for Crowding glow (`isGlow = true`)
     * and Attendance ripple rings (`isGlow = false`), matching Bologna's real-world
     * meters-per-pixel scale (`radius_m`) with compact low-zoom readability floors and
     * high-zoom GPU fill-rate caps (1:1 parity with Web).
     */
    private fun buildAmbientRadiusExpr(isGlow: Boolean): JsonArray {
        val getRadius = buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("radius")) }
        val getRadiusM = buildJsonArray {
            add(JsonPrimitive("coalesce"))
            add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("radius_m")) })
            add(JsonPrimitive(0))
        }
        val hasRealScale = buildJsonArray {
            add(JsonPrimitive(">"))
            add(getRadiusM)
            add(JsonPrimitive(0))
        }
        fun scaledStd(mult: Double): JsonArray =
            if (mult == 1.0) getRadius else buildJsonArray {
                add(JsonPrimitive("*")); add(getRadius); add(JsonPrimitive(mult))
            }
        fun realPx(pxPerMeter: Double): JsonArray = buildJsonArray {
            add(JsonPrimitive("*")); add(getRadiusM); add(JsonPrimitive(pxPerMeter))
        }
        fun cappedRealWithFloor(pxPerMeter: Double, stdMult: Double, maxPx: Double): JsonArray = buildJsonArray {
            add(JsonPrimitive("min"))
            add(JsonPrimitive(maxPx))
            add(buildJsonArray { add(JsonPrimitive("max")); add(scaledStd(stdMult)); add(realPx(pxPerMeter)) })
        }
        fun cappedReal(pxPerMeter: Double, maxPx: Double): JsonArray = buildJsonArray {
            add(JsonPrimitive("min"))
            add(JsonPrimitive(maxPx))
            add(realPx(pxPerMeter))
        }
        fun stopExpr(realExpr: JsonArray, stdExpr: JsonArray): JsonArray = buildJsonArray {
            add(JsonPrimitive("case"))
            add(hasRealScale)
            add(realExpr)
            add(stdExpr)
        }

        val midMult = if (isGlow) 1.35 else 1.25
        return buildJsonArray {
            add(JsonPrimitive("interpolate"))
            add(buildJsonArray { add(JsonPrimitive("exponential")); add(JsonPrimitive(2)) })
            add(buildJsonArray { add(JsonPrimitive("zoom")) })
            add(JsonPrimitive(10.0))
            add(stopExpr(
                cappedRealWithFloor(0.0183, 0.24, if (isGlow) 14.0 else 12.0),
                scaledStd(0.24),
            ))
            add(JsonPrimitive(11.5))
            add(stopExpr(
                cappedRealWithFloor(0.0519, 0.52, if (isGlow) 28.0 else 24.0),
                scaledStd(0.52),
            ))
            add(JsonPrimitive(12.6))
            add(stopExpr(
                cappedRealWithFloor(0.1112, 1.0, if (isGlow) 54.0 else 48.0),
                scaledStd(1.0),
            ))
            add(JsonPrimitive(14.5))
            add(stopExpr(
                cappedRealWithFloor(0.415, midMult, if (isGlow) 130.0 else 120.0),
                scaledStd(midMult),
            ))
            add(JsonPrimitive(16.5))
            add(stopExpr(
                cappedReal(1.66, if (isGlow) 210.0 else 195.0),
                scaledStd(if (isGlow) 1.8 else 1.7),
            ))
            add(JsonPrimitive(18.0))
            add(stopExpr(
                cappedReal(4.695, if (isGlow) 260.0 else 245.0),
                scaledStd(if (isGlow) 2.3 else 2.2),
            ))
            add(JsonPrimitive(19.5))
            add(stopExpr(
                cappedReal(13.28, if (isGlow) 300.0 else 280.0),
                scaledStd(if (isGlow) 2.8 else 2.6),
            ))
        }
    }

    /**
     * Zoom-interpolated packet radius matching Bologna's real-world ground scale (base 2) when
     * `packet_radius_m > 0`, falling back to compact pixel `radius` for close endpoints, capped
     * cleanly at high zoom.
     */
    private fun buildPacketRadiusExpr(): JsonArray {
        val getRadius = buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("radius")) }
        val getPacketM = buildJsonArray {
            add(JsonPrimitive("coalesce"))
            add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("packet_radius_m")) })
            add(JsonPrimitive(0))
        }
        val hasRealScale = buildJsonArray {
            add(JsonPrimitive(">"))
            add(getPacketM)
            add(JsonPrimitive(0))
        }
        fun scaledStd(mult: Double): JsonArray =
            if (mult == 1.0) getRadius else buildJsonArray {
                add(JsonPrimitive("*")); add(getRadius); add(JsonPrimitive(mult))
            }
        fun scaledReal(pxPerMeter: Double, maxPx: Double): JsonArray = buildJsonArray {
            add(JsonPrimitive("min"))
            add(JsonPrimitive(maxPx))
            add(buildJsonArray { add(JsonPrimitive("*")); add(getPacketM); add(JsonPrimitive(pxPerMeter)) })
        }
        fun stopExpr(realExpr: JsonArray, stdExpr: JsonArray): JsonArray = buildJsonArray {
            add(JsonPrimitive("case"))
            add(hasRealScale)
            add(realExpr)
            add(stdExpr)
        }

        return buildJsonArray {
            add(JsonPrimitive("interpolate"))
            add(buildJsonArray { add(JsonPrimitive("exponential")); add(JsonPrimitive(2)) })
            add(buildJsonArray { add(JsonPrimitive("zoom")) })
            add(JsonPrimitive(12.6))
            add(stopExpr(
                buildJsonArray { add(JsonPrimitive("max")); add(scaledStd(1.0)); add(scaledReal(0.22, 4.5)) },
                scaledStd(1.0),
            ))
            add(JsonPrimitive(15.0))
            add(stopExpr(
                buildJsonArray { add(JsonPrimitive("max")); add(scaledStd(1.2)); add(scaledReal(0.55, 5.8)) },
                scaledStd(1.3),
            ))
            add(JsonPrimitive(16.5))
            add(stopExpr(scaledReal(1.25, 7.6), scaledStd(1.55)))
            add(JsonPrimitive(18.0))
            add(stopExpr(scaledReal(2.35, 9.8), scaledStd(1.85)))
            add(JsonPrimitive(19.5))
            add(stopExpr(scaledReal(3.2, 12.0), scaledStd(2.05)))
        }
    }

    /**
     * Build a MapLibre zoom-interpolated `line-width` expression that switches seamlessly to
     * real-world street widths (meters -> px at Bologna 44.5 deg N) when `street_width_m > 0`,
     * capped cleanly at high zoom so the map remains readable.
     */
    private fun buildMovementWidthExpr(selectedBoost: Double): JsonArray {
        val getWeight = buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("weight")) }
        val getStreetM = buildJsonArray {
            add(JsonPrimitive("coalesce"))
            add(buildJsonArray { add(JsonPrimitive("get")); add(JsonPrimitive("street_width_m")) })
            add(JsonPrimitive(0))
        }
        val hasStreetWidth = buildJsonArray {
            add(JsonPrimitive(">"))
            add(getStreetM)
            add(JsonPrimitive(0))
        }
        fun scaledWeight(mult: Double): JsonArray {
            val base = if (mult == 1.0) getWeight else buildJsonArray {
                add(JsonPrimitive("*")); add(getWeight); add(JsonPrimitive(mult))
            }
            return if (selectedBoost > 0.0) {
                buildJsonArray { add(JsonPrimitive("+")); add(base); add(JsonPrimitive(selectedBoost)) }
            } else base
        }
        fun scaledStreet(pxPerMeter: Double, maxPx: Double? = null): JsonArray {
            val raw = buildJsonArray {
                add(JsonPrimitive("*")); add(getStreetM); add(JsonPrimitive(pxPerMeter))
            }
            val boosted = if (selectedBoost > 0.0) {
                buildJsonArray { add(JsonPrimitive("+")); add(raw); add(JsonPrimitive(selectedBoost * 0.7)) }
            } else raw
            return if (maxPx != null) {
                buildJsonArray { add(JsonPrimitive("min")); add(JsonPrimitive(maxPx)); add(boosted) }
            } else boosted
        }
        fun stopExpr(fullExpr: JsonArray, stdExpr: JsonArray): JsonArray = buildJsonArray {
            add(JsonPrimitive("case"))
            add(hasStreetWidth)
            add(fullExpr)
            add(stdExpr)
        }

        return buildJsonArray {
            add(JsonPrimitive("interpolate"))
            add(buildJsonArray { add(JsonPrimitive("exponential")); add(JsonPrimitive(2)) })
            add(buildJsonArray { add(JsonPrimitive("zoom")) })
            add(JsonPrimitive(12.6))
            add(stopExpr(
                buildJsonArray { add(JsonPrimitive("max")); add(scaledWeight(1.0)); add(scaledStreet(0.16)) },
                scaledWeight(1.0),
            ))
            add(JsonPrimitive(15.0))
            add(stopExpr(
                buildJsonArray { add(JsonPrimitive("max")); add(scaledWeight(1.1)); add(scaledStreet(0.42)) },
                scaledWeight(1.35),
            ))
            add(JsonPrimitive(16.5))
            add(stopExpr(scaledStreet(1.15, maxPx = 16.0), scaledWeight(1.65)))
            add(JsonPrimitive(18.0))
            add(stopExpr(scaledStreet(2.35, maxPx = 24.0), scaledWeight(2.0)))
            add(JsonPrimitive(19.5))
            add(stopExpr(scaledStreet(3.4, maxPx = 30.0), scaledWeight(2.2)))
        }
    }
}
