package com.maloxx.android.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.appSettingsDataStore by preferencesDataStore(name = "melo_settings")

enum class MusicQuality(val rawValue: String, val title: String) {
    STANDARD("128000", "标准"),
    HIGH("320000", "高品质"),
    LOSSLESS("flac", "无损");

    val bitrate: String get() = if (this == LOSSLESS) "350000" else rawValue
}

/**
 * Persisted application preferences. Ported from
 * MeloX/Core/Settings/AppSettings.swift. Uses DataStore and exposes both
 * blocking reads (for synchronous wiring) and reactive flows.
 */
class AppSettings(private val context: Context) {

    private val store get() = context.applicationContext.appSettingsDataStore

    private object Keys {
        val COOKIE = stringPreferencesKey("musicCookie")
        val QUALITY = stringPreferencesKey("musicQuality")
        val AREA = stringPreferencesKey("musicArea")
        val SHOW_PLAY_COUNT = booleanPreferencesKey("showPlayCount")
        val LYRICS_TRANSLATION = booleanPreferencesKey("lyricsTranslationEnabled")
        val LYRICS_WORD_BY_WORD = booleanPreferencesKey("lyricsWordByWord")
        val LYRICS_FONT_SIZE = stringPreferencesKey("lyricsFontSize")
        val PREVIOUS_RESTARTS = booleanPreferencesKey("previousRestartsCurrentSong")
    }

    // Backed by a hot in-memory cache seeded once at construction so synchronous
    // reads from non-coroutine call sites (NeteaseDirectClient) stay simple.
    private val cache: Preferences = runBlocking { store.data.first() }

    var cookie: String
        get() = cache[Keys.COOKIE] ?: ""
        set(value) = runBlocking {
            store.edit { it[Keys.COOKIE] = value }
        }

    var quality: MusicQuality
        get() = MusicQuality.entries.firstOrNull { it.rawValue == cache[Keys.QUALITY] }
            ?: MusicQuality.HIGH
        set(value) = runBlocking {
            store.edit { it[Keys.QUALITY] = value.rawValue }
        }

    var musicArea: String
        get() = cache[Keys.AREA] ?: "ALL"
        set(value) = runBlocking {
            store.edit { it[Keys.AREA] = value }
        }

    var showPlayCount: Boolean
        get() = cache[Keys.SHOW_PLAY_COUNT] ?: true
        set(value) = runBlocking {
            store.edit { it[Keys.SHOW_PLAY_COUNT] = value }
        }

    var lyricsTranslationEnabled: Boolean
        get() = cache[Keys.LYRICS_TRANSLATION] ?: true
        set(value) = runBlocking {
            store.edit { it[Keys.LYRICS_TRANSLATION] = value }
        }

    var lyricsWordByWord: Boolean
        get() = cache[Keys.LYRICS_WORD_BY_WORD] ?: true
        set(value) = runBlocking {
            store.edit { it[Keys.LYRICS_WORD_BY_WORD] = value }
        }

    var lyricsFontSize: Float
        get() = cache[Keys.LYRICS_FONT_SIZE]?.toFloatOrNull() ?: 20f
        set(value) = runBlocking {
            store.edit { it[Keys.LYRICS_FONT_SIZE] = value.toString() }
        }

    var previousRestartsCurrentSong: Boolean
        get() = cache[Keys.PREVIOUS_RESTARTS] ?: true
        set(value) = runBlocking {
            store.edit { it[Keys.PREVIOUS_RESTARTS] = value }
        }

    fun clearAccount() {
        cookie = ""
    }

    val cookieChanges: Flow<String> = store.data.map { it[Keys.COOKIE] ?: "" }
}
