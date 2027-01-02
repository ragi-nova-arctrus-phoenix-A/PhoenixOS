package app.socialos.connectors.androidsms

import org.xml.sax.Attributes
import org.xml.sax.EntityResolver
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory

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

/**
 * Streaming parser for the common SMS Backup & Restore XML format.
 *
 * SAX avoids building a second, potentially much larger DOM tree for a 20 MB export.
 * The parser accepts only direct-child SMS records, disables DTD/external entities,
 * and retains only validated message fields.
 */
object AndroidSmsBackupParser {
    const val MAX_XML_CHARACTERS = 20 * 1024 * 1024
    const val MAX_MESSAGES = 50_000
    private const val MAX_BODY_LENGTH = 32_768
    private const val MAX_ADDRESS_LENGTH = 256

    fun parse(xml: String): AndroidSmsBackupParseResult {
        require(xml.isNotBlank()) { "The selected XML file is empty." }
        require(xml.length <= MAX_XML_CHARACTERS) { "This XML export exceeds the 20 MB import limit." }

        val messages = ArrayList<AndroidSmsBackupMessage>()
        var ignored = 0
        var recordsSeen = 0
        var depth = 0
        var rootName: String? = null

        val handler = object : DefaultHandler() {
            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                if (depth == 0) rootName = qName
                depth++
                if (depth != 2 || qName != "sms") return

                recordsSeen++
                if (recordsSeen > MAX_MESSAGES) {
                    throw SAXException(
                        "This export contains more than 50,000 SMS records. Split it into smaller exports."
                    )
                }

                val type = attributes.getValue("type")?.toIntOrNull()
                if (type != 1 && type != 2) {
                    ignored++
                    return
                }

                val address = attributes.getValue("address")?.trim().orEmpty()
                val body = attributes.getValue("body").orEmpty()
                val timestamp = attributes.getValue("date")?.toLongOrNull()
                if (address.isBlank() || address.length > MAX_ADDRESS_LENGTH ||
                    body.isBlank() || body.length > MAX_BODY_LENGTH ||
                    timestamp == null || timestamp <= 0L
                ) {
                    ignored++
                    return
                }
                messages += AndroidSmsBackupMessage(address, body, timestamp, type == 2)
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                depth--
            }
        }

        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        val parser = factory.newSAXParser()
        val reader = parser.xmlReader
        reader.entityResolver = EntityResolver { _, _ -> InputSource(StringReader("")) }
        reader.contentHandler = handler
        reader.parse(InputSource(StringReader(xml)))

        require(rootName == "smses") {
            "This is not a recognised SMS Backup & Restore XML export. No messages were imported."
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
