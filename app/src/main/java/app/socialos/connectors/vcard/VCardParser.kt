package app.socialos.connectors.vcard

data class VCardContact(
    val displayName: String,
    val phoneNumbers: List<String>,
    val emailAddresses: List<String>,
    val organization: String,
    val notes: String
)

/** Bounded, offline parser for common vCard 3.0/4.0 address-book exports. */
object VCardParser {
    const val MAX_INPUT_CHARACTERS = 5 * 1024 * 1024
    const val MAX_CONTACTS = 1_000
    private const val MAX_FIELD_LENGTH = 4_096

    fun parse(input: String): List<VCardContact> {
        require(input.isNotBlank()) { "The selected vCard file is empty." }
        require(input.length <= MAX_INPUT_CHARACTERS) { "This address book exceeds the 5 MB import limit." }
        val unfolded = input.replace("\r\n ", "").replace("\n ", "").replace("\r ", "")
        val contacts = mutableListOf<VCardContact>()
        var current: MutableList<Pair<String, String>>? = null
        unfolded.lineSequence().forEach { raw ->
            val line = raw.trimEnd('\r')
            when {
                line.equals("BEGIN:VCARD", ignoreCase = true) -> {
                    require(current == null) { "The vCard file contains a nested contact record." }
                    current = mutableListOf()
                }
                line.equals("END:VCARD", ignoreCase = true) -> {
                    val fields = current ?: return@forEach
                    val contact = buildContact(fields)
                    if (contact != null) contacts += contact
                    require(contacts.size <= MAX_CONTACTS) { "This address book contains more than 1,000 contacts. Split it into smaller files." }
                    current = null
                }
                current != null && line.isNotBlank() -> {
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val property = line.substring(0, colon).substringBefore(';').substringAfterLast('.').uppercase()
                        val params = line.substring(0, colon).uppercase()
                        val value = line.substring(colon + 1)
                        if (property in setOf("FN", "N", "TEL", "EMAIL", "ORG", "NOTE") &&
                            !params.contains("ENCODING=BASE64") && !params.contains("ENCODING=B")
                        ) current!!.add(property to value.take(MAX_FIELD_LENGTH))
                    }
                }
            }
        }
        require(current == null) { "The vCard file ends before the current contact was closed." }
        require(contacts.isNotEmpty()) { "No supported vCard contacts were found." }
        return contacts.distinctBy { identityKey(it) }
    }

    fun identityKey(contact: VCardContact): String {
        val primary = contact.emailAddresses.firstOrNull()?.trim()?.lowercase()
            ?: contact.phoneNumbers.firstOrNull()?.filter(Char::isDigit)?.takeIf { it.isNotBlank() }
            ?: contact.displayName.trim().lowercase()
        return primary
    }

    private fun buildContact(fields: List<Pair<String, String>>): VCardContact? {
        fun values(key: String) = fields.filter { it.first == key }.map { unescape(it.second.trim()) }.filter { it.isNotBlank() }
        val name = values("FN").firstOrNull() ?: values("N").firstOrNull()?.split(';')
            ?.let { parts -> listOfNotNull(parts.getOrNull(1), parts.getOrNull(0), parts.getOrNull(2)).filter { it.isNotBlank() }.joinToString(" ") }
            ?: return null
        return VCardContact(
            displayName = name.take(160),
            phoneNumbers = values("TEL").distinct().take(20),
            emailAddresses = values("EMAIL").map { it.lowercase() }.distinct().take(20),
            organization = values("ORG").firstOrNull()?.take(160).orEmpty(),
            notes = values("NOTE").joinToString("\n").take(2_000)
        )
    }

    private fun unescape(value: String): String = value
        .replace("\\n", "\n", ignoreCase = true)
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")
}
