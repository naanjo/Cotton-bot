package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "eye_assistant_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val USER_TITLE = stringPreferencesKey("user_title")
        val CONTINUOUS_MIC_STANDBY = booleanPreferencesKey("continuous_mic_standby")
        val SPEECH_FORMALITY = stringPreferencesKey("speech_formality")
        val PERSONALITY = stringPreferencesKey("personality")
        val EYE_COLOR = stringPreferencesKey("eye_color")
        val EYE_SIZE_SCALE = floatPreferencesKey("eye_size_scale")
        val EYE_SPACING_SCALE = floatPreferencesKey("eye_spacing_scale")
        val EYE_STYLE = stringPreferencesKey("eye_style")
        val EXPRESSION_INTENSITY = stringPreferencesKey("expression_intensity")
        val IDLE_LIVENESS = stringPreferencesKey("idle_liveness")
        val EYE_CONTACT_LEVEL = stringPreferencesKey("eye_contact_level")
        val SOUND_EFFECTS_ENABLED = booleanPreferencesKey("sound_effects_enabled")
        val SOUND_TONE = stringPreferencesKey("sound_tone")
        val SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val TIMER_TICK_ENABLED = booleanPreferencesKey("timer_tick_enabled")
        val TIMER_TICK_VOLUME = floatPreferencesKey("timer_tick_volume")
        val WEATHER_AUTO_LOCATION = booleanPreferencesKey("weather_auto_location")
        val WEATHER_MANUAL_CITY = stringPreferencesKey("weather_manual_city")
        val WEATHER_MANUAL_LAT = doublePreferencesKey("weather_manual_lat")
        val WEATHER_MANUAL_LON = doublePreferencesKey("weather_manual_lon")
        val DEFAULT_CALENDAR_ID = longPreferencesKey("default_calendar_id")
        val DEFAULT_CALENDAR_NAME = stringPreferencesKey("default_calendar_name")
    }

    val settingsFlow: Flow<AssistantSettings> = context.settingsDataStore.data.map { prefs ->
        readSettings(prefs)
    }

    suspend fun updateSettings(transform: (AssistantSettings) -> AssistantSettings) {
        context.settingsDataStore.edit { prefs ->
            val updated = transform(readSettings(prefs))
            prefs[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
            prefs[Keys.ASSISTANT_NAME] = updated.assistantName.ifBlank { "coten" }
            prefs[Keys.WAKE_WORD] = updated.wakeWord.ifBlank { "코튼아" }
            prefs[Keys.USER_TITLE] = updated.userTitle.ifBlank { "주인님" }
            prefs[Keys.CONTINUOUS_MIC_STANDBY] = updated.continuousMicStandby
            prefs[Keys.SPEECH_FORMALITY] = updated.speechFormality.name
            prefs[Keys.PERSONALITY] = updated.personality.name
            prefs[Keys.EYE_COLOR] = updated.eyeColorPreset.name
            prefs[Keys.EYE_SIZE_SCALE] = updated.eyeSizeScale.coerceIn(0.70f, 1.45f)
            prefs[Keys.EYE_SPACING_SCALE] = updated.eyeSpacingScale.coerceIn(0.75f, 1.50f)
            prefs[Keys.EYE_STYLE] = updated.eyeStyle.name
            prefs[Keys.EXPRESSION_INTENSITY] = updated.expressionIntensity.name
            prefs[Keys.IDLE_LIVENESS] = updated.idleLiveness.name
            prefs[Keys.EYE_CONTACT_LEVEL] = updated.eyeContactLevel.name
            prefs[Keys.SOUND_EFFECTS_ENABLED] = updated.soundEffectsEnabled
            prefs[Keys.SOUND_TONE] = updated.soundTone.name
            prefs[Keys.SOUND_VOLUME] = updated.soundVolume.coerceIn(0f, 1f)
            prefs[Keys.TIMER_TICK_ENABLED] = updated.timerTickEnabled
            prefs[Keys.TIMER_TICK_VOLUME] = updated.timerTickVolume.coerceIn(0f, 1f)
            prefs[Keys.WEATHER_AUTO_LOCATION] = updated.weatherUseAutoLocation
            prefs[Keys.WEATHER_MANUAL_CITY] = updated.weatherManualCity
            prefs[Keys.WEATHER_MANUAL_LAT] = updated.weatherManualLat
            prefs[Keys.WEATHER_MANUAL_LON] = updated.weatherManualLon
            prefs[Keys.DEFAULT_CALENDAR_ID] = updated.defaultCalendarId
            prefs[Keys.DEFAULT_CALENDAR_NAME] = updated.defaultCalendarName
        }
    }

    private fun readSettings(prefs: Preferences): AssistantSettings {
        return AssistantSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            assistantName = prefs[Keys.ASSISTANT_NAME] ?: "coten",
            wakeWord = prefs[Keys.WAKE_WORD] ?: "코튼아",
            userTitle = prefs[Keys.USER_TITLE] ?: "주인님",
            continuousMicStandby = prefs[Keys.CONTINUOUS_MIC_STANDBY] ?: false,
            speechFormality = enumValueOrDefault(prefs[Keys.SPEECH_FORMALITY], SpeechFormality.POLITE),
            personality = enumValueOrDefault(prefs[Keys.PERSONALITY], AssistantPersonality.FRIENDLY),
            eyeColorPreset = enumValueOrDefault(prefs[Keys.EYE_COLOR], EyeColorPreset.SAFE_WHITE),
            eyeSizeScale = prefs[Keys.EYE_SIZE_SCALE] ?: 1.0f,
            eyeSpacingScale = prefs[Keys.EYE_SPACING_SCALE] ?: 1.0f,
            eyeStyle = enumValueOrDefault(prefs[Keys.EYE_STYLE], EyeStyle.DOT),
            expressionIntensity = enumValueOrDefault(prefs[Keys.EXPRESSION_INTENSITY], ExpressionIntensityLevel.NORMAL),
            idleLiveness = enumValueOrDefault(prefs[Keys.IDLE_LIVENESS], IdleLivenessLevel.NORMAL),
            eyeContactLevel = enumValueOrDefault(prefs[Keys.EYE_CONTACT_LEVEL], EyeContactLevel.NORMAL),
            soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS_ENABLED] ?: true,
            soundTone = enumValueOrDefault(prefs[Keys.SOUND_TONE], SoundTone.NORMAL),
            soundVolume = prefs[Keys.SOUND_VOLUME] ?: 0.42f,
            timerTickEnabled = prefs[Keys.TIMER_TICK_ENABLED] ?: true,
            timerTickVolume = prefs[Keys.TIMER_TICK_VOLUME] ?: 0.35f,
            weatherUseAutoLocation = prefs[Keys.WEATHER_AUTO_LOCATION] ?: true,
            weatherManualCity = prefs[Keys.WEATHER_MANUAL_CITY] ?: "서울",
            weatherManualLat = prefs[Keys.WEATHER_MANUAL_LAT] ?: 37.5665,
            weatherManualLon = prefs[Keys.WEATHER_MANUAL_LON] ?: 126.9780,
            defaultCalendarId = prefs[Keys.DEFAULT_CALENDAR_ID] ?: -1L,
            defaultCalendarName = prefs[Keys.DEFAULT_CALENDAR_NAME] ?: "기본 캘린더"
        )
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return enumValues<T>().firstOrNull { it.name == raw } ?: default
    }
}
