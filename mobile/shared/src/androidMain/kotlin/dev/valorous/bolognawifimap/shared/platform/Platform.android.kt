package dev.valorous.bolognawifimap.shared.platform

import android.content.Context
import android.text.format.DateFormat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.valorous.bolognawifimap.shared.model.AppLocale
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

private val Context.bolognaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bwfm_datastore",
    produceMigrations = { ctx -> listOf(SharedPreferencesMigration(ctx, "bwfm_settings")) },
)

private var appContext: Context? = null
private var dataStoreKv: AndroidDataStoreKeyValueStorage? = null

/** Must be called once from `MainActivity.onCreate` or `Application.onCreate`. */
fun initAndroidPlatform(context: Context) {
    val ctx = context.applicationContext
    appContext = ctx
    if (dataStoreKv == null) {
        dataStoreKv = AndroidDataStoreKeyValueStorage(ctx.bolognaDataStore)
    }
}

private class AndroidDiskCache(private val dir: File) : DiskCache {
    init {
        if (!dir.exists()) dir.mkdirs()
    }

    private fun fileFor(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$hex.json")
    }

    override fun read(key: String): String? = runCatching {
        val f = fileFor(key)
        if (f.exists()) f.readText(Charsets.UTF_8) else null
    }.getOrNull()

    override fun write(key: String, content: String) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val target = fileFor(key)
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(content, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    override fun delete(key: String) {
        runCatching { fileFor(key).delete() }
    }

    override fun pruneIfNeeded(maxEntries: Int) {
        runCatching {
            val files = dir.listFiles() ?: return
            if (files.size <= maxEntries) return
            files.sortBy { it.lastModified() }
            val overflow = files.size - maxEntries
            for (i in 0 until overflow) {
                files[i].delete()
            }
        }
    }
}

/**
 * Jetpack Preferences DataStore-backed KeyValueStorage:
 * hydrates an in-memory snapshot once on startup for instant synchronous reads, and writes
 * updates asynchronously to DataStore on Dispatchers.IO with automatic SharedPreferences migration.
 */
private class AndroidDataStoreKeyValueStorage(
    private val dataStore: DataStore<Preferences>,
) : KeyValueStorage {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = ConcurrentHashMap<String, String>()

    init {
        runCatching {
            val prefs = runBlocking(Dispatchers.IO) { dataStore.data.first() }
            for ((k, v) in prefs.asMap()) {
                if (v is String) cache[k.name] = v
            }
        }
    }

    override fun getString(key: String): String? = cache[key]

    override fun putString(key: String, value: String) {
        cache[key] = value
        scope.launch {
            runCatching {
                dataStore.edit { prefs ->
                    prefs[stringPreferencesKey(key)] = value
                }
            }
        }
    }
}

private object MemoryKeyValueStorage : KeyValueStorage {
    private val map = HashMap<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String) {
        map[key] = value
    }
}

actual object PlatformContext {
    actual val clientHeaderValue: String = "android"

    actual fun createHttpClient(): HttpClient = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                isLenient = true
            })
        }
    }

    actual fun createDiskCache(): DiskCache {
        val base = appContext?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        return AndroidDiskCache(File(base, "bwfm-api-v2"))
    }

    actual fun createKeyValueStorage(): KeyValueStorage {
        dataStoreKv?.let { return it }
        val ctx = appContext ?: return MemoryKeyValueStorage
        return AndroidDataStoreKeyValueStorage(ctx.bolognaDataStore).also { dataStoreKv = it }
    }

    actual fun nowEpochMs(): Long = System.currentTimeMillis()

    actual fun currentUtcYear(): Int {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        return cal.get(Calendar.YEAR)
    }

    actual fun currentUtcHour(): Int {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    actual fun currentRomeIsoDate(): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Europe/Rome"))
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return "%04d-%02d-%02d".format(Locale.US, y, m, d)
    }

    actual fun currentRomeHour(): Int {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Europe/Rome"))
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    actual fun currentLocalHourMinute(): Pair<Int, Int> {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    }

    actual fun systemLocale(): AppLocale {
        val lang = Locale.getDefault().language.lowercase()
        return if (lang.startsWith("it")) AppLocale.It else AppLocale.En
    }

    actual fun systemUses24HourClock(): Boolean {
        val ctx = appContext ?: return true
        return runCatching { DateFormat.is24HourFormat(ctx) }.getOrDefault(true)
    }
}
