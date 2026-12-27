package org.nayagram.mirahai.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentValidatorTest {
    @Test
    fun acceptsValidImagePdfAndTextAttachments() {
        val img = AttachmentValidator.validate("photo.png", "image/png", 512_000L)
        assertTrue(img is AttachmentValidator.Result.Valid)
        assertTrue((img as AttachmentValidator.Result.Valid).isImage)

        val pdf = AttachmentValidator.validate("report.pdf", "application/pdf", 2_000_000L)
        assertTrue(pdf is AttachmentValidator.Result.Valid)
        assertFalse((pdf as AttachmentValidator.Result.Valid).isImage)

        val txt = AttachmentValidator.validate("notes.txt", "text/plain", 1024L)
        assertTrue(txt is AttachmentValidator.Result.Valid)
    }

    @Test
    fun rejectsUnsupportedEmptyAndOversizedFiles() {
        val badMime = AttachmentValidator.validate("app.apk", "application/vnd.android.package-archive", 1000L)
        assertTrue(badMime is AttachmentValidator.Result.Invalid)

        val empty = AttachmentValidator.validate("empty.png", "image/png", 0L)
        assertTrue(empty is AttachmentValidator.Result.Invalid)

        val bigImage = AttachmentValidator.validate(
            "huge.jpg",
            "image/jpeg",
            AttachmentValidator.MAX_IMAGE_BYTES.toLong() + 1L
        )
        assertTrue(bigImage is AttachmentValidator.Result.Invalid)

        val bigPdf = AttachmentValidator.validate(
            "huge.pdf",
            "application/pdf",
            AttachmentValidator.MAX_DOCUMENT_BYTES.toLong() + 1L
        )
        assertTrue(bigPdf is AttachmentValidator.Result.Invalid)
    }

    @Test
    fun sanitizesControlCharsInDisplayName() {
        val res = AttachmentValidator.validate("  shot\n.png\u0000 ", "IMAGE/PNG", 100L)
        assertTrue(res is AttachmentValidator.Result.Valid)
        assertEquals("shot.png", (res as AttachmentValidator.Result.Valid).displayName)
        assertEquals("image/png", res.mimeType)
    }
}
