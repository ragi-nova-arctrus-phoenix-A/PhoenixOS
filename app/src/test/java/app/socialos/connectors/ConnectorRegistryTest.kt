package app.socialos.connectors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectorRegistryTest {
    @Test fun telegramIsNotAdvertisedAsConnectedWhilePolicyGateIsUnresolved() {
        val telegram = ConnectorRegistry.connectors.single { it.platform == PlatformId.TELEGRAM }

        assertEquals(ImplementationStatus.PLANNED, telegram.implementationStatus)
        assertFalse(telegram.capabilities.readHistory)
        assertFalse(telegram.capabilities.receiveLiveUpdates)
        assertFalse(telegram.capabilities.sendMessages)
        assertFalse(telegram.capabilities.supportsAttachments)
        assertTrue(telegram.capabilities.limitations.contains("written clarification or permission"))
    }

    @Test fun whatsappAdvertisesOnlySnapshotAndZipImportCapabilities() {
        val whatsapp = ConnectorRegistry.connectors.single { it.platform == PlatformId.WHATSAPP }

        assertEquals(ImplementationStatus.PARTIAL, whatsapp.implementationStatus)
        assertTrue(whatsapp.capabilities.readHistory)
        assertFalse(whatsapp.capabilities.receiveLiveUpdates)
        assertFalse(whatsapp.capabilities.sendMessages)
        assertTrue(whatsapp.capabilities.supportsAttachments)
        assertTrue(whatsapp.capabilities.accessMode.contains("TXT export"))
        assertTrue(whatsapp.capabilities.accessMode.contains("ZIP"))
    }

    @Test fun googleMessagesDoesNotClaimSmsOrRcsAccess() {
        val googleMessages = ConnectorRegistry.connectors.single { it.platform == PlatformId.GOOGLE_MESSAGES }

        assertEquals(ImplementationStatus.PLANNED, googleMessages.implementationStatus)
        assertFalse(googleMessages.capabilities.readHistory)
        assertFalse(googleMessages.capabilities.receiveLiveUpdates)
        assertFalse(googleMessages.capabilities.sendMessages)
        assertFalse(googleMessages.capabilities.supportsAttachments)
    }

    @Test fun registryContainsOneDescriptorPerPlatform() {
        assertEquals(PlatformId.values().toSet(), ConnectorRegistry.connectors.map { it.platform }.toSet())
        assertEquals(PlatformId.values().size, ConnectorRegistry.connectors.size)
    }
}
