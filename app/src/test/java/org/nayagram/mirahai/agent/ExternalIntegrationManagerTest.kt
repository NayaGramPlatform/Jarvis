package org.nayagram.mirahai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalIntegrationManagerTest {

    @Test
    fun catalogHasAllFiveProvidersWithoutDuplicatesOrFalseConnections() {
        val descriptors = ExternalIntegrationCatalog.all()
        assertEquals(5, descriptors.size)
        assertEquals(5, descriptors.map { it.provider }.distinct().size)

        val summary = ExternalIntegrationManager.statusSummary(descriptors)
        assertEquals(5, summary.total)
        assertEquals(0, summary.connectedCount)
        assertEquals(4, summary.notConnectedCount)
        assertEquals(1, summary.eligibilityRequiredCount)
        assertEquals(0, summary.notSupportedCount)

        val items = ExternalIntegrationManager.buildItems(
            installedPackages = ExternalIntegrationManager.allLauncherPackages(),
            accessibilityEnabled = true,
            descriptors = descriptors,
        )
        assertEquals(5, items.size)
        items.forEach { item ->
            assertNotEquals(IntegrationConnectionState.CONNECTED, item.descriptor.connectionState)
            assertNotEquals(IntegrationActionType.CONNECT, item.primaryAction)
            assertNotEquals(IntegrationActionType.CONNECT, item.secondaryAction)
        }
    }

    @Test
    fun statusLabelsCoverAllFourConnectionStates() {
        assertEquals("CONNECTED", ExternalIntegrationManager.statusLabel(IntegrationConnectionState.CONNECTED))
        assertEquals("NOT CONNECTED", ExternalIntegrationManager.statusLabel(IntegrationConnectionState.NOT_CONNECTED))
        assertEquals("ELIGIBILITY REQUIRED", ExternalIntegrationManager.statusLabel(IntegrationConnectionState.ELIGIBILITY_REQUIRED))
        assertEquals("NOT SUPPORTED", ExternalIntegrationManager.statusLabel(IntegrationConnectionState.NOT_SUPPORTED))
    }

    @Test
    fun capabilityLabelsAreUniqueAndNonBlank() {
        val labels = IntegrationCapability.values().map { ExternalIntegrationManager.capabilityLabel(it) }
        assertTrue(labels.all { it.isNotBlank() })
        assertEquals(labels.size, labels.distinct().size)
    }

    @Test
    fun remoteCapabilitiesRemainUnavailableWithoutRealAdapters() {
        val remoteCapabilities = listOf(
            IntegrationCapability.SEND_BUSINESS_MESSAGE_WITH_OFFICIAL_API,
            IntegrationCapability.READ_BUSINESS_MESSAGE_STATUS_WITH_PROVIDER_EVIDENCE,
            IntegrationCapability.TELEGRAM_BOT_OPERATIONS_WITH_AUTHORIZED_BOT_TOKEN,
            IntegrationCapability.YOUTUBE_ACCOUNT_OPERATIONS_WITH_OAUTH,
            IntegrationCapability.GITHUB_REPOSITORY_OPERATIONS_WITH_SCOPED_AUTHORIZATION,
        )
        remoteCapabilities.forEach { cap ->
            assertFalse(
                "Remote capability must remain unavailable: $cap",
                ExternalIntegrationManager.capabilityAvailableNow(
                    capability = cap,
                    appInstalled = true,
                    accessibilityEnabled = true,
                )
            )
            assertEquals(
                "adapter unavailable",
                ExternalIntegrationManager.availabilityText(
                    capability = cap,
                    appInstalled = true,
                    accessibilityEnabled = true,
                )
            )
        }
    }

    @Test
    fun whatsAppPersonalRespectsInstalledAppAndAccessibilityState() {
        val notInstalled = ExternalIntegrationManager.buildItems(
            installedPackages = emptySet(),
            accessibilityEnabled = true,
        ).first { it.descriptor.provider == IntegrationProvider.WHATSAPP_PERSONAL }

        assertFalse(notInstalled.isAppInstalled)
        assertEquals(IntegrationActionType.VIEW_REQUIREMENTS, notInstalled.primaryAction)
        assertNull(notInstalled.secondaryAction)
        assertTrue(notInstalled.capabilities.none { it.availableNow })
        assertTrue(notInstalled.meta.notSupportedNow.contains("does not send or read messages"))

        val installedNoA11y = ExternalIntegrationManager.buildItems(
            installedPackages = setOf("com.whatsapp"),
            accessibilityEnabled = false,
        ).first { it.descriptor.provider == IntegrationProvider.WHATSAPP_PERSONAL }

        assertTrue(installedNoA11y.isAppInstalled)
        assertEquals(IntegrationActionType.OPEN_APP, installedNoA11y.primaryAction)
        assertEquals(IntegrationActionType.VIEW_REQUIREMENTS, installedNoA11y.secondaryAction)
        assertTrue(
            installedNoA11y.capabilities
                .first { it.capability == IntegrationCapability.OPEN_INSTALLED_APP }
                .availableNow
        )
        assertFalse(
            installedNoA11y.capabilities
                .first {
                    it.capability == IntegrationCapability.ACCESS_VISIBLE_UI_WITH_USER_ENABLED_ACCESSIBILITY
                }
                .availableNow
        )
    }

    @Test
    fun businessWhatsAppAndGitHubNeverExposeOpenAppOrConnectActions() {
        val items = ExternalIntegrationManager.buildItems(
            installedPackages = setOf("com.whatsapp", "com.whatsapp.w4b", "com.github.android"),
            accessibilityEnabled = true,
        )
        listOf(IntegrationProvider.WHATSAPP_BUSINESS, IntegrationProvider.GITHUB).forEach { provider ->
            val item = items.first { it.descriptor.provider == provider }
            assertFalse(item.isAppInstalled)
            assertEquals(IntegrationActionType.VIEW_REQUIREMENTS, item.primaryAction)
            assertNull(item.secondaryAction)
            assertTrue(item.meta.requirements.isNotEmpty())
        }

        val business = items.first { it.descriptor.provider == IntegrationProvider.WHATSAPP_BUSINESS }
        assertEquals(IntegrationConnectionState.ELIGIBILITY_REQUIRED, business.descriptor.connectionState)
        assertTrue(business.meta.requirements.any { it.contains("recipient consent", ignoreCase = true) })
        assertNotNull(business.meta.authorizationMethod)

        val telegram = items.first { it.descriptor.provider == IntegrationProvider.TELEGRAM }
        assertTrue(telegram.meta.securityNotice.contains("bot token", ignoreCase = true))

        val youtube = items.first { it.descriptor.provider == IntegrationProvider.YOUTUBE }
        assertTrue(youtube.meta.authorizationMethod.contains("OAuth", ignoreCase = true))

        val github = items.first { it.descriptor.provider == IntegrationProvider.GITHUB }
        assertTrue(github.meta.authorizationMethod.contains("Scoped", ignoreCase = true))
        assertTrue(github.meta.securityNotice.contains("personal access tokens", ignoreCase = true))
    }

    @Test
    fun openAppDisclaimerExplicitlySeparatesLaunchFromMessageActions() {
        val text = ExternalIntegrationManager.openAppDisclaimer("WhatsApp")
        assertTrue(text.contains("WhatsApp"))
        assertTrue(text.contains("does not verify, send, or read"))
    }
}
