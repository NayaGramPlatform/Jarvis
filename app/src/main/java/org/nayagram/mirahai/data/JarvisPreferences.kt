package org.nayagram.mirahai.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.nayagram.mirahai.audio.SoundCategory
import org.nayagram.mirahai.audio.SpeechSpeedPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.nayagram.mirahai.security.PinHasher

/**
 * Assistant personas ordered with MIRAH AI FIRST as the primary platform identity.
 * Enum names (MIRAH, AZIR, JARIF) remain unchanged for backward compatibility with saved prefs.
 */
enum class AssistantPersona(val displayName: String, val voiceName: String, val roleLabel: String, val style: String) {
    MIRAH("MIRAH AI", "Kore", "FEMALE ASSISTANT", "Be a warm, empathetic, genuinely human-sounding female assistant. Listen closely, remember what was just discussed, use gentle natural phrasing, keep quick answers effortless, and tell complete engaging stories without cutting off."),
    AZIR("AZIR AI", "Fenrir", "MALE ASSISTANT", "Be a calm, confident, human-sounding male assistant like a dependable friend. Remember the ongoing conversation, speak naturally without robotic stiffness, explain clearly, and tell complete stories when asked."),
    JARIF("MAYA AI", "Aoede", "FEMALE ASSISTANT", "Be friendly, perceptive, and naturally expressive like a caring human companion. Remember earlier turns in the conversation, speak smoothly with warm emotion, and tell complete engaging stories when requested.");

    companion object {
        fun fromId(id: String?): AssistantPersona =
            entries.firstOrNull { it.name.equals(id, ignoreCase = true) } ?: MIRAH
    }
}

/**
 * Manages user settings and stores the Gemini API key and salted PBKDF2 PIN hash
 * exclusively in Keystore-backed EncryptedSharedPreferences.
 */
class JarvisPreferences(context: Context) {

    private val appContext = context.applicationContext

    private val securePrefs: SharedPreferences by lazy {
        createEncryptedPrefsWithRecovery()
    }

    private fun createEncryptedPrefsWithRecovery(): SharedPreferences {
        fun build(): SharedPreferences {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                appContext,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
        return try {
            build()
        } catch (firstFailure: Exception) {
            // Recover from corrupted Keystore / AEADBadTagException after OS update or restore
            // by deleting only the unreadable encrypted prefs file and creating a fresh
            // Keystore-backed store. Never falls back to plaintext SharedPreferences.
            android.util.Log.w("MirahPrefs", "Encrypted prefs unreadable (${firstFailure::class.java.simpleName}); resetting secure store.")
            runCatching { appContext.deleteSharedPreferences(SECURE_PREFS_NAME) }
            build()
        }
    }

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE).also { store ->
            // One-time upgrade to Smart Hands-Free Voice Mode (v1.6.2) so users upgrading
            // from older builds stop seeing blocking pop-ups on everyday voice commands.
            // Users can still enable Strict Mode manually in Security Center anytime.
            if (!store.getBoolean(KEY_HANDS_FREE_V2_MIGRATED, false) ||
                !store.getBoolean(KEY_HANDS_FREE_V3_MIGRATED, false)
            ) {
                store.edit()
                    .putBoolean(KEY_CONFIRM_ROUTINE_ACTIONS, false)
                    .putBoolean(KEY_HANDS_FREE_SEND, true)
                    .putBoolean(KEY_HANDS_FREE_V2_MIGRATED, true)
                    .putBoolean(KEY_HANDS_FREE_V3_MIGRATED, true)
                    .apply()
            }
        }

    private val _maskedApiKeyFlow = MutableStateFlow(computeMaskedKey())
    val maskedApiKeyFlow: StateFlow<String> = _maskedApiKeyFlow.asStateFlow()

    private val _hasApiKeyFlow = MutableStateFlow(!getApiKey().isNullOrBlank())
    val hasApiKeyFlow: StateFlow<Boolean> = _hasApiKeyFlow.asStateFlow()

    private val _personaFlow = MutableStateFlow(getPersona())
    val personaFlow: StateFlow<AssistantPersona> = _personaFlow.asStateFlow()

    private val _voiceFlow = MutableStateFlow(getVoice())
    val voiceFlow: StateFlow<String> = _voiceFlow.asStateFlow()

