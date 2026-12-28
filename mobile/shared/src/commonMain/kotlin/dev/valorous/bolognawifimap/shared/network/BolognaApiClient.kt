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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
 * Shared KMP API client talking to `https://bolognawifimap.valorous.dev` (daily D1 API) and
 * `https://bologna-stats.valorous.dev` (direct R2 CDN for areas, metadata, yearly rollups,
 * weekday profiles & weather, with automatic Worker API fallback), with in-flight request
 * deduplication and persistent disk caching aligned to the Worker's 06:00 / 09:30 UTC cron schedule.
 */
class BolognaApiClient(
    private val baseUrl: String = PROD_BASE_URL,
    private val statsBaseUrl: String = PROD_STATS_BASE_URL,
    private val http: HttpClient = PlatformContext.createHttpClient(),
    private val cache: DiskCache = PlatformContext.createDiskCache(),
    private val clientHeader: String = PlatformContext.clientHeaderValue,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val inFlightMutex = Mutex()
    private val inFlight = HashMap<String, CompletableDeferred<Any?>>()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> deduplicated(key: String, block: suspend () -> T?): T? {
        var owner = false
        val deferred: CompletableDeferred<Any?> = inFlightMutex.withLock {
            val existing = inFlight[key]
            if (existing != null) {
                existing
            } else {
                owner = true
                CompletableDeferred<Any?>().also { inFlight[key] = it }
            }
        }
        if (!owner) {
            return deferred.await() as T?
        }
        return try {
            val result = block()
            deferred.complete(result)
            result
        } catch (ce: CancellationException) {
            deferred.complete(null)
            throw ce
        } catch (_: Throwable) {
            deferred.complete(null)
            null
        } finally {
            withContext(NonCancellable) {
                inFlightMutex.withLock {
                    if (inFlight[key] === deferred) {
                        inFlight.remove(key)
                    }
                }
            }
        }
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

    private suspend fun getUrlText(url: String): String? {
        return runCatching {
            val response = http.get(url) {
                header("X-Bologna-Client", clientHeader)
                header("Referer", "$baseUrl/")
            }
            if (!response.status.isSuccess()) return null
            response.bodyAsText()
        }.getOrNull()
    }

    private suspend fun getText(path: String): String? = getUrlText("$baseUrl$path")

    /**
     * Fetch raw unwrapped JSON directly from `bologna-stats.valorous.dev` (0 Worker calls, 0 D1 reads),
     * falling back transparently to `$baseUrl/api/yearly?...` on HTTP 404, outdated schema, or network error.
     */
    private suspend fun <T> fetchStatsWithFallback(
        r2Path: String,
        fallbackPath: String,
        serializer: KSerializer<T>,
        isValidDirect: (T) -> Boolean,
        isValidFallback: (T) -> Boolean = isValidDirect,
    ): T? {
        val trimmedStats = statsBaseUrl.trimEnd('/')
        if (trimmedStats.isNotEmpty()) {
            val directText = getUrlText("$trimmedStats/$r2Path")
            if (directText != null) {
                val directPayload = runCatching {
                    json.decodeFromString(serializer, directText)
                }.getOrNull()
                if (directPayload != null && isValidDirect(directPayload)) {
                    return directPayload
                }
            }
        }

        val fallbackText = getText(fallbackPath) ?: return null
        val env = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(serializer), fallbackText)
        }.getOrNull() ?: return null
        return env.results?.takeIf { env.success && isValidFallback(it) }
    }

    suspend fun fetchMetadata(): DateRangeMetadata? {
        val key = "/api/metadata"
        return deduplicated(key) {
            readCache(key, DateRangeMetadata.serializer())?.let { return@deduplicated it }

            val result = fetchStatsWithFallback(
                r2Path = "metadata.json",
                fallbackPath = key,
                serializer = DateRangeMetadata.serializer(),
                isValidDirect = {
                    it.crowdingAttendance.maxDate != null || it.movements.maxDate != null
                },
                isValidFallback = { true },
            ) ?: return@deduplicated null

            if (result.crowdingAttendance.maxDate != null || result.movements.maxDate != null) {
                val ttl = GeoMath.msUntilNextSyncUtc(PlatformContext.nowEpochMs(), GeoMath.SYNC_WINDOWS_MAIN)
                writeCache(key, result, DateRangeMetadata.serializer(), ttl)
            }
            result
        }
    }

    suspend fun fetchAreas(): List<Area>? {
        val key = "/api/areas"
        val listSer = ListSerializer(Area.serializer())
        return deduplicated(key) {
            readCache(key, listSer)?.takeIf { it.isNotEmpty() }?.let { return@deduplicated it }

            val result = fetchStatsWithFallback(
                r2Path = "areas.json",
                fallbackPath = key,
                serializer = listSer,
                isValidDirect = { it.isNotEmpty() },
            ) ?: return@deduplicated null

            writeCache(key, result, listSer, TTL_AREAS)
            result
        }
    }

    suspend fun fetchCrowdingAttendance(date: String): CrowdingAttendance? {
        val key = "/api/crowding_attendance?date=$date"
        return deduplicated(key) {
            readCache(key, CrowdingAttendance.serializer())?.let { return@deduplicated it }

            val text = getText(key) ?: return@deduplicated null
            val env = runCatching {
                json.decodeFromString(ApiEnvelope.serializer(CrowdingAttendance.serializer()), text)
            }.getOrNull() ?: return@deduplicated null

            val result = env.results?.takeIf { env.success } ?: return@deduplicated null
            val now = PlatformContext.nowEpochMs()
            val hasData = result.crowding.isNotEmpty() || result.attendance.isNotEmpty()
            val historical = GeoMath.isHistoricalDate(date, now)
            if (hasData) {
                val ttl = if (historical) TTL_HISTORICAL_DAY else GeoMath.msUntilNextSyncUtc(now, GeoMath.SYNC_WINDOWS_MAIN)
                writeCache(key, result, CrowdingAttendance.serializer(), ttl)
            } else if (historical) {
                writeCache(key, result, CrowdingAttendance.serializer(), GeoMath.msUntilNextSyncUtc(now, GeoMath.SYNC_WINDOWS_MAIN))
            }
            result
        }
    }

    suspend fun fetchMovements(date: String): MovementsMedians? {
        val key = "/api/movements?date=$date"
        return deduplicated(key) {
            readCache(key, MovementsMedians.serializer())?.let { return@deduplicated it }

            val text = getText(key) ?: return@deduplicated null
            val env = runCatching {
                json.decodeFromString(ApiEnvelope.serializer(MovementsMedians.serializer()), text)
            }.getOrNull() ?: return@deduplicated null

            val result = env.results?.takeIf { env.success } ?: return@deduplicated null
            val now = PlatformContext.nowEpochMs()
            val hasData = result.totPass.isNotEmpty() || result.percentile50.isNotEmpty()
            val historical = GeoMath.isHistoricalDate(date, now)
            if (hasData) {
                val ttl = if (historical) TTL_HISTORICAL_DAY else GeoMath.msUntilNextSyncUtc(now, GeoMath.SYNC_WINDOWS_MAIN)
                writeCache(key, result, MovementsMedians.serializer(), ttl)
            } else if (historical) {
                writeCache(key, result, MovementsMedians.serializer(), GeoMath.msUntilNextSyncUtc(now, GeoMath.SYNC_WINDOWS_MAIN))
            }
            result
        }
    }

    suspend fun fetchYearlyStats(year: Int, slot: String): YearlyStatsPayload? {
        val key = "/api/yearly?year=$year&slot=$slot"
        return deduplicated(key) {
            readCache(key, YearlyStatsPayload.serializer())?.takeIf { it.pairs != null }?.let { return@deduplicated it }

            val result = fetchStatsWithFallback(
                r2Path = "yearly/$year/$slot.json",
                fallbackPath = key,
                serializer = YearlyStatsPayload.serializer(),
                isValidDirect = { it.pairs != null },
                isValidFallback = { true },
            ) ?: return@deduplicated null

            if (result.dates.isNotEmpty()) {
                val isPastYear = year < PlatformContext.currentUtcYear()
                val ttl = if (isPastYear) {
                    TTL_HISTORICAL_YEAR
                } else {
                    GeoMath.msUntilNextSyncUtc(PlatformContext.nowEpochMs(), GeoMath.SYNC_WINDOWS_MAIN)
                }
                writeCache(key, result, YearlyStatsPayload.serializer(), ttl)
            }
            result
        }
    }

    suspend fun fetchStreetRoutes(): StreetRoutesBundle? {
        val key = "/data/street-routes.json"
        return deduplicated(key) {
            readCache(key, StreetRoutesBundle.serializer())?.let { return@deduplicated it }

            val text = getText(key) ?: return@deduplicated null
            val bundle = runCatching {
                json.decodeFromString(StreetRoutesBundle.serializer(), text)
            }.getOrNull() ?: return@deduplicated null

            if (bundle.segments.isNotEmpty()) {
                writeCache(key, bundle, StreetRoutesBundle.serializer(), TTL_STREET_ROUTES)
            }
            bundle
        }
    }

    suspend fun fetchWeekdayZoneProfiles(): WeekdayZonesPayload? {
        val key = "/api/yearly?weekday=zones"
        return deduplicated(key) {
            readCache(key, WeekdayZonesPayload.serializer())?.takeIf { it.city != null && it.zones.isNotEmpty() }?.let { return@deduplicated it }

            val result = fetchStatsWithFallback(
                r2Path = "profiles/weekday_zones.json",
                fallbackPath = key,
                serializer = WeekdayZonesPayload.serializer(),
                isValidDirect = { it.city != null && it.zones.isNotEmpty() },
                isValidFallback = { it.zones.isNotEmpty() },
            ) ?: return@deduplicated null

            writeCache(key, result, WeekdayZonesPayload.serializer(), TTL_WEEKDAY_PROFILES)
            result
        }
    }

    suspend fun fetchWeekdayArcProfiles(dow: Int): WeekdayArcsPayload? {
        val cleanDow = dow.coerceIn(0, 6)
        val key = "/api/yearly?weekday=arcs&dow=$cleanDow"
        return deduplicated(key) {
            readCache(key, WeekdayArcsPayload.serializer())?.takeIf { it.dayCount > 0 }?.let { return@deduplicated it }

            val result = fetchStatsWithFallback(
                r2Path = "profiles/weekday_arcs_$cleanDow.json",
                fallbackPath = key,
                serializer = WeekdayArcsPayload.serializer(),
                isValidDirect = { it.dayCount > 0 },
            ) ?: return@deduplicated null

            writeCache(key, result, WeekdayArcsPayload.serializer(), TTL_WEEKDAY_PROFILES)
            result
        }
    }

    suspend fun fetchYearlyWeather(year: Int): YearlyWeatherPayload? {
        val key = "/api/yearly?weather=$year"
        return deduplicated(key) {
            readCache(key, YearlyWeatherPayload.serializer())?.takeIf { payload ->
                payload.days.isNotEmpty() &&
                    (year < 2023 || payload.days.values.any { it.q != null }) &&
                    payload.days.values.any { it.f != null }
            }?.let { return@deduplicated it }

            val result = fetchStatsWithFallback(
                r2Path = "weather/$year.json",
                fallbackPath = key,
                serializer = YearlyWeatherPayload.serializer(),
                isValidDirect = { payload ->
                    payload.days.isNotEmpty() &&
                        (year < 2023 || payload.days.values.any { it.q != null }) &&
                        payload.days.values.any { it.f != null }
                },
                isValidFallback = { it.days.isNotEmpty() },
            ) ?: return@deduplicated null

            val isPastYear = year < PlatformContext.currentUtcYear()
            val ttl = if (isPastYear) {
                TTL_HISTORICAL_YEAR
            } else {
                GeoMath.msUntilNextSyncUtc(PlatformContext.nowEpochMs(), GeoMath.SYNC_WINDOWS_WEATHER)
            }
            writeCache(key, result, YearlyWeatherPayload.serializer(), ttl)
            result
        }
    }

    companion object {
        const val PROD_BASE_URL = "https://bolognawifimap.valorous.dev"
        const val PROD_STATS_BASE_URL = "https://bologna-stats.valorous.dev"
        private const val MAX_CACHE_ENTRIES = 220

        private const val MS_MINUTE = 60_000L
        private const val MS_HOUR = 60L * MS_MINUTE
        private const val MS_DAY = 24L * MS_HOUR

        const val TTL_AREAS = 24L * MS_HOUR
        const val TTL_HISTORICAL_DAY = 365L * MS_DAY
        const val TTL_HISTORICAL_YEAR = 365L * MS_DAY
        const val TTL_STREET_ROUTES = 7L * MS_DAY
        const val TTL_WEEKDAY_PROFILES = 7L * MS_DAY
    }
}
