package dev.valorous.bolognawifimap.android

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.valorous.bolognawifimap.android.ui.BolognaWiFiMapApp
import dev.valorous.bolognawifimap.android.ui.theme.BolognaWiFiMapTheme
import dev.valorous.bolognawifimap.shared.model.MapStyleType
import dev.valorous.bolognawifimap.shared.model.ThemeMode
import dev.valorous.bolognawifimap.shared.platform.initAndroidPlatform
import dev.valorous.bolognawifimap.shared.state.BolognaMapStore
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

class MainActivity : ComponentActivity() {
    private lateinit var store: BolognaMapStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        initAndroidPlatform(applicationContext)
        MapLibre.getInstance(applicationContext)

        // Attach Referer & X-Bologna-Client headers to MapLibre tile requests for bologna-tiles.valorous.dev WAF
        val tileClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("Referer", "https://bolognawifimap.valorous.dev/")
                    .header("X-Bologna-Client", "android")
                    .build()
                chain.proceed(req)
            }
            .build()
        HttpRequestUtil.setOkHttpClient(tileClient)

        store = BolognaMapStore()
        intent?.dataString?.let { uri -> store.applyDeepLink(uri) }
        store.start()

        setContent {
            val state by store.state.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (state.settings.theme) {
                ThemeMode.System -> systemDark
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            // Satellite imagery is dark underneath, so use light status-bar icons on Satellite or Dark mode
            val darkSystemBarIcons = !isDark && state.mapStyle != MapStyleType.Satellite

            LaunchedEffect(darkSystemBarIcons) {
                val style = if (darkSystemBarIcons) {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            BolognaWiFiMapTheme(darkTheme = isDark, activeView = state.view) {
                BolognaWiFiMapApp(
                    store = store,
                    state = state,
                    isDark = isDark,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.let { uri -> store.applyDeepLink(uri) }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            store.dispose()
        }
    }
}