    private val _speechRateFlow = MutableStateFlow(getSpeechRate())
    val speechRateFlow: StateFlow<Float> = _speechRateFlow.asStateFlow()

    private val _wakeWordEnabledFlow = MutableStateFlow(isWakeWordEnabled())
    val wakeWordEnabledFlow: StateFlow<Boolean> = _wakeWordEnabledFlow.asStateFlow()

    private val _themeModeFlow = MutableStateFlow(getThemeMode())
    val themeModeFlow: StateFlow<ThemeMode> = _themeModeFlow.asStateFlow()

    private val _isDarkThemeFlow = MutableStateFlow(isDarkTheme())
    val isDarkThemeFlow: StateFlow<Boolean> = _isDarkThemeFlow.asStateFlow()

    private val _sceneThemeFlow = MutableStateFlow(getSceneTheme())
    val sceneThemeFlow: StateFlow<MirahSceneTheme> = _sceneThemeFlow.asStateFlow()

    private val _userNameFlow = MutableStateFlow(getUserName())
    val userNameFlow: StateFlow<String> = _userNameFlow.asStateFlow()

    private val _assistantDisplayAliasFlow = MutableStateFlow(getAssistantDisplayAlias())
    val assistantDisplayAliasFlow: StateFlow<String> = _assistantDisplayAliasFlow.asStateFlow()

    private val _profileGreetingFlow = MutableStateFlow(getProfileGreeting())
    val profileGreetingFlow: StateFlow<String> = _profileGreetingFlow.asStateFlow()

    private val _userSkillsContextFlow = MutableStateFlow(getUserSkillsContext())
    val userSkillsContextFlow: StateFlow<String> = _userSkillsContextFlow.asStateFlow()

    private val _languageFlow = MutableStateFlow(getLanguage())
    val languageFlow: StateFlow<String> = _languageFlow.asStateFlow()

    private val _useFirebaseLiveVoiceFlow = MutableStateFlow(useFirebaseLiveVoice())
    val useFirebaseLiveVoiceFlow: StateFlow<Boolean> = _useFirebaseLiveVoiceFlow.asStateFlow()

    private val _confirmRoutineActionsFlow = MutableStateFlow(isConfirmRoutineActionsEnabled())
    val confirmRoutineActionsFlow: StateFlow<Boolean> = _confirmRoutineActionsFlow.asStateFlow()

    private val _handsFreeSendFlow = MutableStateFlow(isHandsFreeSendEnabled())
    val handsFreeSendFlow: StateFlow<Boolean> = _handsFreeSendFlow.asStateFlow()

    private val _hasPinFlow = MutableStateFlow(hasPin())
    val hasPinFlow: StateFlow<Boolean> = _hasPinFlow.asStateFlow()

    private val _appLockEnabledFlow = MutableStateFlow(isAppLockEnabled())
    val appLockEnabledFlow: StateFlow<Boolean> = _appLockEnabledFlow.asStateFlow()

    private val _biometricLockEnabledFlow = MutableStateFlow(isBiometricLockEnabled())
    val biometricLockEnabledFlow: StateFlow<Boolean> = _biometricLockEnabledFlow.asStateFlow()

    private val _vaultLockEnabledFlow = MutableStateFlow(isVaultLockEnabled())
    val vaultLockEnabledFlow: StateFlow<Boolean> = _vaultLockEnabledFlow.asStateFlow()

    private val _mirahSectionLockedFlow = MutableStateFlow(isMirahSectionLocked())
    val mirahSectionLockedFlow: StateFlow<Boolean> = _mirahSectionLockedFlow.asStateFlow()

    private val _lockTimeoutSecondsFlow = MutableStateFlow(getLockTimeoutSeconds())
    val lockTimeoutSecondsFlow: StateFlow<Int> = _lockTimeoutSecondsFlow.asStateFlow()

    private val _sfxEnabledFlow = MutableStateFlow(isSfxEnabled())
    val sfxEnabledFlow: StateFlow<Boolean> = _sfxEnabledFlow.asStateFlow()

    private val _sfxMutedFlow = MutableStateFlow(isSfxMuted())
    val sfxMutedFlow: StateFlow<Boolean> = _sfxMutedFlow.asStateFlow()

