package app.socialos.connectors.androidsms

import org.w3c.dom.Element
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

data class AndroidSmsBackupMessage(
    val address: String,
    val body: String,
    val timestampMillis: Long,
    val isOutgoing: Boolean
)

data class AndroidSmsBackupParseResult(
    val messages: List<AndroidSmsBackupMessage>,
    val ignoredRecordCount: Int
)

/** Parses SMS records from the common SMS Backup & Restore XML format. */
object AndroidSmsBackupParser {
    const val MAX_XML_CHARACTERS = 20 * 1024 * 1024
    const val MAX_MESSAGES = 50_000
    private const val MAX_BODY_LENGTH = 32_768
    private const val MAX_ADDRESS_LENGTH = 256

    fun parse(xml: String): AndroidSmsBackupParseResult {
        require(xml.isNotBlank()) { "The selected XML file is empty." }
        require(xml.length <= MAX_XML_CHARACTERS) { "This XML export exceeds the 20 MB import limit." }

        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isXIncludeAware = false
            isExpandEntityReferences = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
        }
        val document = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val root = document.documentElement
        require(root?.tagName == "smses") {
            "This is not a recognised SMS Backup & Restore XML export. No messages were imported."
        }

        val messages = ArrayList<AndroidSmsBackupMessage>()
        var ignored = 0
        val records = root.childNodes
        for (index in 0 until records.length) {
            val node = records.item(index)
            if (node !is Element || node.tagName != "sms") continue
            require(messages.size + ignored < MAX_MESSAGES) {
                "This export contains more than 50,000 SMS records. Split it into smaller exports."
            }
            val type = node.getAttribute("type").toIntOrNull()
            if (type != 1 && type != 2) {
                ignored++
                continue
            }
            val address = node.getAttribute("address").trim()
            val body = node.getAttribute("body")
            val timestamp = node.getAttribute("date").toLongOrNull()
            if (address.isBlank() || address.length > MAX_ADDRESS_LENGTH ||
                body.isBlank() || body.length > MAX_BODY_LENGTH ||
                timestamp == null || timestamp <= 0L
            ) {
                ignored++
                continue
            }
            messages += AndroidSmsBackupMessage(address, body, timestamp, type == 2)
        }
        require(messages.isNotEmpty()) {
            "No supported incoming or sent SMS records were found. MMS, drafts and failed messages are not imported."
        }
        return AndroidSmsBackupParseResult(messages, ignored)
    }

    /** Stable key for grouping exports even when the backup filename changes. */
    fun normalizedAddress(address: String): String {
        val trimmed = address.trim()
        val digits = trimmed.filter(Char::isDigit)
        return if (digits.length >= 3) {
            (if (trimmed.startsWith("+")) "+" else "") + digits
        } else {
            trimmed.lowercase()
        }
    }
}
