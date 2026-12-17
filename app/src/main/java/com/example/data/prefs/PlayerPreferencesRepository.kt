package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.playerPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "cinedrive_player_prefs")

data class PlayerPreferences(
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoPlayNext: Boolean = true,
    val defaultAspectMode: String = "FIT"
)

class PlayerPreferencesRepository(private val context: Context) {
    private val speedKey = floatPreferencesKey("default_playback_speed")
    private val autoPlayKey = booleanPreferencesKey("auto_play_next")
    private val aspectKey = stringPreferencesKey("default_aspect_mode")

    val preferences: Flow<PlayerPreferences> = context.playerPrefsDataStore.data.map { prefs ->
        PlayerPreferences(
            defaultPlaybackSpeed = prefs[speedKey] ?: 1.0f,
            autoPlayNext = prefs[autoPlayKey] ?: true,
            defaultAspectMode = prefs[aspectKey] ?: "FIT"
        )
    }

    suspend fun setDefaultSpeed(speed: Float) {
        context.playerPrefsDataStore.edit { it[speedKey] = speed }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.playerPrefsDataStore.edit { it[autoPlayKey] = enabled }
    }

    suspend fun setDefaultAspectMode(mode: String) {
        context.playerPrefsDataStore.edit { it[aspectKey] = mode }
    }
}
