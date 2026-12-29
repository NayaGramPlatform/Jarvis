package org.nayagram.mirahai.data

import org.nayagram.mirahai.live.LiveVoiceState

/**
 * Selectable visual character scenes for the Mirah AI Home / Live Voice screen.
 * Kept free of Android framework references so unit tests run directly on the JVM.
 */
enum class MirahSceneTheme(
    val id: String,
    val title: String,
    val subtitle: String,
    val accentHex: Long,
    val secondaryHex: Long,
    val glowHex: Long,
    val isPortraitScene: Boolean = true,
    val indexLabel: String = "01"
) {
    NEON_RING(
        id = "neon_ring",
        title = "Neon Ring",
        subtitle = "Cyan halo & wave studio",
        accentHex = 0xFF22D3EE,
        secondaryHex = 0xFF38BDF8,
        glowHex = 0xFF0EA5E9,
        isPortraitScene = true,
        indexLabel = "01"
    ),
    CITY_NIGHT(
        id = "city_night",
        title = "City Night",
        subtitle = "Skyline & warm lantern",
        accentHex = 0xFF38BDF8,
        secondaryHex = 0xFFF59E0B,
        glowHex = 0xFF2563EB,
        isPortraitScene = true,
        indexLabel = "02"
    ),
    CRESCENT_STUDIO(
        id = "crescent_studio",
        title = "Crescent Studio",
        subtitle = "Moonlit dome & console",
        accentHex = 0xFF22D3EE,
        secondaryHex = 0xFF60A5FA,
        glowHex = 0xFF0284C7,
        isPortraitScene = true,
        indexLabel = "03"
    ),
    SCHOLAR_DESK(
        id = "scholar_desk",
        title = "Scholar Desk",
        subtitle = "Tablet & starry window",
        accentHex = 0xFF60A5FA,
        secondaryHex = 0xFF22D3EE,
        glowHex = 0xFF1D4ED8,
        isPortraitScene = true,
        indexLabel = "04"
    ),
    MINIMAL_HUD(
        id = "minimal_hud",
        title = "Minimal HUD",
        subtitle = "Pure orbital dark console",
        accentHex = 0xFF22D3EE,
        secondaryHex = 0xFF3B82F6,
        glowHex = 0xFF0EA5E9,
        isPortraitScene = false,
        indexLabel = "05"
    );

    companion object {
        val DEFAULT: MirahSceneTheme = NEON_RING

        /** The 4 featured custom-illustrated Mirah AI portrait themes. */
        val PORTRAIT_THEMES: List<MirahSceneTheme> = entries.filter { it.isPortraitScene }

        fun fromId(raw: String?): MirahSceneTheme =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: DEFAULT
    }
}

/** Expressive visual atmosphere mode rendered around the character stage. */
enum class MirahMood(val label: String) {
    CALM("STANDBY"),
    LISTENING("LISTENING"),
    THINKING("PROCESSING"),
    SPEAKING("SPEAKING"),
    HAPPY("WARM GLOW"),
    EMPATHY("SOFT CARE"),
    ALERT("ATTENTION")
}

object MirahMoodPolicy {
    private val HAPPY_KEYWORDS = listOf(
        "happy", "smile", "great", "awesome", "wonderful", "glad", "love",
        "congrats", "alhamdulillah", "mashallah", "হাসি", "খুশি", "দারুণ",
        "অসাধারণ", "ভালো", "ধন্যবাদ", "আলহামদুলিল্লাহ", "মাশাআল্লাহ", "शुभ"
    )
    private val EMPATHY_KEYWORDS = listOf(
        "sad", "sorry", "cry", "pain", "hurt", "miss", "worry", "stress",
        "কান্না", "দুঃখ", "মন খারাপ", "কষ্ট", "চিন্তা", "ক্ষমা"
    )

    fun resolve(
        liveVoiceState: LiveVoiceState,
        hasError: Boolean,
        audioLevel: Float,
        moodCueText: String? = null
    ): MirahMood {
        if (hasError || liveVoiceState == LiveVoiceState.ERROR) return MirahMood.ALERT
        val cue = moodCueText?.lowercase()?.trim().orEmpty()
        if (cue.isNotEmpty()) {
            if (EMPATHY_KEYWORDS.any { it in cue }) return MirahMood.EMPATHY
            if (HAPPY_KEYWORDS.any { it in cue }) return MirahMood.HAPPY
        }
        return when (liveVoiceState) {
            LiveVoiceState.DISCONNECTED -> MirahMood.CALM
            LiveVoiceState.CONNECTING, LiveVoiceState.THINKING -> MirahMood.THINKING
            LiveVoiceState.LISTENING -> MirahMood.LISTENING
            LiveVoiceState.SPEAKING -> if (audioLevel > 0.72f) MirahMood.HAPPY else MirahMood.SPEAKING
            LiveVoiceState.ERROR -> MirahMood.ALERT
        }
    }
}
