package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.wallifyPrefs: DataStore<Preferences> by preferencesDataStore(name = "wallify_prefs")

class ThemePreferencesRepository(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")

    val themeMode: Flow<ThemeMode> = context.applicationContext.wallifyPrefs.data
        .catch { ex ->
            if (ex is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw ex
        }
        .map { prefs ->
            ThemeMode.fromRaw(prefs[themeKey])
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.applicationContext.wallifyPrefs.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }
}
