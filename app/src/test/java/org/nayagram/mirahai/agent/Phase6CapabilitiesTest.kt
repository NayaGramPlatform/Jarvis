package org.nayagram.mirahai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nayagram.mirahai.tools.PermissionDiagnostics
import org.nayagram.mirahai.tools.ToolApprovalFormatter

class Phase6CapabilitiesTest {
    @Test
    fun plansBengaliEnglishAndMixedCommands() {
        val comment = AndroidActionPlanner.classifyAndPlan("Write a comment on YouTube saying Great explanation")
        assertEquals(PlannedIntentType.PREPARE_COMMENT, comment.intent)
        assertEquals("prepare_comment", comment.toolName)
        assertEquals("YouTube", comment.arguments["platform"])
        assertEquals("Great explanation", comment.arguments["text"])
        assertTrue(comment.requiresExplicitConfirmation)

        val bnComment = AndroidActionPlanner.classifyAndPlan("একটি কমেন্ট লিখো")
        assertEquals(PlannedIntentType.PREPARE_COMMENT, bnComment.intent)
        assertTrue(bnComment.requiresExplicitConfirmation)

        val activity = AndroidActionPlanner.classifyAndPlan("Open my recent activity")
        assertEquals(PlannedIntentType.OPEN_RECENT_ACTIVITY, activity.intent)
        assertEquals("open_recent_activity", activity.toolName)
        assertFalse(activity.requiresExplicitConfirmation)

        val torchOn = AndroidActionPlanner.classifyAndPlan("Turn on the flashlight")
        assertEquals(PlannedIntentType.SET_FLASHLIGHT, torchOn.intent)
        assertEquals("true", torchOn.arguments["on"])

        val bnTorchOff = AndroidActionPlanner.classifyAndPlan("ফ্ল্যাশলাইট বন্ধ করো")
        assertEquals(PlannedIntentType.SET_FLASHLIGHT, bnTorchOff.intent)
        assertEquals("false", bnTorchOff.arguments["on"])

        val search = AndroidActionPlanner.classifyAndPlan("Search for Islamic history on YouTube")
        assertEquals(PlannedIntentType.SEARCH_WEB, search.intent)
        assertEquals("youtube", search.arguments["engine"])
        assertTrue(search.arguments["query"].orEmpty().contains("Islamic history"))

        val contact = AndroidActionPlanner.classifyAndPlan("Find contact Rahim")
        assertEquals(PlannedIntentType.LOOKUP_CONTACT, contact.intent)
        assertEquals("Rahim", contact.arguments["query"])

        val bnMsg = AndroidActionPlanner.classifyAndPlan("রহিমকে হোয়াটসঅ্যাপ মেসেজ পাঠাও")
        assertEquals(PlannedIntentType.PREPARE_MESSAGE, bnMsg.intent)
        assertEquals("whatsapp", bnMsg.arguments["channel"])
        assertTrue(bnMsg.requiresExplicitConfirmation)
    }

    @Test
    fun permissionDiagnosticsExplainsExactCapabilityAndRecovery() {
        val contacts = PermissionDiagnostics.forPermission("android.permission.READ_CONTACTS", "prepare_message")
        assertEquals("Contacts Access", contacts.title)
        assertFalse(contacts.requiresManualSettings)

        val a11y = PermissionDiagnostics.forPermission("BIND_ACCESSIBILITY_SERVICE", "inspect_screen")
        assertTrue(a11y.requiresManualSettings)
        assertTrue(a11y.settingsHint.contains("Accessibility"))

        val sms = PermissionDiagnostics.forPermission("SEND_SMS", "send_message")
        assertTrue(sms.requiresManualSettings)
        assertTrue(sms.reason.contains("Google Play"))
    }

    @Test
    fun exactContentPreviewShowsRecipientAndCommentOnlyForDraftConfirmations() {
        val msgPreview = ToolApprovalFormatter.exactContentPreview(
            "prepare_message",
            mapOf("recipient" to "Rahim", "channel" to "sms", "body" to "I will arrive tomorrow.")
        )
        assertNotNull(msgPreview)
        assertTrue(msgPreview!!.contains("Rahim"))
        assertTrue(msgPreview.contains("I will arrive tomorrow."))

        val commentPreview = ToolApprovalFormatter.exactContentPreview(
            "prepare_comment",
            mapOf("platform" to "YouTube", "text" to "Helpful video!")
        )
        assertNotNull(commentPreview)
        assertTrue(commentPreview!!.contains("YouTube"))
        assertTrue(commentPreview.contains("Helpful video!"))

        assertNull(ToolApprovalFormatter.exactContentPreview("type_text", mapOf("text" to "secret-otp")))
    }

    @Test
    fun oneShotApprovalGateStoresOptionalExactPreview() {
        val gate = OneShotApprovalGate(nowMillis = { 1_000L })
        val pending = gate.stage(
            call = AgentToolCall("prepare_comment", mapOf("platform" to "YouTube", "text" to "MashaAllah!")),
            displayDescription = "Prepare comment draft for YouTube (11 characters)",
            exactContentPreview = "Comment for YouTube:\n\"MashaAllah!\""
        )
        assertTrue(pending.exactContentPreview!!.contains("MashaAllah!"))
    }
}
