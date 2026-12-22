package dev.valorous.bolognawifimap.shared.network

import dev.valorous.bolognawifimap.shared.math.GeoMath
import dev.valorous.bolognawifimap.shared.model.ApiEnvelope
import dev.valorous.bolognawifimap.shared.model.Area
import dev.valorous.bolognawifimap.shared.model.CrowdingAttendance
import dev.valorous.bolognawifimap.shared.model.DateRangeMetadata
import dev.valorous.bolognawifimap.shared.model.MovementsMedians
import dev.valorous.bolognawifimap.shared.model.StreetRoutesBundle
import dev.valorous.bolognawifimap.shared.model.WeekdayArcsPayload
import dev.valorous.bolognawifimap.shared.model.WeekdayZonesPayload
import dev.valorous.bolognawifimap.shared.model.YearlyStatsPayload
import dev.valorous.bolognawifimap.shared.model.YearlyWeatherPayload
import dev.valorous.bolognawifimap.shared.platform.DiskCache
import dev.valorous.bolognawifimap.shared.platform.PlatformContext
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
private data class CacheEntry(
    val cachedAtMs: Long,
    val ttlMs: Long,
    val payloadJson: String,
)

/**
 * Shared KMP API client talking to `https://bolognawifimap.valorous.dev` with
 * persistent disk caching matching the Web app's exact per-endpoint TTLs.
 */
