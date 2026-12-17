package app.socialos.connectors

/**
 * Describes capabilities PhoenixOS can use today, not capabilities a platform
 * might technically expose or that are merely planned.
 */
enum class PlatformId { TELEGRAM, WHATSAPP, GOOGLE_MESSAGES, INSTAGRAM, FACEBOOK_MESSENGER }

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
                accessMode = "User-selected Telegram Desktop contacts-only JSON export",
                limitations = "Contact names and phone numbers only; chat-bearing exports are rejected. Message import remains unavailable pending written clarification or permission. No account connection, live sync, AI analysis, indexing or sending."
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
            PlatformId.INSTAGRAM,
            "Instagram",
            ConnectorCapabilities(
                readHistory = true,
                receiveLiveUpdates = false,
                sendMessages = false,
                supportsAttachments = false,
                accessMode = "User-selected Meta messages JSON export",
                limitations = "Imports text-message snapshots from one selected thread JSON file. No account connection, live sync, attachment import or sending."
            ),
            ImplementationStatus.PARTIAL
        ),
        ConnectorDescriptor(
            PlatformId.FACEBOOK_MESSENGER,
            "Facebook Messenger",
            ConnectorCapabilities(
                readHistory = true,
                receiveLiveUpdates = false,
                sendMessages = false,
                supportsAttachments = false,
                accessMode = "User-selected Meta messages JSON export",
                limitations = "Imports text-message snapshots from one selected thread JSON file. No account connection, live sync, attachment import or sending."
            ),
            ImplementationStatus.PARTIAL
        ),
        ConnectorDescriptor(
            PlatformId.GOOGLE_MESSAGES,
            "Android SMS backup",
            ConnectorCapabilities(
                readHistory = true,
                receiveLiveUpdates = false,
                sendMessages = false,
                supportsAttachments = false,
                accessMode = "User-selected SMS Backup & Restore XML",
                limitations = "SMS snapshot import only. MMS, RCS, live updates and sending are not supported. This import does not request the default SMS role."
            ),
            ImplementationStatus.PARTIAL
        )
    )
}
