package app.socialos.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.ForeignKey
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: SocialMessage): Long

    /** Applies an explicit self-sender correction to messages imported before identity was selected. */
    @Query("UPDATE social_messages SET isOutgoing = 1 WHERE conversationKey = :conversationKey AND sender = :sender")
    suspend fun markSenderOutgoing(conversationKey: String, sender: String): Int

    /** Reverses a previous self-sender correction when the user explicitly selects a different sender. */
    @Query("UPDATE social_messages SET isOutgoing = 0 WHERE conversationKey = :conversationKey AND sender = :sender")
    suspend fun markSenderIncoming(conversationKey: String, sender: String): Int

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

    /** Candidate rows for reconciling a WhatsApp message whose attachment filename changed. */
    @Query("SELECT * FROM social_messages WHERE conversationKey = :conversationKey AND receivedAt = :receivedAt AND sender = :sender ORDER BY id ASC LIMIT 100")
    suspend fun messagesAtTimestampBySender(conversationKey: String, receivedAt: Long, sender: String): List<SocialMessage>

    @Query("SELECT * FROM social_messages ORDER BY receivedAt DESC LIMIT 100")
    suspend fun latest(): List<SocialMessage>

    /** User-authored messages only; bounded to keep local analysis lightweight. */
    @Query("SELECT * FROM social_messages WHERE isOutgoing = 1 ORDER BY receivedAt DESC LIMIT 5000")
    suspend fun outgoingForStyleAnalysis(): List<SocialMessage>

    /** Messages explicitly approved by the user are the only source for the trusted baseline. */
    @Query("""
        SELECT m.* FROM social_messages m
        INNER JOIN writing_style_reviews r ON r.messageId = m.id
        WHERE m.isOutgoing = 1
          AND r.decision = 'approved'
          AND m.conversationKey != :conversationKey
        ORDER BY m.receivedAt DESC
        LIMIT 5000
    """)
    suspend fun trustedOutgoingForStyleAnalysisExcluding(conversationKey: String): List<SocialMessage>

    @Query("""
        SELECT m.* FROM social_messages m
        INNER JOIN writing_style_reviews r ON r.messageId = m.id
        WHERE m.isOutgoing = 1 AND r.decision = 'approved'
        ORDER BY m.receivedAt DESC
        LIMIT 5000
    """)
    suspend fun trustedOutgoingForStyleAnalysis(): List<SocialMessage>

    /** Fetch one bounded page plus one look-ahead row for the review queue. */
    @Query("""
        SELECT m.* FROM social_messages m
        LEFT JOIN writing_style_reviews r ON r.messageId = m.id
        WHERE m.isOutgoing = 1 AND r.messageId IS NULL
          AND TRIM(m.body) != ''
        ORDER BY m.receivedAt DESC, m.id DESC
        LIMIT 21
    """)
    suspend fun firstUnreviewedOutgoingStyleReviewPage(): List<SocialMessage>

    /** Cursor pagination remains stable when earlier rows are reviewed or removed. */
    @Query("""
        SELECT m.* FROM social_messages m
        LEFT JOIN writing_style_reviews r ON r.messageId = m.id
        WHERE m.isOutgoing = 1 AND r.messageId IS NULL
          AND TRIM(m.body) != ''
          AND (m.receivedAt < :beforeReceivedAt
               OR (m.receivedAt = :beforeReceivedAt AND m.id < :beforeMessageId))
        ORDER BY m.receivedAt DESC, m.id DESC
        LIMIT 21
    """)
    suspend fun unreviewedOutgoingStyleReviewPageAfter(beforeReceivedAt: Long, beforeMessageId: Long): List<SocialMessage>

    @Query("""
        SELECT m.* FROM social_messages m
        INNER JOIN writing_style_reviews r ON r.messageId = m.id
        WHERE m.isOutgoing = 1
        ORDER BY r.reviewedAt DESC, m.id DESC
        LIMIT 30
    """)
    suspend fun recentlyReviewedOutgoingForStyleReview(): List<SocialMessage>

    @Query("SELECT * FROM writing_style_reviews")
    suspend fun writingStyleReviews(): List<WritingStyleReview>

    @Query("SELECT * FROM writing_style_profile_snapshot WHERE profileId = 1 LIMIT 1")
    suspend fun writingStyleProfileSnapshot(): WritingStyleProfileSnapshot?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveWritingStyleProfileSnapshot(snapshot: WritingStyleProfileSnapshot)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveWritingStyleReview(review: WritingStyleReview)

    @Query("DELETE FROM writing_style_reviews WHERE messageId = :messageId")
    suspend fun clearWritingStyleReview(messageId: Long)

    /** Applies a review decision and reads the resulting trusted baseline atomically. */
    @Transaction
    suspend fun updateWritingStyleReviewAndLoadTrustedBaseline(
        messageId: Long,
        decision: String?,
        reviewedAt: Long
    ): List<SocialMessage> {
        if (decision == null) {
            clearWritingStyleReview(messageId)
        } else {
            require(decision in setOf("approved", "rejected", "uncertain"))
            saveWritingStyleReview(WritingStyleReview(messageId, decision, reviewedAt))
        }
        return trustedOutgoingForStyleAnalysis()
    }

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

    /**
     * Stable keyset pages for full linked-person communication statistics.
     * Returns each persisted message once and excludes unlinked group participants.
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
        AND (
            :beforeReceivedAt IS NULL
            OR m.receivedAt < :beforeReceivedAt
            OR (m.receivedAt = :beforeReceivedAt AND m.id < :beforeMessageId)
        )
        ORDER BY m.receivedAt DESC, m.id DESC
        LIMIT :limit
    """)
    suspend fun contextMessagesForContactPage(
        contactId: String,
        limit: Int,
        beforeReceivedAt: Long?,
        beforeMessageId: Long?
    ): List<SocialMessage>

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

    /** Bounded body projection for archived insight history; avoids loading full message rows. */
    @Query("SELECT m.id, substr(m.body, 1, 500) AS body, m.receivedAt, length(m.body) AS bodyLength, m.sender, m.conversationKey, c.displayLabel AS conversationLabel FROM social_messages m LEFT JOIN conversations c ON c.conversationKey=m.conversationKey WHERE m.id IN (:messageIds)")
    suspend fun historyMessagePreviewsByIds(messageIds: List<Long>): List<InsightHistoryMessagePreview>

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
