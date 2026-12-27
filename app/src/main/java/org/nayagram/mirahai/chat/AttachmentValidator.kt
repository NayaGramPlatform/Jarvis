package org.nayagram.mirahai.chat

/** Validates multimodal attachments before uploading to Firebase AI Logic. */
object AttachmentValidator {
    const val MAX_IMAGE_BYTES = 4 * 1024 * 1024       // 4 MB
    const val MAX_DOCUMENT_BYTES = 8 * 1024 * 1024    // 8 MB

    val IMAGE_MIME_TYPES = setOf("image/jpeg", "image/png", "image/webp")
    val DOCUMENT_MIME_TYPES = setOf("application/pdf", "text/plain")
    val ALLOWED_MIME_TYPES = IMAGE_MIME_TYPES + DOCUMENT_MIME_TYPES

    sealed interface Result {
        data class Valid(
            val displayName: String,
            val mimeType: String,
            val sizeBytes: Long,
            val isImage: Boolean
        ) : Result

        data class Invalid(val messageEn: String, val messageBn: String) : Result
    }

    fun validate(displayName: String, mimeType: String?, sizeBytes: Long): Result {
        val normalizedMime = mimeType?.trim()?.lowercase().orEmpty()
        val safeName = displayName
            .filterNot { it.isISOControl() }
            .trim()
            .take(80)
            .ifBlank { "attachment" }

        if (normalizedMime !in ALLOWED_MIME_TYPES) {
            return Result.Invalid(
                messageEn = "Unsupported file type. Choose JPG, PNG, WEBP, PDF, or TXT.",
                messageBn = "অসমর্থিত ফাইল। JPG, PNG, WEBP, PDF অথবা TXT নির্বাচন করুন।"
            )
        }
        if (sizeBytes <= 0L) {
            return Result.Invalid(
                messageEn = "The selected file is empty.",
                messageBn = "নির্বাচিত ফাইলটি খালি।"
            )
        }
        val isImage = normalizedMime in IMAGE_MIME_TYPES
        val maxBytes = if (isImage) MAX_IMAGE_BYTES.toLong() else MAX_DOCUMENT_BYTES.toLong()
        if (sizeBytes > maxBytes) {
            val maxMb = maxBytes / (1024 * 1024)
            return Result.Invalid(
                messageEn = "File is too large. Maximum allowed size is ${maxMb} MB.",
                messageBn = "ফাইলটি অনেক বড়। সর্বোচ্চ ${maxMb} MB অনুমোদিত।"
            )
        }
        return Result.Valid(
            displayName = safeName,
            mimeType = normalizedMime,
            sizeBytes = sizeBytes,
            isImage = isImage
        )
    }
}
