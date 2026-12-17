package app.socialos.connectors.meta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaConversationIdentityPolicyTest {
    @Test
    fun sameNamedThreadsWithSameParticipantsRemainSeparateWhenSourcePathsDiffer() {
        val first = MetaConversationIdentityPolicy.createConversationKey(
            platform = "Instagram",
            sourceIdentity = "content://provider/export.zip|messages/inbox/family/message_1.json",
            title = "Family",
            participants = listOf("Alex", "Raghu")
        )
        val second = MetaConversationIdentityPolicy.createConversationKey(
            platform = "Instagram",
            sourceIdentity = "content://provider/export.zip|messages/inbox/old-friends/message_1.json",
            title = "Family",
            participants = listOf("Alex", "Raghu")
        )

        assertNotEquals(first, second)
    }

    @Test
    fun repeatedSelectionOfTheSameSourceProducesTheSameConversationKey() {
        val first = MetaConversationIdentityPolicy.createConversationKey(
            "Facebook Messenger",
            "content://provider/document/123|messages/inbox/work/message_1.json",
            "Work",
            listOf("Sam", "Alex")
        )
        val second = MetaConversationIdentityPolicy.createConversationKey(
            "Facebook Messenger",
            "content://provider/document/123|messages/inbox/work/message_1.json",
            "Work",
            listOf("Alex", "Sam")
        )

        assertEquals(first, second)
    }

    @Test
    fun platformSeparatesOtherwiseIdenticalSourceIdentity() {
        val instagram = MetaConversationIdentityPolicy.createConversationKey(
            "Instagram", "content://provider/document/123", "Chat", listOf("Alex")
        )
        val messenger = MetaConversationIdentityPolicy.createConversationKey(
            "Facebook Messenger", "content://provider/document/123", "Chat", listOf("Alex")
        )

        assertNotEquals(instagram, messenger)
    }

    @Test
    fun keyDoesNotExposeSelectedDocumentUri() {
        val sourceUri = "content://private-provider/document/secret-id"
        val key = MetaConversationIdentityPolicy.createConversationKey(
            "Instagram", sourceUri, "Chat", listOf("Alex")
        )

        assertTrue(key.startsWith("instagram:"))
        assertTrue(!key.contains(sourceUri))
    }

    @Test
    fun rejectsMissingSourceIdentityInsteadOfFallingBackToUnsafeTitleMatching() {
        assertTrue(
            runCatching {
                MetaConversationIdentityPolicy.createConversationKey(
                    "Instagram", " ", "Same title", listOf("Alex", "Raghu")
                )
            }.isFailure
        )
    }
}