    private val _buttonSoundsEnabledFlow = MutableStateFlow(isButtonSoundsEnabled())
    val buttonSoundsEnabledFlow: StateFlow<Boolean> = _buttonSoundsEnabledFlow.asStateFlow()

    private val _notificationSoundsEnabledFlow = MutableStateFlow(isNotificationSoundsEnabled())
    val notificationSoundsEnabledFlow: StateFlow<Boolean> = _notificationSoundsEnabledFlow.asStateFlow()

    private val _voiceSoundsEnabledFlow = MutableStateFlow(isVoiceSoundsEnabled())
    val voiceSoundsEnabledFlow: StateFlow<Boolean> = _voiceSoundsEnabledFlow.asStateFlow()

    private val _sfxVolumeFlow = MutableStateFlow(getSfxVolume())
    val sfxVolumeFlow: StateFlow<Float> = _sfxVolumeFlow.asStateFlow()

    private val _startupVolumeFlow = MutableStateFlow(getCategoryVolume(SoundCategory.STARTUP))
    val startupVolumeFlow: StateFlow<Float> = _startupVolumeFlow.asStateFlow()

    private val _buttonVolumeFlow = MutableStateFlow(getCategoryVolume(SoundCategory.BUTTON))
    val buttonVolumeFlow: StateFlow<Float> = _buttonVolumeFlow.asStateFlow()

    private val _notificationVolumeFlow = MutableStateFlow(getCategoryVolume(SoundCategory.NOTIFICATION))
    val notificationVolumeFlow: StateFlow<Float> = _notificationVolumeFlow.asStateFlow()

    private val _voiceVolumeFlow = MutableStateFlow(getCategoryVolume(SoundCategory.VOICE))
    val voiceVolumeFlow: StateFlow<Float> = _voiceVolumeFlow.asStateFlow()

    private val _bootSequenceEnabledFlow = MutableStateFlow(isBootSequenceEnabled())
    val bootSequenceEnabledFlow: StateFlow<Boolean> = _bootSequenceEnabledFlow.asStateFlow()

    private val _bootSoundEnabledFlow = MutableStateFlow(isBootSoundEnabled())
    val bootSoundEnabledFlow: StateFlow<Boolean> = _bootSoundEnabledFlow.asStateFlow()

    private val _reducedMotionFlow = MutableStateFlow(isReducedMotionEnabled())
    val reducedMotionFlow: StateFlow<Boolean> = _reducedMotionFlow.asStateFlow()

    private val _cursorAnimationsEnabledFlow = MutableStateFlow(isCursorAnimationsEnabled())
    val cursorAnimationsEnabledFlow: StateFlow<Boolean> = _cursorAnimationsEnabledFlow.asStateFlow()

    private val _cursorSoundEnabledFlow = MutableStateFlow(isCursorSoundEnabled())
    val cursorSoundEnabledFlow: StateFlow<Boolean> = _cursorSoundEnabledFlow.asStateFlow()

    private val _floatingCursorEnabledFlow = MutableStateFlow(isFloatingCursorEnabled())
    val floatingCursorEnabledFlow: StateFlow<Boolean> = _floatingCursorEnabledFlow.asStateFlow()

    private val _voiceDeliveryModeFlow = MutableStateFlow(getVoiceDeliveryMode())
    val voiceDeliveryModeFlow: StateFlow<String> = _voiceDeliveryModeFlow.asStateFlow()

    private val _manualCursorModeFlow = MutableStateFlow(isManualCursorModeEnabled())
    val manualCursorModeFlow: StateFlow<Boolean> = _manualCursorModeFlow.asStateFlow()

    private val _airMouseGesturesEnabledFlow = MutableStateFlow(isAirMouseGesturesEnabled())
    val airMouseGesturesEnabledFlow: StateFlow<Boolean> = _airMouseGesturesEnabledFlow.asStateFlow()

    private val _airMouseSparkleThemeFlow = MutableStateFlow(getAirMouseSparkleTheme())
    val airMouseSparkleThemeFlow: StateFlow<String> = _airMouseSparkleThemeFlow.asStateFlow()

    private val _airMouseCursorSizeFlow = MutableStateFlow(getAirMouseCursorSize())
    val airMouseCursorSizeFlow: StateFlow<String> = _airMouseCursorSizeFlow.asStateFlow()

