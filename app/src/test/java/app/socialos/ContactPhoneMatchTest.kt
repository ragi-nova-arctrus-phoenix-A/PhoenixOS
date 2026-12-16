package app.socialos

import app.socialos.data.ParticipantCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactPhoneMatchTest {
    private fun candidate(sender: String, linked: String? = null) = ParticipantCandidate(
        conversationKey = "chat:$sender",
        conversationLabel = "Chat $sender",
        senderLabel = sender,
        messageCount = 4,
        linkedContactId = linked,
        linkedContactName = linked
    )

    @Test fun suggestsOnlyExactPhoneMatchesWithAtLeastSevenDigits() {
        val result = suggestPhoneMatches(
            listOf("+91 98765-43210", "12345"),
            listOf(candidate("+919876543210"), candidate("12345"), candidate("9876543211"))
        )
        assertEquals(listOf("+919876543210"), result.map { it.senderLabel })
    }

    @Test fun neverSuggestsAlreadyLinkedSenderLabels() {
        val result = suggestPhoneMatches(
            listOf("+919876543210"),
            listOf(candidate("+919876543210", "another-contact"))
        )
        assertTrue(result.isEmpty())
    }

    @Test fun doesNotSuggestNamesWithoutPhoneDigitsOrShortNumbers() {
        val result = suggestPhoneMatches(
            listOf("123456"),
            listOf(candidate("Jane Doe"), candidate("123456"))
        )
        assertTrue(result.isEmpty())
    }

    @Test fun emptyAddressBookNumbersProduceNoSuggestions() {
        assertTrue(suggestPhoneMatches(emptyList(), listOf(candidate("+919876543210"))).isEmpty())
    }
}
