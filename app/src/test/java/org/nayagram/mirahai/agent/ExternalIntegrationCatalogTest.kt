package org.nayagram.mirahai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalIntegrationCatalogTest {

    @Test
    fun everyMajorProviderIsListedWithoutClaimingItIsConnected() {
        IntegrationProvider.values().forEach { provider ->
            val descriptor = ExternalIntegrationCatalog.get(provider)
            assertNotNull("Missing provider descriptor: $provider", descriptor)
            assertFalse(
                "Catalog metadata must never be treated as live authorization",
                ExternalIntegrationCatalog.isConnected(provider)
            )
        }
    }

    @Test
    fun personalWhatsAppOnlyAdvertisesLocalAppAndVisibleUiCapabilities() {
        val descriptor = ExternalIntegrationCatalog.get(IntegrationProvider.WHATSAPP_PERSONAL)!!

        assertEquals(IntegrationConnectionState.NOT_CONNECTED, descriptor.connectionState)
        assertTrue(descriptor.capabilities.contains(IntegrationCapability.OPEN_INSTALLED_APP))
        assertTrue(
            descriptor.capabilities.contains(
                IntegrationCapability.ACCESS_VISIBLE_UI_WITH_USER_ENABLED_ACCESSIBILITY
            )
        )
        assertFalse(
            descriptor.capabilities.contains(
                IntegrationCapability.SEND_BUSINESS_MESSAGE_WITH_OFFICIAL_API
            )
        )
    }

    @Test
    fun businessWhatsAppRequiresEligibilityAndIsNotClaimedAsConnected() {
        val descriptor = ExternalIntegrationCatalog.get(IntegrationProvider.WHATSAPP_BUSINESS)!!

        assertEquals(IntegrationConnectionState.ELIGIBILITY_REQUIRED, descriptor.connectionState)
        assertTrue(
            descriptor.capabilities.contains(
                IntegrationCapability.SEND_BUSINESS_MESSAGE_WITH_OFFICIAL_API
            )
        )
        assertTrue(descriptor.note.contains("Not connected yet"))
    }

    @Test
    fun telegramYouTubeAndGitHubRequireTheirOwnAuthorizationModels() {
        assertTrue(
            ExternalIntegrationCatalog.get(IntegrationProvider.TELEGRAM)!!
                .capabilities.contains(
                    IntegrationCapability.TELEGRAM_BOT_OPERATIONS_WITH_AUTHORIZED_BOT_TOKEN
                )
        )
        assertTrue(
            ExternalIntegrationCatalog.get(IntegrationProvider.YOUTUBE)!!
                .capabilities.contains(IntegrationCapability.YOUTUBE_ACCOUNT_OPERATIONS_WITH_OAUTH)
        )
        assertTrue(
            ExternalIntegrationCatalog.get(IntegrationProvider.GITHUB)!!
                .capabilities.contains(
                    IntegrationCapability.GITHUB_REPOSITORY_OPERATIONS_WITH_SCOPED_AUTHORIZATION
                )
        )
    }

    @Test
    fun returnedCatalogListCannotMutateInternalInventory() {
        val first = ExternalIntegrationCatalog.all()
        val second = ExternalIntegrationCatalog.all()

        assertEquals(first, second)
        assertEquals(IntegrationProvider.values().size, second.size)
    }
}
