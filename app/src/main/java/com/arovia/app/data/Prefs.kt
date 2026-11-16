package com.arovia.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class UserPrefs(
    val onboarded: Boolean = false,

    // profile
    val name: String = "",
    val dobEpochDay: Long? = null,
    val gender: String = "",
    val heightCm: Float? = null,
    val weightKg: Float? = null,
    val imperial: Boolean = false,
    val country: String = "India",
    val language: String = "English",
    val emergencyName: String = "",
    val emergencyPhone: String = "",

    // health preferences
    val goals: List<String> = emptyList(),
    val diet: String = "",
    val allergies: List<String> = emptyList(),
    val conditions: String = "",
    val currentMeds: String = "",
    val reminderMorning: String = "08:00",
    val reminderAfternoon: String = "14:00",
    val reminderNight: String = "21:00",
    val stepGoal: Int = 8000,
    val sleepGoalMin: Int = 450,
    val calorieGoal: Int = 2000,
    val proteinGoal: Int = 60,
    val carbGoal: Int = 250,
    val fatGoal: Int = 65,
    val waterGoalMl: Int = 2500,
    val activeKcalGoal: Int = 400,

    // appearance
    val theme: String = "dark",         // dark | light | system
    val simpleMode: Boolean = false,
    val textSize: String = "Normal",     // Normal | Large | Extra large
    val haptics: Boolean = true,

    // AI
    val geminiKey: String = "",            // legacy field; kept so old installs keep working
    val geminiModel: String = "auto",      // "auto" or a model name for the selected provider
    val aiProvider: String = "gemini",     // gemini | groq | openrouter | mistral | cerebras | custom
    val apiKeys: Map<String, String> = emptyMap(),
    val customBaseUrl: String = "",        // for the "custom" provider: any OpenAI-compatible endpoint
    val customModel: String = "",
    val voiceReplies: Boolean = false,
    val aiShareProfile: Boolean = true,
    val aiShareMeds: Boolean = true,
    val aiShareFood: Boolean = true,
    val aiShareHealth: Boolean = true,
    val aiUseHistory: Boolean = true,

    // health data
    val healthReadingEnabled: Boolean = true,
    val demoMode: Boolean = false,

    // notifications
    val quietEnabled: Boolean = true,
    val quietStart: String = "22:00",
    val quietEnd: String = "07:00",
    val hydrationReminders: Boolean = false,
    val activityReminder: Boolean = false,
    val sleepReminder: Boolean = false,
    val bedtime: String = "22:30",
    val showMedNamesInNotifications: Boolean = false,

    // caregiver (only used with explicit consent)
    val caregiverName: String = "",
    val caregiverPhone: String = "",
    val caregiverConsent: Boolean = false,
) {
    fun keyFor(provider: String): String =
        apiKeys[provider]?.trim().orEmpty().ifBlank { if (provider == "gemini") geminiKey.trim() else "" }

    /** Key of the currently selected provider (blank if none has been added). */
    val effectiveKey: String get() = keyFor(aiProvider)
}

/** Tiny local store. App data never leaves the phone except for the Gemini calls the user triggers. */
class PrefsRepo private constructor(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("arovia_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _flow = MutableStateFlow(load())
    val flow: StateFlow<UserPrefs> = _flow
    val current: UserPrefs get() = _flow.value

    private fun load(): UserPrefs = runCatching {
        json.decodeFromString<UserPrefs>(sp.getString("json", null) ?: "")
    }.getOrDefault(UserPrefs())

    @Synchronized
    fun update(block: (UserPrefs) -> UserPrefs) {
        val next = block(_flow.value)
        sp.edit().putString("json", json.encodeToString(next)).apply()
        _flow.value = next
    }

    @Synchronized
    fun reset() {
        sp.edit().clear().apply()
        _flow.value = UserPrefs()
    }

    companion object {
        @Volatile private var inst: PrefsRepo? = null
        fun get(ctx: Context): PrefsRepo = inst ?: synchronized(this) {
            inst ?: PrefsRepo(ctx).also { inst = it }
        }
    }
}