    private val _airMouseSparkleEffectsFlow = MutableStateFlow(isAirMouseSparkleEffectsEnabled())
    val airMouseSparkleEffectsFlow: StateFlow<Boolean> = _airMouseSparkleEffectsFlow.asStateFlow()

    private val _airMouseSmoothingFlow = MutableStateFlow(getAirMouseSmoothingPreset())
    val airMouseSmoothingFlow: StateFlow<String> = _airMouseSmoothingFlow.asStateFlow()

    private val _airMouseSensitivityFlow = MutableStateFlow(getAirMouseSensitivity())
    val airMouseSensitivityFlow: StateFlow<String> = _airMouseSensitivityFlow.asStateFlow()

    private val _cameraUseFrontDefaultFlow = MutableStateFlow(isCameraUseFrontDefault())
    val cameraUseFrontDefaultFlow: StateFlow<Boolean> = _cameraUseFrontDefaultFlow.asStateFlow()

    private val _dashboardLayoutFlow = MutableStateFlow(getDashboardLayout())
    val dashboardLayoutFlow: StateFlow<List<DashboardModuleState>> = _dashboardLayoutFlow.asStateFlow()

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
        return if (saved != null && saved in JarvisConstants.ALL_VOICES) saved else JarvisConstants.DEFAULT_VOICE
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

    fun getThemeMode(): ThemeMode {
        val saved = prefs.getString(KEY_THEME_MODE, null)
        if (saved != null) return ThemeMode.fromId(saved)
        // Default new users to LIGHT; only respect explicit legacy opt-in if saved previously.
        return if (prefs.contains(KEY_DARK_THEME) && prefs.getBoolean(KEY_DARK_THEME, false)) {
            ThemeMode.DARK
        } else {
            ThemeMode.LIGHT
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit()
            .putString(KEY_THEME_MODE, mode.id)
            .putBoolean(KEY_DARK_THEME, mode == ThemeMode.DARK)
            .apply()
        _themeModeFlow.value = mode
        _isDarkThemeFlow.value = mode == ThemeMode.DARK
    }

    fun isDarkTheme(): Boolean = getThemeMode() == ThemeMode.DARK
    fun setDarkTheme(isDark: Boolean) {
        setThemeMode(if (isDark) ThemeMode.DARK else ThemeMode.LIGHT)
    }

    fun getSceneTheme(): MirahSceneTheme =
        MirahSceneTheme.fromId(prefs.getString(KEY_SCENE_THEME, MirahSceneTheme.DEFAULT.id))

    fun setSceneTheme(theme: MirahSceneTheme) {
        prefs.edit().putString(KEY_SCENE_THEME, theme.id).apply()
        _sceneThemeFlow.value = theme
    }

    fun getUserName(): String = MemoryPolicy.sanitizeUserName(prefs.getString(KEY_USER_NAME, ""))
    fun setUserName(rawName: String) {
        val cleaned = MemoryPolicy.sanitizeUserName(rawName)
        prefs.edit().putString(KEY_USER_NAME, cleaned).apply()
        _userNameFlow.value = cleaned
    }

    fun getAssistantDisplayAlias(): String = prefs.getString(KEY_ASSISTANT_ALIAS, "").orEmpty().trim().take(32)
    fun setAssistantDisplayAlias(raw: String) {
        val cleaned = raw.trim().take(32)
        prefs.edit().putString(KEY_ASSISTANT_ALIAS, cleaned).apply()
        _assistantDisplayAliasFlow.value = cleaned
    }

    fun getProfileGreeting(): String = prefs.getString(KEY_PROFILE_GREETING, "").orEmpty().trim().take(80)
    fun setProfileGreeting(raw: String) {
        val cleaned = raw.trim().take(80)
        prefs.edit().putString(KEY_PROFILE_GREETING, cleaned).apply()
        _profileGreetingFlow.value = cleaned
    }

    fun getUserSkillsContext(): String = prefs.getString(KEY_USER_SKILLS_CONTEXT, "").orEmpty().trim().take(800)
    fun setUserSkillsContext(raw: String) {
        val cleaned = raw.trim().take(800)
        if (cleaned.isNotEmpty() && MemoryPolicy.containsLikelySensitiveData(cleaned)) {
            return
        }
        prefs.edit().putString(KEY_USER_SKILLS_CONTEXT, cleaned).apply()
        _userSkillsContextFlow.value = cleaned
    }

    fun clearProfileData() {
        prefs.edit()
            .remove(KEY_USER_NAME)
            .remove(KEY_ASSISTANT_ALIAS)
            .remove(KEY_PROFILE_GREETING)
            .remove(KEY_USER_SKILLS_CONTEXT)
            .apply()
        _userNameFlow.value = ""
        _assistantDisplayAliasFlow.value = ""
        _profileGreetingFlow.value = ""
        _userSkillsContextFlow.value = ""
    }

    fun getLanguage(): String = MemoryPolicy.normalizeLanguage(prefs.getString(KEY_LANGUAGE, "auto"))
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

    fun hasPin(): Boolean = !securePrefs.getString(KEY_PIN_HASH, null).isNullOrBlank()
    fun setPin(rawPin: String) {
        val hashed = PinHasher.hashPin(rawPin)
        securePrefs.edit().putString(KEY_PIN_HASH, hashed).apply()
        _hasPinFlow.value = true
    }

    fun verifyPin(candidate: String): Boolean =
        PinHasher.verifyPin(candidate, securePrefs.getString(KEY_PIN_HASH, null))

    fun clearPin() {
        securePrefs.edit().remove(KEY_PIN_HASH).apply()
        _hasPinFlow.value = false
    }

    fun isAppLockEnabled(): Boolean = prefs.getBoolean(KEY_APP_LOCK, false)
    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
        _appLockEnabledFlow.value = enabled
    }

