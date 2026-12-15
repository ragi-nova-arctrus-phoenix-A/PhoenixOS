package app.socialos.connectors

/**
 * Describes capabilities PhoenixOS can use today, not capabilities a platform
 * might technically expose or that are merely planned.
 */
enum class PlatformId { TELEGRAM, WHATSAPP, GOOGLE_MESSAGES }

data class ConnectorCapabilities(
    val readHistory: Boolean,
    val receiveLiveUpdates: Boolean,
    val sendMessages: Boolean,
    val supportsAttachments: Boolean,
    val accessMode: String,
    val limitations: String
)

data class ConnectorDescriptor(
    val platform: PlatformId,
    val displayName: String,
    val capabilities: ConnectorCapabilities,
    val implementationStatus: ImplementationStatus
)

enum class ImplementationStatus { PLANNED, PARTIAL, AVAILABLE }

/**
 * Implementations must use documented, user-authorised access paths.
 * No adapter may inspect another app's private storage or authenticated UI.
 */
interface MessageSourceConnector {
    val descriptor: ConnectorDescriptor
}

/** Central registry of currently usable, user-visible integration capabilities. */
object ConnectorRegistry {
    val connectors = listOf(
        ConnectorDescriptor(
            PlatformId.TELEGRAM,
            "Telegram",
            ConnectorCapabilities(
                readHistory = false,
                receiveLiveUpdates = false,
                sendMessages = false,
                supportsAttachments = false,
                accessMode = "Not connected",
                limitations = "TDLib is not integrated. Telegram's AI/ML terms restriction blocks routing Telegram content into PhoenixOS intelligence until written clarification or permission is obtained."
            ),
            ImplementationStatus.PLANNED
        ),
        ConnectorDescriptor(
            PlatformId.WHATSAPP,
            "WhatsApp",
            ConnectorCapabilities(
                readHistory = true,
                receiveLiveUpdates = false,
                sendMessages = false,
                supportsAttachments = true,
                accessMode = "User-selected TXT export with optional companion ZIP",
                limitations = "Imports are snapshots, not live inbox sync. ZIP attachments are matched for local processing only; unsupported or unmatched files remain unavailable."
            ),
            ImplementationStatus.PARTIAL
        ),
        ConnectorDescriptor(
            PlatformId.GOOGLE_MESSAGES,
            "Google Messages",
            ConnectorCapabilities(
                readHistory = false,
                receiveLiveUpdates = false,
                sendMessages = false,
                supportsAttachments = false,
                accessMode = "No direct connector enabled",
                limitations = "PhoenixOS does not read private RCS data. SMS/MMS access needs a separate default-handler or policy-exception review; RCS requires authorised OEM/carrier access."
            ),
            ImplementationStatus.PLANNED
        )
    )
}
