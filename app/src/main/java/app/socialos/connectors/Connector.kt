package app.socialos.connectors

/**
 * A connector describes only access that is actually implemented and authorised.
 * Capabilities must never be inferred from a platform name.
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

/** Central capability registry used by the UI; sending is optional per connector. */
object ConnectorRegistry {
    val connectors = listOf(
        ConnectorDescriptor(
            PlatformId.TELEGRAM,
            "Telegram",
            ConnectorCapabilities(
                readHistory = true,
                receiveLiveUpdates = true,
                sendMessages = true,
                supportsAttachments = true,
                accessMode = "Planned on-device TDLib client session",
                limitations = "Requires explicit Telegram authorisation and a separately reviewed TDLib integration."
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
                supportsAttachments = false,
                accessMode = "User-selected chat export",
                limitations = "Export is a snapshot. Automatic personal-inbox synchronisation is not available through a general public API."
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
                accessMode = "No connector enabled",
                limitations = "Google Messages remains the default app. PhoenixOS does not read its private RCS store; SMS access needs a separately reviewed Android role/permission design."
            ),
            ImplementationStatus.PLANNED
        )
    )
}