class BolognaApiClient(
    private val baseUrl: String = PROD_BASE_URL,
    private val http: HttpClient = PlatformContext.createHttpClient(),
    private val cache: DiskCache = PlatformContext.createDiskCache(),
    private val clientHeader: String = PlatformContext.clientHeaderValue,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun <T> readCache(key: String, serializer: KSerializer<T>): T? {
        val raw = cache.read(key) ?: return null
        return runCatching {
            val entry = json.decodeFromString(CacheEntry.serializer(), raw)
            val now = PlatformContext.nowEpochMs()
            if (entry.cachedAtMs <= 0L || entry.ttlMs <= 0L || now - entry.cachedAtMs > entry.ttlMs) {
                cache.delete(key)
                return null
            }
            json.decodeFromString(serializer, entry.payloadJson)
        }.getOrNull()
    }

    private fun <T> writeCache(key: String, value: T, serializer: KSerializer<T>, ttlMs: Long) {
        if (ttlMs <= 0L) return
        runCatching {
            val payloadJson = json.encodeToString(serializer, value)
            val entry = CacheEntry(
                cachedAtMs = PlatformContext.nowEpochMs(),
                ttlMs = ttlMs,
                payloadJson = payloadJson,
            )
            cache.write(key, json.encodeToString(CacheEntry.serializer(), entry))
            cache.pruneIfNeeded(MAX_CACHE_ENTRIES)
        }
    }

    private suspend fun getText(path: String): String? {
        return runCatching {
            val response = http.get("$baseUrl$path") {
                header("X-Bologna-Client", clientHeader)
                header("Referer", "$baseUrl/")
            }
            if (!response.status.isSuccess()) return null
            response.bodyAsText()
        }.getOrNull()
    }

    suspend fun fetchMetadata(): DateRangeMetadata? {
        val key = "/api/metadata"
        readCache(key, DateRangeMetadata.serializer())?.let { return it }

        val text = getText(key) ?: return null
        val env = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(DateRangeMetadata.serializer()), text)
        }.getOrNull() ?: return null

        val result = env.results?.takeIf { env.success } ?: return null
        writeCache(key, result, DateRangeMetadata.serializer(), TTL_METADATA)
        return result
    }

    suspend fun fetchAreas(): List<Area>? {
        val key = "/api/areas"
        val listSer = ListSerializer(Area.serializer())
        readCache(key, listSer)?.takeIf { it.isNotEmpty() }?.let { return it }

        val text = getText(key) ?: return null
        val env = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(listSer), text)
        }.getOrNull() ?: return null

        val result = env.results?.takeIf { env.success && it.isNotEmpty() } ?: return null
        writeCache(key, result, listSer, TTL_AREAS)
        return result
    }

    suspend fun fetchCrowdingAttendance(date: String): CrowdingAttendance? {
        val key = "/api/crowding_attendance?date=$date"
        readCache(key, CrowdingAttendance.serializer())?.let { return it }

        val text = getText(key) ?: return null
        val env = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(CrowdingAttendance.serializer()), text)
        }.getOrNull() ?: return null

        val result = env.results?.takeIf { env.success } ?: return null
        val hasData = result.crowding.isNotEmpty() || result.attendance.isNotEmpty()
        val historical = GeoMath.isHistoricalDate(date, PlatformContext.nowEpochMs())
        if (hasData || historical) {
            val ttl = if (historical) TTL_HISTORICAL_DAY else TTL_RECENT_DAY
            writeCache(key, result, CrowdingAttendance.serializer(), ttl)
        }
        return result
    }

    suspend fun fetchMovements(date: String): MovementsMedians? {
        val key = "/api/movements?date=$date"
        readCache(key, MovementsMedians.serializer())?.let { return it }

        val text = getText(key) ?: return null
        val env = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(MovementsMedians.serializer()), text)
        }.getOrNull() ?: return null

        val result = env.results?.takeIf { env.success } ?: return null
        val hasData = result.totPass.isNotEmpty() || result.percentile50.isNotEmpty()
        val historical = GeoMath.isHistoricalDate(date, PlatformContext.nowEpochMs())
        if (hasData || historical) {
            val ttl = if (historical) TTL_HISTORICAL_DAY else TTL_RECENT_DAY
            writeCache(key, result, MovementsMedians.serializer(), ttl)
        }
        return result
    }

    suspend fun fetchYearlyStats(year: Int, slot: String): YearlyStatsPayload? {
        val key = "/api/yearly?year=$year&slot=$slot"
        readCache(key, YearlyStatsPayload.serializer())?.takeIf { it.pairs != null }?.let { return it }

        val text = getText(key) ?: return null
        val env = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(YearlyStatsPayload.serializer()), text)
        }.getOrNull() ?: return null

        val result = env.results?.takeIf { env.success } ?: return null
        if (result.dates.isNotEmpty()) {
            val isPastYear = year < PlatformContext.currentUtcYear()
            val ttl = if (isPastYear) TTL_HISTORICAL_YEAR else TTL_CURRENT_YEAR
            writeCache(key, result, YearlyStatsPayload.serializer(), ttl)
        }
        return result
    }

    suspend fun fetchStreetRoutes(): StreetRoutesBundle? {
        val key = "/data/street-routes.json"
        readCache(key, StreetRoutesBundle.serializer())?.let { return it }

        val text = getText(key) ?: return null
        val bundle = runCatching {
            json.decodeFromString(StreetRoutesBundle.serializer(), text)
        }.getOrNull() ?: return null

        if (bundle.segments.isNotEmpty()) {
            writeCache(key, bundle, StreetRoutesBundle.serializer(), TTL_STREET_ROUTES)
        }
        return bundle
    }

    suspend fun fetchWeekdayZoneProfiles(): WeekdayZonesPayload? {
        val key = "/api/yearly?weekday=zones"
        readCache(key, WeekdayZonesPayload.serializer())?.takeIf { it.zones.isNotEmpty() }?.let { return it }

        val text = getText(key) ?: return null
        val env = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(WeekdayZonesPayload.serializer()), text)
        }.getOrNull() ?: return null

        val result = env.results?.takeIf { env.success && it.zones.isNotEmpty() } ?: return null
        writeCache(key, result, WeekdayZonesPayload.serializer(), TTL_WEEKDAY_PROFILES)
        return result
    }

    suspend fun fetchWeekdayArcProfiles(dow: Int): WeekdayArcsPayload? {
        val cleanDow = dow.coerceIn(0, 6)
        val key = "/api/yearly?weekday=arcs&dow=$cleanDow"
        readCache(key, WeekdayArcsPayload.serializer())?.takeIf { it.dayCount > 0 }?.let { return it }

        val text = getText(key) ?: return null
        val env = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(WeekdayArcsPayload.serializer()), text)
        }.getOrNull() ?: return null

        val result = env.results?.takeIf { env.success && it.dayCount > 0 } ?: return null
        writeCache(key, result, WeekdayArcsPayload.serializer(), TTL_WEEKDAY_PROFILES)
        return result
    }

    suspend fun fetchYearlyWeather(year: Int): YearlyWeatherPayload? {
        val key = "/api/yearly?weather=$year"
        readCache(key, YearlyWeatherPayload.serializer())?.takeIf { payload ->
            payload.days.isNotEmpty() && (year < 2023 || payload.days.values.any { it.q != null })
        }?.let { return it }

        val text = getText(key) ?: return null
        val env = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(YearlyWeatherPayload.serializer()), text)
        }.getOrNull() ?: return null

        val result = env.results?.takeIf { env.success && it.days.isNotEmpty() } ?: return null
        val isPastYear = year < PlatformContext.currentUtcYear()
        val ttl = if (isPastYear) TTL_HISTORICAL_YEAR else TTL_CURRENT_YEAR
        writeCache(key, result, YearlyWeatherPayload.serializer(), ttl)
        return result
    }

    companion object {
        const val PROD_BASE_URL = "https://bolognawifimap.valorous.dev"
        private const val MAX_CACHE_ENTRIES = 220

        private const val MS_MINUTE = 60_000L
        private const val MS_HOUR = 60L * MS_MINUTE
        private const val MS_DAY = 24L * MS_HOUR

        const val TTL_METADATA = 30L * MS_MINUTE
        const val TTL_AREAS = 24L * MS_HOUR
        const val TTL_RECENT_DAY = 30L * MS_MINUTE
        const val TTL_HISTORICAL_DAY = 365L * MS_DAY
        const val TTL_CURRENT_YEAR = 6L * MS_HOUR
        const val TTL_HISTORICAL_YEAR = 365L * MS_DAY
        const val TTL_STREET_ROUTES = 7L * MS_DAY
        const val TTL_WEEKDAY_PROFILES = 7L * MS_DAY
    }
}
