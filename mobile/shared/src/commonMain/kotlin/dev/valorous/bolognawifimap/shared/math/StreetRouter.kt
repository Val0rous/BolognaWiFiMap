package dev.valorous.bolognawifimap.shared.math

import dev.valorous.bolognawifimap.shared.model.LonLat
import dev.valorous.bolognawifimap.shared.model.ResolvedStreetPolyline
import dev.valorous.bolognawifimap.shared.model.StreetRoutesBundle
import kotlin.math.abs
import kotlin.math.hypot

data class DirectedStreetRoute(
    val distMeters: Double,
    val signedSegs: List<Int>,
)

data class DistanceResult(
    val meters: Double,
    val isStreet: Boolean,
)

/**
 * Exact port of `streetRoutes.ts` & quadratic arc math from `polygons.ts`.
 */
class StreetRouter {
    private var cachedBundleVersion: String? = null
    private val polylineCache = HashMap<String, ResolvedStreetPolyline>()

    fun getStreetRoute(
        fromId: String,
        toId: String,
        bundle: StreetRoutesBundle?,
    ): DirectedStreetRoute? {
        if (bundle == null || fromId == toId) return null
        val forward = fromId < toId
        val key = if (forward) "$fromId|$toId" else "$toId|$fromId"
        val entry = bundle.routes[key] ?: return null
        if (entry.s.isEmpty()) return null

        return if (forward) {
            DirectedStreetRoute(entry.d, entry.s)
        } else {
            val rev = ArrayList<Int>(entry.s.size)
            for (i in entry.s.lastIndex downTo 0) {
                rev.add(-entry.s[i])
            }
            DirectedStreetRoute(entry.d, rev)
        }
    }

    fun getStreetRoutePolyline(
        fromId: String,
        toId: String,
        bundle: StreetRoutesBundle?,
    ): ResolvedStreetPolyline? {
        if (bundle == null) return null
        val stamp = "${bundle.version}:${bundle.generatedAt}:${bundle.segments.size}"
        if (cachedBundleVersion != stamp) {
            polylineCache.clear()
            cachedBundleVersion = stamp
        }

        val cacheKey = "$fromId->$toId"
        polylineCache[cacheKey]?.let { return it }

        val route = getStreetRoute(fromId, toId, bundle) ?: return null
        val coords = ArrayList<LonLat>()

        for (signed in route.signedSegs) {
            val segIdx = abs(signed) - 1
            val seg = bundle.segments.getOrNull(segIdx) ?: continue
            if (seg.c.size < 2) continue

            if (signed > 0) {
                for (pt in seg.c) {
                    if (pt.size < 2) continue
                    val ll = LonLat(pt[0], pt[1])
                    val prev = coords.lastOrNull()
                    if (prev == null || prev.lon != ll.lon || prev.lat != ll.lat) {
                        coords.add(ll)
                    }
                }
            } else {
                for (i in seg.c.lastIndex downTo 0) {
                    val pt = seg.c[i]
                    if (pt.size < 2) continue
                    val ll = LonLat(pt[0], pt[1])
                    val prev = coords.lastOrNull()
                    if (prev == null || prev.lon != ll.lon || prev.lat != ll.lat) {
                        coords.add(ll)
                    }
                }
            }
        }

        if (coords.size < 2) return null

        val cumDist = ArrayList<Double>(coords.size)
        cumDist.add(0.0)
        var totalDist = 0.0
        for (i in 1 until coords.size) {
            val p0 = coords[i - 1]
            val p1 = coords[i]
            totalDist += hypot(p1.lon - p0.lon, p1.lat - p0.lat)
            cumDist.add(totalDist)
        }
        if (totalDist <= 0.0) return null

        val resolved = ResolvedStreetPolyline(
            coords = coords,
            cumDist = cumDist,
            totalDist = totalDist,
            distMeters = route.distMeters,
        )
        polylineCache[cacheKey] = resolved
        return resolved
    }

