@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package dev.valorous.bolognawifimap.shared.platform

import dev.valorous.bolognawifimap.shared.model.AppLocale
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
import platform.Foundation.NSString
import platform.Foundation.NSTimeZone
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.preferredLanguages
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.timeZoneWithName
import platform.Foundation.writeToFile

private class AppleDiskCache : DiskCache {
    private val fm = NSFileManager.defaultManager
    private val cacheDir: String by lazy {
        val urls = fm.URLsForDirectory(NSCachesDirectory, NSUserDomainMask)
        val base = (urls.firstOrNull() as? NSURL)?.path ?: "/tmp"
        val dir = "$base/bwfm-api-v2"
        if (!fm.fileExistsAtPath(dir)) {
            fm.createDirectoryAtPath(dir, true, null, null)
        }
        dir
    }

    private fun safeFileName(key: String): String {
        val hash1 = key.hashCode().toUInt().toString(16).padStart(8, '0')
        val hash2 = key.reversed().hashCode().toUInt().toString(16).padStart(8, '0')
        val clean = key.filter { it.isLetterOrDigit() }.takeLast(24)
        return "$cacheDir/${clean}_${hash1}_${hash2}.json"
    }

    override fun read(key: String): String? = runCatching {
        val path = safeFileName(key)
        if (!fm.fileExistsAtPath(path)) return null
        NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
    }.getOrNull()

    override fun write(key: String, content: String) {
        runCatching {
            val path = safeFileName(key)
            val ns = NSString.create(string = content)
            ns.writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)
        }
    }

    override fun delete(key: String) {
        runCatching {
            val path = safeFileName(key)
            if (fm.fileExistsAtPath(path)) fm.removeItemAtPath(path, null)
        }
    }

    override fun pruneIfNeeded(maxEntries: Int) {
        runCatching {
            val items = fm.contentsOfDirectoryAtPath(cacheDir, null) ?: return
            if (items.size <= maxEntries) return
            val overflow = items.size - maxEntries
            for (i in 0 until overflow) {
                val name = items[i] as? String ?: continue
                fm.removeItemAtPath("$cacheDir/$name", null)
            }
        }
    }
}

private class AppleKeyValueStorage : KeyValueStorage {
    private val defaults = NSUserDefaults.standardUserDefaults
    override fun getString(key: String): String? = defaults.stringForKey("bwfm_$key")
    override fun putString(key: String, value: String) {
        defaults.setObject(value, forKey = "bwfm_$key")
    }
}

actual object PlatformContext {
    actual val clientHeaderValue: String = "ios"

    actual fun createHttpClient(): HttpClient = HttpClient(Darwin) {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                isLenient = true
            })
        }
    }

    actual fun createDiskCache(): DiskCache = AppleDiskCache()

    actual fun createKeyValueStorage(): KeyValueStorage = AppleKeyValueStorage()

    actual fun nowEpochMs(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

    actual fun currentUtcYear(): Int {
        val cal = NSCalendar.currentCalendar
        cal.timeZone = NSTimeZone.timeZoneWithName("UTC")!!
        val comps = cal.components(NSCalendarUnitYear, fromDate = NSDate())
        return comps.year.toInt()
    }

    actual fun currentUtcHour(): Int {
        val cal = NSCalendar.currentCalendar
        cal.timeZone = NSTimeZone.timeZoneWithName("UTC")!!
        val comps = cal.components(NSCalendarUnitHour, fromDate = NSDate())
        return comps.hour.toInt()
    }

    actual fun currentRomeIsoDate(): String {
        val cal = NSCalendar.currentCalendar
        cal.timeZone = NSTimeZone.timeZoneWithName("Europe/Rome") ?: NSTimeZone.timeZoneWithName("UTC")!!
        val comps = cal.components(
            NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay,
            fromDate = NSDate(),
        )
        val y = comps.year.toInt().toString().padStart(4, '0')
        val m = comps.month.toInt().toString().padStart(2, '0')
        val d = comps.day.toInt().toString().padStart(2, '0')
        return "$y-$m-$d"
    }

    actual fun currentRomeHour(): Int {
        val cal = NSCalendar.currentCalendar
        cal.timeZone = NSTimeZone.timeZoneWithName("Europe/Rome") ?: NSTimeZone.timeZoneWithName("UTC")!!
        val comps = cal.components(NSCalendarUnitHour, fromDate = NSDate())
        return comps.hour.toInt()
    }

    actual fun currentLocalHourMinute(): Pair<Int, Int> {
        val cal = NSCalendar.currentCalendar
        val comps = cal.components(NSCalendarUnitHour or NSCalendarUnitMinute, fromDate = NSDate())
        return comps.hour.toInt() to comps.minute.toInt()
    }

    actual fun systemLocale(): AppLocale {
        val preferred = (NSLocale.preferredLanguages.firstOrNull() as? String)?.lowercase() ?: "en"
        return if (preferred.startsWith("it")) AppLocale.It else AppLocale.En
    }

    actual fun systemUses24HourClock(): Boolean {
        val fmt = NSDateFormatter.dateFormatFromTemplate("j", options = 0u, locale = NSLocale.currentLocale)
        return fmt == null || !fmt.contains("a")
    }
}
