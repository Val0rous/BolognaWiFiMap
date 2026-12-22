package dev.valorous.bolognawifimap.shared.platform

import dev.valorous.bolognawifimap.shared.model.AppLocale
import io.ktor.client.HttpClient

/**
 * Platform abstractions implemented in `androidMain` (OkHttp, java.io, java.util.TimeZone, SharedPreferences)
 * and `appleMain` (Darwin URLSession, NSFileManager, NSTimeZone, NSUserDefaults).
 */
interface DiskCache {
    fun read(key: String): String?
    fun write(key: String, content: String)
    fun delete(key: String)
    fun pruneIfNeeded(maxEntries: Int)
}

interface KeyValueStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

expect object PlatformContext {
    /** Client identifier sent in `X-Bologna-Client` ("android" or "ios"). */
    val clientHeaderValue: String

    fun createHttpClient(): HttpClient
    fun createDiskCache(): DiskCache
    fun createKeyValueStorage(): KeyValueStorage

    fun nowEpochMs(): Long
    fun currentUtcYear(): Int
    fun currentUtcHour(): Int

    /** Current calendar date in Europe/Rome (YYYY-MM-DD). */
    fun currentRomeIsoDate(): String

    /** Current hour (0..23) in Europe/Rome. */
    fun currentRomeHour(): Int

    /** Current local device hour (0..23) and minute (0..59). */
    fun currentLocalHourMinute(): Pair<Int, Int>

    /** Device default language mapped to AppLocale.En or AppLocale.It. */
    fun systemLocale(): AppLocale

    /** Whether the user's device defaults to a 24-hour clock. */
    fun systemUses24HourClock(): Boolean
}
