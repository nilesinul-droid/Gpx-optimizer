package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore by preferencesDataStore(name = "gpx_theme_prefs")

data class ThemePreferences(
    val wallpaperUriOrUrl: String = "",
    val darknessTint: Float = 0.55f
)

class ThemePreferencesRepository(private val context: Context) {

    private object Keys {
        val WALLPAPER = stringPreferencesKey("wallpaper_uri_or_url")
        val TINT = floatPreferencesKey("darkness_tint")
    }

    val preferencesFlow: Flow<ThemePreferences> = context.themeDataStore.data.map { prefs ->
        ThemePreferences(
            wallpaperUriOrUrl = prefs[Keys.WALLPAPER] ?: "",
            darknessTint = (prefs[Keys.TINT] ?: 0.55f).coerceIn(0.2f, 0.9f)
        )
    }

    suspend fun saveWallpaper(uriOrUrl: String) {
        context.themeDataStore.edit { prefs ->
            prefs[Keys.WALLPAPER] = uriOrUrl
        }
    }

    suspend fun saveTint(tint: Float) {
        context.themeDataStore.edit { prefs ->
            prefs[Keys.TINT] = tint.coerceIn(0.2f, 0.9f)
        }
    }

    suspend fun resetWallpaper() {
        context.themeDataStore.edit { prefs ->
            prefs.remove(Keys.WALLPAPER)
        }
    }
}
