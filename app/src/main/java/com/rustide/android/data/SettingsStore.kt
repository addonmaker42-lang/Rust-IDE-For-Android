package com.rustide.android.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore by preferencesDataStore(name = "rustide_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val CHANNEL = stringPreferencesKey("channel")
        val EDITION = stringPreferencesKey("edition")
        val RELEASE = booleanPreferencesKey("release")
        val FONT = intPreferencesKey("font_size")
        val LAST_PROJECT = stringPreferencesKey("last_project")
        val BACKEND = stringPreferencesKey("backend")
    }

    val settings: Flow<Settings> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }

    suspend fun update(transform: (Settings) -> Settings) {
        context.settingsDataStore.edit { prefs ->
            val next = transform(prefs.toSettings())
            prefs[Keys.CHANNEL] = next.channel
            prefs[Keys.EDITION] = next.edition
            prefs[Keys.RELEASE] = next.release
            prefs[Keys.FONT] = next.fontSize
            prefs[Keys.BACKEND] = next.backend
            val last = next.lastProject
            if (last != null) prefs[Keys.LAST_PROJECT] = last else prefs.remove(Keys.LAST_PROJECT)
        }
    }

    private fun Preferences.toSettings() = Settings(
        channel = this[Keys.CHANNEL] ?: "stable",
        edition = this[Keys.EDITION] ?: "2021",
        release = this[Keys.RELEASE] ?: false,
        fontSize = this[Keys.FONT] ?: 14,
        lastProject = this[Keys.LAST_PROJECT],
        backend = this[Keys.BACKEND] ?: Backend.PLAYGROUND,
    )
}
