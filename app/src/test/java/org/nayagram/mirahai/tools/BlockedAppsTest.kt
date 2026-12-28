package org.nayagram.mirahai.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockedAppsTest {
    @Test
    fun recognizesKnownSensitivePackages() {
        assertTrue(BlockedApps.isBlockedAppOrPackage("com.google.android.apps.walletnfcrel"))
        assertTrue(BlockedApps.isBlockedAppOrPackage("com.x8bit.bitwarden"))
    }

    @Test
    fun blocksBanglaSensitiveInputLabels() {
        assertTrue(BlockedApps.isSensitiveTextInput(false, "পাসওয়ার্ড লিখুন", ""))
        assertTrue(BlockedApps.isSensitiveTextInput(false, "আপনার ওটিপি", ""))
        assertTrue(BlockedApps.isSensitiveTextInput(false, "কার্ড নম্বর", ""))
    }

    @Test
    fun blocksBanglaConsequentialTapLabels() {
        listOf("পেমেন্ট নিশ্চিত করুন", "টাকা স্থানান্তর", "বার্তাটি পাঠান", "ফাইল মুছুন")
            .forEach { label -> assertTrue("Expected risky label: $label", BlockedApps.isRiskyTapLabel(label)) }
    }

    @Test
    fun doesNotFlagOrdinaryBanglaNavigationLabels() {
        assertFalse(BlockedApps.isRiskyTapLabel("সেটিংস খুলুন"))
        assertFalse(BlockedApps.isRiskyTapLabel("হোম"))
        assertFalse(BlockedApps.isSensitiveTextInput(false, "নাম", "Rahim"))
    }

    @Test
    fun detectsLuhnValidCardNumbersInAsciiAndBanglaDigits() {
        assertTrue(BlockedApps.isSensitiveTextInput(false, "নাম", "4111111111111111"))
        assertTrue(BlockedApps.isSensitiveTextInput(false, "নাম", "৪১১১১১১১১১১১১১১১"))
    }

    @Test
    fun doesNotTreatInvalidCardLikeNumbersAsSensitive() {
        assertFalse(BlockedApps.isSensitiveTextInput(false, "নাম", "4111111111111112"))
        assertFalse(BlockedApps.isSensitiveTextInput(false, "নাম", "১২৩৪৫৬৭৮৯০১২৩৪৫৬"))
    }
}