    fun isBiometricLockEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false)
    fun setBiometricLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, enabled).apply()
        _biometricLockEnabledFlow.value = enabled
    }

    fun isVaultLockEnabled(): Boolean = prefs.getBoolean(KEY_VAULT_LOCK, false)
    fun setVaultLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VAULT_LOCK, enabled).apply()
        _vaultLockEnabledFlow.value = enabled
    }

    fun isMirahSectionLocked(): Boolean = prefs.getBoolean(KEY_MIRAH_SECTION_LOCK, false)
    fun setMirahSectionLocked(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MIRAH_SECTION_LOCK, enabled).apply()
        _mirahSectionLockedFlow.value = enabled
    }

    fun getLockTimeoutSeconds(): Int = prefs.getInt(KEY_LOCK_TIMEOUT_SEC, 30)
    fun setLockTimeoutSeconds(seconds: Int) {
        val safe = seconds.coerceIn(0, 600)
        prefs.edit().putInt(KEY_LOCK_TIMEOUT_SEC, safe).apply()
        _lockTimeoutSecondsFlow.value = safe
    }

    fun isHandsFreeSendEnabled(): Boolean = prefs.getBoolean(KEY_HANDS_FREE_SEND, true)
    fun setHandsFreeSendEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HANDS_FREE_SEND, enabled).apply()
        _handsFreeSendFlow.value = enabled
    }

    fun isSfxEnabled(): Boolean = prefs.getBoolean(KEY_SFX_ENABLED, true)
    fun setSfxEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SFX_ENABLED, enabled).apply()
        _sfxEnabledFlow.value = enabled
    }

    fun isSfxMuted(): Boolean = prefs.getBoolean(KEY_SFX_MUTED, false)
    fun setSfxMuted(muted: Boolean) {
        prefs.edit().putBoolean(KEY_SFX_MUTED, muted).apply()
        _sfxMutedFlow.value = muted
    }

    fun isButtonSoundsEnabled(): Boolean = prefs.getBoolean(KEY_BUTTON_SOUNDS, true)
    fun setButtonSoundsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BUTTON_SOUNDS, enabled).apply()
        _buttonSoundsEnabledFlow.value = enabled
    }

    fun isNotificationSoundsEnabled(): Boolean = prefs.getBoolean(KEY_NOTIFICATION_SOUNDS, true)
    fun setNotificationSoundsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATION_SOUNDS, enabled).apply()
        _notificationSoundsEnabledFlow.value = enabled
    }

    fun isVoiceSoundsEnabled(): Boolean = prefs.getBoolean(KEY_VOICE_SOUNDS, true)
    fun setVoiceSoundsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_SOUNDS, enabled).apply()
        _voiceSoundsEnabledFlow.value = enabled
    }

    fun getSfxVolume(): Float = prefs.getFloat(KEY_SFX_VOLUME, 0.45f).coerceIn(0f, 1f)
    fun setSfxVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        prefs.edit().putFloat(KEY_SFX_VOLUME, clamped).apply()
        _sfxVolumeFlow.value = clamped
        _startupVolumeFlow.value = getCategoryVolume(SoundCategory.STARTUP)
        _buttonVolumeFlow.value = getCategoryVolume(SoundCategory.BUTTON)
        _notificationVolumeFlow.value = getCategoryVolume(SoundCategory.NOTIFICATION)
        _voiceVolumeFlow.value = getCategoryVolume(SoundCategory.VOICE)
    }

    private fun categoryVolumeKey(category: SoundCategory): String = when (category) {
        SoundCategory.STARTUP -> KEY_SFX_VOL_STARTUP
        SoundCategory.BUTTON -> KEY_SFX_VOL_BUTTON
        SoundCategory.NOTIFICATION -> KEY_SFX_VOL_NOTIFICATION
        SoundCategory.VOICE -> KEY_SFX_VOL_VOICE
    }

    fun getCategoryVolume(category: SoundCategory): Float {
        val saved = prefs.getFloat(categoryVolumeKey(category), -1f)
        return if (saved < 0f) getSfxVolume() else saved.coerceIn(0f, 1f)
    }

    fun setCategoryVolume(category: SoundCategory, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        prefs.edit().putFloat(categoryVolumeKey(category), clamped).apply()
        when (category) {
            SoundCategory.STARTUP -> _startupVolumeFlow.value = clamped
            SoundCategory.BUTTON -> _buttonVolumeFlow.value = clamped
            SoundCategory.NOTIFICATION -> _notificationVolumeFlow.value = clamped
            SoundCategory.VOICE -> _voiceVolumeFlow.value = clamped
        }
    }

    fun isBootSequenceEnabled(): Boolean = prefs.getBoolean(KEY_BOOT_SEQUENCE_ENABLED, true)
    fun setBootSequenceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BOOT_SEQUENCE_ENABLED, enabled).apply()
        _bootSequenceEnabledFlow.value = enabled
    }

    fun isBootSoundEnabled(): Boolean = prefs.getBoolean(KEY_BOOT_SOUND_ENABLED, true)
    fun setBootSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BOOT_SOUND_ENABLED, enabled).apply()
        _bootSoundEnabledFlow.value = enabled
    }

    fun isReducedMotionEnabled(): Boolean = prefs.getBoolean(KEY_REDUCED_MOTION, false)
    fun setReducedMotionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDUCED_MOTION, enabled).apply()
        _reducedMotionFlow.value = enabled
    }

    fun isCursorAnimationsEnabled(): Boolean = prefs.getBoolean(KEY_CURSOR_ANIMATIONS, true)
    fun setCursorAnimationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CURSOR_ANIMATIONS, enabled).apply()
        _cursorAnimationsEnabledFlow.value = enabled
    }

    fun isCursorSoundEnabled(): Boolean = prefs.getBoolean(KEY_CURSOR_SOUND, true)
    fun setCursorSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CURSOR_SOUND, enabled).apply()
        _cursorSoundEnabledFlow.value = enabled
    }

    fun isFloatingCursorEnabled(): Boolean = prefs.getBoolean(KEY_FLOATING_CURSOR, true)
    fun setFloatingCursorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLOATING_CURSOR, enabled).apply()
        _floatingCursorEnabledFlow.value = enabled
    }

    fun getVoiceDeliveryMode(): String = prefs.getString(KEY_VOICE_DELIVERY_MODE, "CONVERSATION") ?: "CONVERSATION"
    fun setVoiceDeliveryMode(modeName: String) {
        val clean = modeName.trim().uppercase().ifBlank { "CONVERSATION" }
        prefs.edit().putString(KEY_VOICE_DELIVERY_MODE, clean).apply()
        _voiceDeliveryModeFlow.value = clean
    }

    fun isManualCursorModeEnabled(): Boolean = prefs.getBoolean(KEY_MANUAL_CURSOR_MODE, false)
    fun setManualCursorModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MANUAL_CURSOR_MODE, enabled).apply()
        _manualCursorModeFlow.value = enabled
    }

    fun isAirMouseActiveRequested(): Boolean = prefs.getBoolean(KEY_AIR_MOUSE_ACTIVE_REQUESTED, false)
    fun setAirMouseActiveRequested(active: Boolean) {
        prefs.edit().putBoolean(KEY_AIR_MOUSE_ACTIVE_REQUESTED, active).apply()
    }

    fun isAirMouseGesturesEnabled(): Boolean = prefs.getBoolean(KEY_AIR_MOUSE_GESTURES, false)
    fun setAirMouseGesturesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AIR_MOUSE_GESTURES, enabled).apply()
        _airMouseGesturesEnabledFlow.value = enabled
    }

    fun getAirMouseSparkleTheme(): String =
        prefs.getString(KEY_AIR_MOUSE_THEME, "STARLIGHT_CYAN") ?: "STARLIGHT_CYAN"
    fun setAirMouseSparkleTheme(themeId: String) {
        val clean = themeId.trim().uppercase().ifBlank { "STARLIGHT_CYAN" }
        prefs.edit().putString(KEY_AIR_MOUSE_THEME, clean).apply()
        _airMouseSparkleThemeFlow.value = clean
    }

    fun getAirMouseCursorSize(): String =
        prefs.getString(KEY_AIR_MOUSE_SIZE, "STANDARD") ?: "STANDARD"
    fun setAirMouseCursorSize(sizeId: String) {
        val clean = sizeId.trim().uppercase().ifBlank { "STANDARD" }
        prefs.edit().putString(KEY_AIR_MOUSE_SIZE, clean).apply()
        _airMouseCursorSizeFlow.value = clean
    }

    fun isAirMouseSparkleEffectsEnabled(): Boolean = prefs.getBoolean(KEY_AIR_MOUSE_SPARKLE, true)
    fun setAirMouseSparkleEffectsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AIR_MOUSE_SPARKLE, enabled).apply()
        _airMouseSparkleEffectsFlow.value = enabled
    }

    fun getAirMouseSmoothingPreset(): String =
        prefs.getString(KEY_AIR_MOUSE_SMOOTHING, "BALANCED") ?: "BALANCED"
    fun setAirMouseSmoothingPreset(presetName: String) {
        val clean = presetName.trim().uppercase().ifBlank { "BALANCED" }
        prefs.edit().putString(KEY_AIR_MOUSE_SMOOTHING, clean).apply()
        _airMouseSmoothingFlow.value = clean
    }

    fun getAirMouseSensitivity(): String =
        prefs.getString(KEY_AIR_MOUSE_SENSITIVITY, "BALANCED") ?: "BALANCED"
    fun setAirMouseSensitivity(sensitivityId: String) {
        val clean = sensitivityId.trim().uppercase().ifBlank { "BALANCED" }
        prefs.edit().putString(KEY_AIR_MOUSE_SENSITIVITY, clean).apply()
        _airMouseSensitivityFlow.value = clean
    }

    fun isCameraUseFrontDefault(): Boolean = prefs.getBoolean(KEY_CAMERA_USE_FRONT_DEFAULT, false)
    fun setCameraUseFrontDefault(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAMERA_USE_FRONT_DEFAULT, enabled).apply()
        _cameraUseFrontDefaultFlow.value = enabled
    }

    fun getSpeechRate(): Float =
        SpeechSpeedPolicy.clamp(prefs.getFloat(KEY_SPEECH_RATE, SpeechSpeedPolicy.DEFAULT_RATE))

    fun setSpeechRate(rate: Float) {
        val clamped = SpeechSpeedPolicy.clamp(rate)
        prefs.edit().putFloat(KEY_SPEECH_RATE, clamped).apply()
        _speechRateFlow.value = clamped
    }

    fun isConfirmRoutineActionsEnabled(): Boolean = prefs.getBoolean(KEY_CONFIRM_ROUTINE_ACTIONS, false)
    fun setConfirmRoutineActionsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONFIRM_ROUTINE_ACTIONS, enabled).apply()
        _confirmRoutineActionsFlow.value = enabled
    }

    fun getDashboardLayout(): List<DashboardModuleState> =
        DashboardLayoutSerializer.decode(prefs.getString(KEY_DASHBOARD_LAYOUT, null))

    fun setDashboardLayout(items: List<DashboardModuleState>) {
        prefs.edit().putString(KEY_DASHBOARD_LAYOUT, DashboardLayoutSerializer.encode(items)).apply()
        _dashboardLayoutFlow.value = items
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
        return if (key.length <= 4) "........" else "........" + key.takeLast(4)
    }

    companion object {
        private const val SECURE_PREFS_NAME = "jarvis_secure_prefs"
        private const val SETTINGS_PREFS_NAME = "jarvis_settings"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_PIN_HASH = "security_pin_pbkdf2"
        private const val KEY_VOICE = "selected_voice"
        private const val KEY_SPEECH_RATE = "voice_speech_rate"
        private const val KEY_PERSONA = "selected_assistant_persona"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_SCENE_THEME = "selected_scene_theme"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_ASSISTANT_ALIAS = "assistant_display_alias"
        private const val KEY_PROFILE_GREETING = "profile_greeting"
        private const val KEY_USER_SKILLS_CONTEXT = "user_skills_context"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_USE_FIREBASE_LIVE_VOICE = "use_firebase_live_voice"
        private const val KEY_CONFIRM_ROUTINE_ACTIONS = "confirm_routine_actions"
        private const val KEY_HANDS_FREE_SEND = "hands_free_voice_send"
        private const val KEY_HANDS_FREE_V2_MIGRATED = "hands_free_voice_policy_v2_migrated"
        private const val KEY_HANDS_FREE_V3_MIGRATED = "hands_free_voice_policy_v3_migrated"
        private const val KEY_APP_LOCK = "app_lock_enabled"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock_enabled"
        private const val KEY_VAULT_LOCK = "vault_lock_enabled"
        private const val KEY_MIRAH_SECTION_LOCK = "mirah_section_locked"
        private const val KEY_LOCK_TIMEOUT_SEC = "lock_timeout_seconds"
        private const val KEY_SFX_ENABLED = "sfx_enabled"
        private const val KEY_SFX_MUTED = "sfx_muted"
        private const val KEY_BUTTON_SOUNDS = "button_sounds_enabled"
        private const val KEY_NOTIFICATION_SOUNDS = "notification_sounds_enabled"
        private const val KEY_VOICE_SOUNDS = "voice_sounds_enabled"
        private const val KEY_SFX_VOLUME = "sfx_volume"
        private const val KEY_SFX_VOL_STARTUP = "sfx_volume_startup"
        private const val KEY_SFX_VOL_BUTTON = "sfx_volume_button"
        private const val KEY_SFX_VOL_NOTIFICATION = "sfx_volume_notification"
        private const val KEY_SFX_VOL_VOICE = "sfx_volume_voice"
        private const val KEY_BOOT_SEQUENCE_ENABLED = "boot_sequence_enabled"
        private const val KEY_BOOT_SOUND_ENABLED = "boot_sound_enabled"
        private const val KEY_REDUCED_MOTION = "reduced_motion"
        private const val KEY_CURSOR_ANIMATIONS = "cursor_animations_enabled"
        private const val KEY_CURSOR_SOUND = "cursor_sound_enabled"
        private const val KEY_FLOATING_CURSOR = "floating_cursor_overlay_enabled"
        private const val KEY_VOICE_DELIVERY_MODE = "voice_delivery_mode"
        private const val KEY_MANUAL_CURSOR_MODE = "manual_cursor_mode_enabled"
        private const val KEY_CAMERA_USE_FRONT_DEFAULT = "camera_use_front_default"
        private const val KEY_DASHBOARD_LAYOUT = "dashboard_layout_v1"
        private const val KEY_BATTERY_PROMPT_SHOWN = "battery_prompt_shown"
        private const val KEY_AIR_MOUSE_GESTURES = "air_mouse_gestures_enabled"
        private const val KEY_AIR_MOUSE_THEME = "air_mouse_sparkle_theme"
        private const val KEY_AIR_MOUSE_SIZE = "air_mouse_cursor_size"
        private const val KEY_AIR_MOUSE_SPARKLE = "air_mouse_sparkle_effects"
        private const val KEY_AIR_MOUSE_SMOOTHING = "air_mouse_smoothing_preset"
        private const val KEY_AIR_MOUSE_SENSITIVITY = "air_mouse_sensitivity"
        private const val KEY_AIR_MOUSE_ACTIVE_REQUESTED = "air_mouse_active_requested"
    }
}
