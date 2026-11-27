package com.shrey.reelvault.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class Settings(
    val startMuted: Boolean = false,
    val autoplay: Boolean = true,
    val wifiOnly: Boolean = false,
    val feedSort: Sort = Sort.NEWEST,
    val libraryGrid: Boolean = true,
)

class Prefs(private val context: Context) {
    private object K {
        val muted = booleanPreferencesKey("start_muted")
        val autoplay = booleanPreferencesKey("autoplay")
        val wifiOnly = booleanPreferencesKey("wifi_only")
        val feedSort = stringPreferencesKey("feed_sort")
        val grid = booleanPreferencesKey("library_grid")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            startMuted = p[K.muted] ?: false,
            autoplay = p[K.autoplay] ?: true,
            wifiOnly = p[K.wifiOnly] ?: false,
            feedSort = p[K.feedSort]?.let { runCatching { Sort.valueOf(it) }.getOrNull() } ?: Sort.NEWEST,
            libraryGrid = p[K.grid] ?: true,
        )
    }

    suspend fun setMuted(v: Boolean) = context.dataStore.edit { it[K.muted] = v }
    suspend fun setAutoplay(v: Boolean) = context.dataStore.edit { it[K.autoplay] = v }
    suspend fun setWifiOnly(v: Boolean) = context.dataStore.edit { it[K.wifiOnly] = v }
    suspend fun setFeedSort(v: Sort) = context.dataStore.edit { it[K.feedSort] = v.name }
    suspend fun setGrid(v: Boolean) = context.dataStore.edit { it[K.grid] = v }
}
