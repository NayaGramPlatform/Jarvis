package org.nayagram.mirahai.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages user settings and stores the Gemini API key exclusively in EncryptedSharedPreferences.
 */
enum class AssistantPersona(val displayName: String, val voiceName: String, val roleLabel: String, val style: String) {
    JARIF("MAYA AI", "Aoede", "FEMALE ASSISTANT", "Be friendly, perceptive and naturally expressive. Speak with a warm, confident feminine voice; explain clearly, listen carefully and stay practical."),
    AZIR("AZIR AI", "Fenrir", "MALE ASSISTANT", "Be a confident, thoughtful male assistant. Stay energetic, proactive and concise; explain clearly and act responsibly without exaggeration."),
    MIRAH("MIRAH AI", "Kore", "FEMALE ASSISTANT", "Be a warm, intelligent female assistant. Speak naturally and thoughtfully; keep responses clear, balanced and reassuring.");

    companion object {
        fun fromId(id: String?): AssistantPersona =
            values().firstOrNull { it.name.equals(id, ignoreCase = true) } ?: MIRAH
    }
}

class JarvisPreferences(context: Context) {

    private val appContext = context.applicationContext

    private val securePrefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            SECURE_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)

    private val _maskedApiKeyFlow = MutableStateFlow(computeMaskedKey())
    val maskedApiKeyFlow: StateFlow<String> = _maskedApiKeyFlow.asStateFlow()

    private val _hasApiKeyFlow = MutableStateFlow(!getApiKey().isNullOrBlank())
    val hasApiKeyFlow: StateFlow<Boolean> = _hasApiKeyFlow.asStateFlow()

    private val _personaFlow = MutableStateFlow(getPersona())
    val personaFlow: StateFlow<AssistantPersona> = _personaFlow.asStateFlow()

    private val _voiceFlow = MutableStateFlow(getVoice())
    val voiceFlow: StateFlow<String> = _voiceFlow.asStateFlow()

    private val _wakeWordEnabledFlow = MutableStateFlow(isWakeWordEnabled())
    val wakeWordEnabledFlow: StateFlow<Boolean> = _wakeWordEnabledFlow.asStateFlow()

    private val _isDarkThemeFlow = MutableStateFlow(isDarkTheme())
    val isDarkThemeFlow: StateFlow<Boolean> = _isDarkThemeFlow.asStateFlow()

    private val _sceneThemeFlow = MutableStateFlow(getSceneTheme())
    val sceneThemeFlow: StateFlow<MirahSceneTheme> = _sceneThemeFlow.asStateFlow()

    private val _userNameFlow = MutableStateFlow(getUserName())
    val userNameFlow: StateFlow<String> = _userNameFlow.asStateFlow()

    private val _languageFlow = MutableStateFlow(getLanguage())
    val languageFlow: StateFlow<String> = _languageFlow.asStateFlow()

    private val _useFirebaseLiveVoiceFlow = MutableStateFlow(useFirebaseLiveVoice())
    val useFirebaseLiveVoiceFlow: StateFlow<Boolean> = _useFirebaseLiveVoiceFlow.asStateFlow()

    private val _confirmRoutineActionsFlow = MutableStateFlow(isConfirmRoutineActionsEnabled())
    val confirmRoutineActionsFlow: StateFlow<Boolean> = _confirmRoutineActionsFlow.asStateFlow()

    fun getApiKey(): String? = securePrefs.getString(KEY_API_KEY, null)?.trim()?.ifBlank { null }

    fun setApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) {
            clearApiKey()
            return
        }
        securePrefs.edit().putString(KEY_API_KEY, cleaned).apply()
        refreshKeyFlows()
    }

    fun clearApiKey() {
        securePrefs.edit().remove(KEY_API_KEY).apply()
        refreshKeyFlows()
    }

    fun getPersona(): AssistantPersona =
        AssistantPersona.fromId(prefs.getString(KEY_PERSONA, AssistantPersona.MIRAH.name))

    fun setPersona(persona: AssistantPersona) {
        prefs.edit().putString(KEY_PERSONA, persona.name).apply()
        _personaFlow.value = persona
        setVoice(persona.voiceName)
    }

    fun getVoice(): String {
        val saved = prefs.getString(KEY_VOICE, JarvisConstants.DEFAULT_VOICE)
        return if (saved != null && saved in JarvisConstants.ALL_VOICES) {
            saved
        } else {
            JarvisConstants.DEFAULT_VOICE
        }
    }

    fun setVoice(voiceName: String) {
        if (voiceName !in JarvisConstants.ALL_VOICES) return
        prefs.edit().putString(KEY_VOICE, voiceName).apply()
        _voiceFlow.value = voiceName
    }

    fun isWakeWordEnabled(): Boolean = prefs.getBoolean(KEY_WAKE_WORD, true)

    fun setWakeWordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WAKE_WORD, enabled).apply()
        _wakeWordEnabledFlow.value = enabled
    }

    fun isDarkTheme(): Boolean = prefs.getBoolean(KEY_DARK_THEME, true)

    fun setDarkTheme(isDark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, isDark).apply()
        _isDarkThemeFlow.value = isDark
    }

    fun getSceneTheme(): MirahSceneTheme =
        MirahSceneTheme.fromId(prefs.getString(KEY_SCENE_THEME, MirahSceneTheme.DEFAULT.id))

    fun setSceneTheme(theme: MirahSceneTheme) {
        prefs.edit().putString(KEY_SCENE_THEME, theme.id).apply()
        _sceneThemeFlow.value = theme
    }

    fun getUserName(): String =
        MemoryPolicy.sanitizeUserName(prefs.getString(KEY_USER_NAME, ""))

    fun setUserName(rawName: String) {
        val cleaned = MemoryPolicy.sanitizeUserName(rawName)
        prefs.edit().putString(KEY_USER_NAME, cleaned).apply()
        _userNameFlow.value = cleaned
    }

    fun getLanguage(): String =
        MemoryPolicy.normalizeLanguage(prefs.getString(KEY_LANGUAGE, "auto"))

    fun setLanguage(rawLanguage: String) {
        val normalized = MemoryPolicy.normalizeLanguage(rawLanguage)
        prefs.edit().putString(KEY_LANGUAGE, normalized).apply()
        _languageFlow.value = normalized
    }

    fun useFirebaseLiveVoice(): Boolean =
        prefs.getBoolean(
            KEY_USE_FIREBASE_LIVE_VOICE,
            org.nayagram.mirahai.live.LiveTransportConfig.DEFAULT_USE_FIREBASE_LIVE
        )

    fun setUseFirebaseLiveVoice(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_FIREBASE_LIVE_VOICE, enabled).apply()
        _useFirebaseLiveVoiceFlow.value = enabled
    }

    fun isLiveVoiceConfigured(): Boolean =
        org.nayagram.mirahai.live.LiveTransportConfig.isVoiceReady(
            useFirebaseLive = useFirebaseLiveVoice(),
            apiKey = getApiKey()
        )

    fun isConfirmRoutineActionsEnabled(): Boolean = prefs.getBoolean(KEY_CONFIRM_ROUTINE_ACTIONS, false)

    fun setConfirmRoutineActionsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONFIRM_ROUTINE_ACTIONS, enabled).apply()
        _confirmRoutineActionsFlow.value = enabled
    }

    fun hasShownBatteryPrompt(): Boolean = prefs.getBoolean(KEY_BATTERY_PROMPT_SHOWN, false)

    fun markBatteryPromptShown() {
        prefs.edit().putBoolean(KEY_BATTERY_PROMPT_SHOWN, true).apply()
    }

    private fun refreshKeyFlows() {
        _maskedApiKeyFlow.value = computeMaskedKey()
        _hasApiKeyFlow.value = !getApiKey().isNullOrBlank()
    }

    private fun computeMaskedKey(): String {
        val key = getApiKey() ?: return "not set"
        return if (key.length <= 4) {
            "........"
        } else {
            "........" + key.takeLast(4)
        }
    }

    companion object {
        private const val SECURE_PREFS_NAME = "jarvis_secure_prefs"
        private const val SETTINGS_PREFS_NAME = "jarvis_settings"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_VOICE = "selected_voice"
        private const val KEY_PERSONA = "selected_assistant_persona"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_SCENE_THEME = "selected_scene_theme"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_USE_FIREBASE_LIVE_VOICE = "use_firebase_live_voice"
        private const val KEY_CONFIRM_ROUTINE_ACTIONS = "confirm_routine_actions"
        private const val KEY_BATTERY_PROMPT_SHOWN = "battery_prompt_shown"
    }
}
