package org.nayagram.mirahai.firebase

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull

/**
 * Firebase AI Logic text client.
 *
 * This client deliberately has no API-key parameter: requests are routed
 * through Firebase AI Logic and protected by Firebase App Check.
 * Call MirahFirebase.initialize(context) before creating/using this client.
 */
class FirebaseGeminiClient(
    modelName: String = DEFAULT_MODEL
) {
    private val model = Firebase.ai(
        backend = GenerativeBackend.googleAI()
    ).generativeModel(modelName)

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
    }
}
