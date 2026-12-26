package com.teacher.app.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.teacher.app.data.model.Language
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "teacher_settings")

/** Preferences locales : langue active, rythme d'apprentissage, synthese vocale. */
class Settings(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val NEW_PER_DAY = intPreferencesKey("new_per_day")
        val SESSION_SIZE = intPreferencesKey("session_size")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val TTS_AUTO = booleanPreferencesKey("tts_auto")
        val SHOW_PRONUNCIATION = booleanPreferencesKey("show_pron")
    }

    val language: Flow<Language?> = context.dataStore.data.map { prefs ->
        prefs[Keys.LANGUAGE]?.let { code -> Language.entries.firstOrNull { it.code == code } }
    }

    val newPerDay: Flow<Int> = context.dataStore.data.map { it[Keys.NEW_PER_DAY] ?: 10 }

    val sessionSize: Flow<Int> = context.dataStore.data.map { it[Keys.SESSION_SIZE] ?: 20 }

    val ttsEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.TTS_ENABLED] ?: true }

    val ttsAuto: Flow<Boolean> = context.dataStore.data.map { it[Keys.TTS_AUTO] ?: false }

    val showPronunciation: Flow<Boolean> =
        context.dataStore.data.map { it[Keys.SHOW_PRONUNCIATION] ?: true }

    suspend fun setLanguage(language: Language) = edit { it[Keys.LANGUAGE] = language.code }

    suspend fun setNewPerDay(value: Int) = edit { it[Keys.NEW_PER_DAY] = value.coerceIn(0, 50) }

    suspend fun setSessionSize(value: Int) = edit { it[Keys.SESSION_SIZE] = value.coerceIn(5, 100) }

    suspend fun setTtsEnabled(value: Boolean) = edit { it[Keys.TTS_ENABLED] = value }

    suspend fun setTtsAuto(value: Boolean) = edit { it[Keys.TTS_AUTO] = value }

    suspend fun setShowPronunciation(value: Boolean) = edit { it[Keys.SHOW_PRONUNCIATION] = value }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }
}
