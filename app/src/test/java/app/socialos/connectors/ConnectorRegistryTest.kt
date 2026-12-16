package app.socialos.connectors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectorRegistryTest {
    @Test fun telegramAdvertisesOnlyNonAiContactsOnlyExport() {
        val telegram = ConnectorRegistry.connectors.single { it.platform == PlatformId.TELEGRAM }

        assertEquals(ImplementationStatus.PARTIAL, telegram.implementationStatus)
        assertFalse(telegram.capabilities.readHistory)
        assertFalse(telegram.capabilities.receiveLiveUpdates)
        assertFalse(telegram.capabilities.sendMessages)
        assertFalse(telegram.capabilities.supportsAttachments)
        assertTrue(telegram.capabilities.accessMode.contains("contacts-only"))
        assertTrue(telegram.capabilities.limitations.contains("chat-bearing exports are rejected"))
        assertTrue(telegram.capabilities.limitations.contains("No account connection"))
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

    @Test fun androidSmsBackupExposesOnlyUserSelectedSmsSnapshotImport() {
        val sms = ConnectorRegistry.connectors.single { it.platform == PlatformId.GOOGLE_MESSAGES }

        assertEquals(ImplementationStatus.PARTIAL, sms.implementationStatus)
        assertTrue(sms.capabilities.readHistory)
        assertFalse(sms.capabilities.receiveLiveUpdates)
        assertFalse(sms.capabilities.sendMessages)
        assertFalse(sms.capabilities.supportsAttachments)
        assertTrue(sms.capabilities.accessMode.contains("XML"))
        assertTrue(sms.capabilities.limitations.contains("MMS, RCS"))
    }

    @Test fun instagramAndMessengerAdvertiseOnlyUserSelectedJsonSnapshots() {
        listOf(PlatformId.INSTAGRAM, PlatformId.FACEBOOK_MESSENGER).forEach { platform ->
            val descriptor = ConnectorRegistry.connectors.single { it.platform == platform }
            assertEquals(ImplementationStatus.PARTIAL, descriptor.implementationStatus)
            assertTrue(descriptor.capabilities.readHistory)
            assertFalse(descriptor.capabilities.receiveLiveUpdates)
            assertFalse(descriptor.capabilities.sendMessages)
            assertFalse(descriptor.capabilities.supportsAttachments)
            assertTrue(descriptor.capabilities.accessMode.contains("JSON"))
        }
    }

    @Test fun registryContainsOneDescriptorPerPlatform() {
        assertEquals(PlatformId.values().toSet(), ConnectorRegistry.connectors.map { it.platform }.toSet())
        assertEquals(PlatformId.values().size, ConnectorRegistry.connectors.size)
    }
}
