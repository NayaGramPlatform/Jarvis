package org.nayagram.mirahai.firebase

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull

/**
 * Firebase AI Logic text client.
 *
 * There is intentionally no API-key parameter. Use create() so Firebase App
 * Check is installed before the first Firebase AI Logic request.
 */
class FirebaseGeminiClient private constructor(
    modelName: String
) {
    private val model = Firebase.ai(
        backend = GenerativeBackend.googleAI()
    ).generativeModel(modelName)

    /** Starts an isolated multi-turn conversation; history stays in this session's memory. */
    fun newConversation(): FirebaseChatSession = FirebaseChatSession(model.startChat())

    suspend fun generateText(prompt: String): String {
        require(prompt.isNotBlank()) { "Prompt must not be blank." }
        return model.generateContent(prompt).text.orEmpty()
    }

    fun streamText(prompt: String): Flow<String> {
        require(prompt.isNotBlank()) { "Prompt must not be blank." }
        return model.generateContentStream(prompt)
            .mapNotNull { response -> response.text?.takeIf { it.isNotBlank() } }
    }

    companion object {
        // Centralized so model selection can later move to Remote Config.
        const val DEFAULT_MODEL = "gemini-4-hydrogen"

        /**
         * Returns null when the Firebase app has not been registered/configured.
         * The caller should show a setup message rather than falling back to an
         * embedded Gemini API key.
         */
        fun create(
            context: Context,
            modelName: String = DEFAULT_MODEL
        ): FirebaseGeminiClient? {
            require(modelName.isNotBlank()) { "Model name must not be blank." }
            if (!MirahFirebase.initialize(context.applicationContext)) return null
            return FirebaseGeminiClient(modelName)
        }
    }
}
