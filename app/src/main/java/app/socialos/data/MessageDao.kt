package app.socialos.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: SocialMessage): Long

    @Query("""
        SELECT id FROM social_messages
        WHERE conversationKey = :conversationKey
          AND receivedAt = :receivedAt
          AND sender = :sender
          AND body = :body
        LIMIT 1
    """)
    suspend fun findId(conversationKey: String, receivedAt: Long, sender: String, body: String): Long?

    @Query("SELECT sender AS senderLabel, COUNT(*) AS messageCount FROM social_messages WHERE conversationKey = :key GROUP BY sender")
    suspend fun senderCounts(key: String): List<SenderMessageCount>

    @Query("SELECT * FROM social_messages ORDER BY receivedAt DESC LIMIT 100")
    suspend fun latest(): List<SocialMessage>

    /** User-authored messages only; bounded to keep local analysis lightweight. */
    @Query("SELECT * FROM social_messages WHERE isOutgoing = 1 ORDER BY receivedAt DESC LIMIT 5000")
    suspend fun outgoingForStyleAnalysis(): List<SocialMessage>

    /** Baseline excludes the conversation currently being checked to reduce self-contamination. */
    @Query("SELECT * FROM social_messages WHERE isOutgoing = 1 AND conversationKey != :conversationKey ORDER BY receivedAt DESC LIMIT 5000")
    suspend fun outgoingForStyleAnalysisExcluding(conversationKey: String): List<SocialMessage>

    @Query("SELECT * FROM social_messages WHERE conversationKey = :conversationKey AND isOutgoing = 1 ORDER BY receivedAt ASC LIMIT 2000")
    suspend fun outgoingMessagesForStyleCheck(conversationKey: String): List<SocialMessage>

    @Query("SELECT * FROM social_messages WHERE conversationKey = :key ORDER BY receivedAt ASC")
    suspend fun messagesForConversation(key: String): List<SocialMessage>

    @Query("SELECT * FROM social_messages WHERE conversationKey = :key ORDER BY receivedAt DESC LIMIT 60")
    suspend fun recentMessagesForConversation(key: String): List<SocialMessage>

    /** Bounded recent window used only after the user chooses a conversation for local context. */
    @Query("SELECT * FROM social_messages WHERE conversationKey = :key ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun contextMessages(key: String, limit: Int): List<SocialMessage>

    /**
     * Retrieves only the selected person's explicitly linked sender messages and
     * the user's outgoing messages from those same conversations. This creates a
     * cross-chat personal thread without guessing identities or mixing in other
     * group participants. Self aliases are never treated as the selected person.
     */
    @Query("""
        SELECT DISTINCT m.* FROM social_messages m
        WHERE m.conversationKey IN (
            SELECT l.conversationKey
            FROM participant_contact_links l
            LEFT JOIN participant_aliases a
              ON a.conversationKey = l.conversationKey
             AND a.senderLabel = l.senderLabel
            WHERE l.contactId = :contactId
              AND COALESCE(a.isSelf, 0) = 0
        )
        AND (
            m.isOutgoing = 1
            OR EXISTS (
                SELECT 1 FROM participant_contact_links personLink
                LEFT JOIN participant_aliases personAlias
                  ON personAlias.conversationKey = personLink.conversationKey
                 AND personAlias.senderLabel = personLink.senderLabel
                WHERE personLink.conversationKey = m.conversationKey
                  AND personLink.senderLabel = m.sender
                  AND personLink.contactId = :contactId
                  AND COALESCE(personAlias.isSelf, 0) = 0
            )
        )
        ORDER BY m.receivedAt DESC
        LIMIT :limit
    """)
    suspend fun contextMessagesForContact(contactId: String, limit: Int): List<SocialMessage>

    /** Searches message bodies only inside the conversation the user opened; results are bounded. */
    @Query("""
        SELECT * FROM social_messages
        WHERE conversationKey = :key AND body LIKE '%' || :query || '%'
        ORDER BY receivedAt DESC
        LIMIT 100
    """)
    suspend fun searchMessagesInConversation(key: String, query: String): List<SocialMessage>

    @Query("SELECT * FROM social_messages WHERE id IN (:messageIds)")
    suspend fun messagesByIds(messageIds: List<Long>): List<SocialMessage>

    /** Ascending bounded batches used by the resumable full-history indexer. */
    @Query("""
        SELECT * FROM social_messages
        WHERE conversationKey = :key AND id > :afterId
        ORDER BY id ASC
        LIMIT :limit
    """)
    suspend fun messagesAfterIdForIndexing(key: String, afterId: Long, limit: Int): List<SocialMessage>

    @Query("SELECT COUNT(*) FROM social_messages WHERE conversationKey = :key")
    suspend fun countForConversation(key: String): Int
}