    fun getMovementDistanceMeters(
        fromId: String,
        toId: String,
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        useStreetDistance: Boolean,
        bundle: StreetRoutesBundle?,
    ): DistanceResult {
        if (useStreetDistance) {
            val route = getStreetRoute(fromId, toId, bundle)
            if (route != null && route.distMeters > 0.0) {
                return DistanceResult(route.distMeters, isStreet = true)
            }
        }
        return DistanceResult(
            meters = GeoMath.haversineDistanceMeters(fromLat, fromLon, toLat, toLon),
            isStreet = false,
        )
    }

    companion object {
        private const val ARC_CURVATURE = 0.14

        fun evaluateQuadraticArc(from: LonLat, to: LonLat, t: Double): LonLat {
            val dx = to.lon - from.lon
            val dy = to.lat - from.lat
            if (hypot(dx, dy) < 1e-7) return from

            val midX = (from.lon + to.lon) / 2.0 + dy * ARC_CURVATURE
            val midY = (from.lat + to.lat) / 2.0 - dx * ARC_CURVATURE
            val inv = 1.0 - t
            return LonLat(
                lon = inv * inv * from.lon + 2.0 * inv * t * midX + t * t * to.lon,
                lat = inv * inv * from.lat + 2.0 * inv * t * midY + t * t * to.lat,
            )
        }

        fun buildCurvedLine(from: LonLat, to: LonLat, steps: Int = 16): List<LonLat> {
            val list = ArrayList<LonLat>(steps + 1)
            for (i in 0..steps) {
                list.add(evaluateQuadraticArc(from, to, i.toDouble() / steps))
            }
            return list
        }

        fun anchorPolylineToCentroids(
            polyline: ResolvedStreetPolyline?,
            fromCoord: LonLat,
            toCoord: LonLat,
        ): ResolvedStreetPolyline? {
            if (polyline == null || polyline.coords.size < 2) return null
            val coords = ArrayList<LonLat>(polyline.coords.size + 2)
            val first = polyline.coords.first()
            val last = polyline.coords.last()

            if (hypot(first.lon - fromCoord.lon, first.lat - fromCoord.lat) > 1e-5) {
                coords.add(fromCoord)
            }
            coords.addAll(polyline.coords)
            if (hypot(last.lon - toCoord.lon, last.lat - toCoord.lat) > 1e-5) {
                coords.add(toCoord)
            }

            val cumDist = ArrayList<Double>(coords.size)
            cumDist.add(0.0)
            var totalDist = 0.0
            for (i in 1 until coords.size) {
                val p0 = coords[i - 1]
                val p1 = coords[i]
                totalDist += hypot(p1.lon - p0.lon, p1.lat - p0.lat)
                cumDist.add(totalDist)
            }
            if (totalDist <= 0.0) return polyline
            return ResolvedStreetPolyline(coords, cumDist, totalDist, polyline.distMeters)
        }

        fun evaluatePolyline(polyline: ResolvedStreetPolyline, t: Double): LonLat {
            val coords = polyline.coords
            if (coords.isEmpty()) return LonLat(GeoMath.BOLOGNA_LON, GeoMath.BOLOGNA_LAT)
            if (coords.size == 1 || polyline.totalDist <= 0.0 || t <= 0.0) return coords.first()
            if (t >= 1.0) return coords.last()

            val target = t * polyline.totalDist
            var lo = 0
            var hi = polyline.cumDist.lastIndex
            while (lo + 1 < hi) {
                val mid = (lo + hi) ushr 1
                if (polyline.cumDist[mid] <= target) lo = mid else hi = mid
            }
            val d0 = polyline.cumDist[lo]
            val d1 = polyline.cumDist[hi]
            val frac = if (d1 > d0) (target - d0) / (d1 - d0) else 0.0
            val p0 = coords[lo]
            val p1 = coords[hi]
            return LonLat(
                lon = p0.lon + (p1.lon - p0.lon) * frac,
                lat = p0.lat + (p1.lat - p0.lat) * frac,
            )
        }
    }
}
