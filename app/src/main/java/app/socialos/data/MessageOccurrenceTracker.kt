package app.socialos.data

/**
 * Assigns deterministic occurrence slots to messages that share all visible identity fields.
 *
 * Export formats such as WhatsApp text use minute-level timestamps, so two legitimate
 * repeated messages can have the same conversation, timestamp, sender and body. The
 * occurrence slot preserves both while allowing a later import of the same ordered
 * export to resolve the same message rows.
 */
internal class MessageOccurrenceTracker {
    private data class Key(
        val conversationKey: String,
        val receivedAt: Long,
        val sender: String,
        val body: String
    )

    private val nextByKey = HashMap<Key, Int>()

    fun next(conversationKey: String, receivedAt: Long, sender: String, body: String): Int {
        val key = Key(conversationKey, receivedAt, sender, body)
        val occurrence = nextByKey[key] ?: 0
        check(occurrence < Int.MAX_VALUE) { "Too many identical messages in one timestamp bucket." }
        nextByKey[key] = occurrence + 1
        return occurrence
    }
}
