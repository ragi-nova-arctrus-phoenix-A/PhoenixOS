package app.socialos.connectors.telegram

import org.json.JSONObject

data class TelegramExportContact(val displayName: String, val phoneNumber: String)

/** Reads only contacts.list from a Telegram Desktop contacts-only JSON export. */
object TelegramContactsParser {
    const val MAX_INPUT_CHARACTERS = 5 * 1024 * 1024
    const val MAX_CONTACTS = 1_000
    private const val MAX_NAME_LENGTH = 160
    private const val MAX_PHONE_LENGTH = 64

    fun parse(json: String): List<TelegramExportContact> {
        require(json.isNotBlank()) { "The selected Telegram contacts export is empty." }
        require(json.length <= MAX_INPUT_CHARACTERS) { "This Telegram contacts export exceeds the 5 MB import limit." }
        val root = runCatching { JSONObject(json) }.getOrElse {
            throw IllegalArgumentException("This is not a valid Telegram Desktop JSON export.")
        }
        require(!root.has("chats") && !root.has("left_chats")) {
            "This file includes chat exports. Export only the Contacts list from Telegram Desktop; PhoenixOS will not import Telegram messages."
        }
        val contacts = root.optJSONObject("contacts")?.optJSONArray("list")
            ?: error("No Telegram contacts list was found. Export Contacts only in machine-readable JSON format.")
        require(contacts.length() in 1..MAX_CONTACTS) {
            "The Telegram export must contain between 1 and 1,000 contacts. Split larger exports."
        }
        val parsed = mutableListOf<TelegramExportContact>()
        for (index in 0 until contacts.length()) {
            val record = contacts.optJSONObject(index) ?: continue
            val first = record.optString("first_name", "").trim()
            val last = record.optString("last_name", "").trim()
            val name = listOf(first, last).filter(String::isNotBlank).joinToString(" ").take(MAX_NAME_LENGTH)
            val phone = record.optString("phone_number", "").trim()
            val digits = phone.filter(Char::isDigit)
            if (name.isBlank() || phone.isBlank() || phone.length > MAX_PHONE_LENGTH || digits.length !in 7..20) continue
            parsed += TelegramExportContact(name, phone)
        }
        require(parsed.isNotEmpty()) { "No valid name-and-phone contacts were found in this Telegram export." }
        return parsed.distinctBy { identityKey(it) }.take(MAX_CONTACTS)
    }

    fun identityKey(contact: TelegramExportContact): String = contact.phoneNumber.filter(Char::isDigit)
}
