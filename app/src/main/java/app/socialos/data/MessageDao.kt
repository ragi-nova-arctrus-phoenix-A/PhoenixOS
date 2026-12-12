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

    @Query("SELECT * FROM social_messages WHERE conversationKey = :key ORDER BY receivedAt ASC")
    suspend fun messagesForConversation(key: String): List<SocialMessage>

    @Query("SELECT * FROM social_messages WHERE conversationKey = :key ORDER BY receivedAt DESC LIMIT 60")
    suspend fun recentMessagesForConversation(key: String): List<SocialMessage>

    /** Bounded recent window used only after the user chooses a conversation for local context. */
    @Query("SELECT * FROM social_messages WHERE conversationKey = :key ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun contextMessages(key: String, limit: Int): List<SocialMessage>

    /** Searches message bodies only inside the conversation the user opened; results are bounded. */
    @Query("""
        SELECT * FROM social_messages
        WHERE conversationKey = :key AND body LIKE '%' || :query || '%'
        ORDER BY receivedAt DESC
        LIMIT 100
    """)
    suspend fun searchMessagesInConversation(key: String, query: String): List<SocialMessage>

    @Query("SELECT COUNT(*) FROM social_messages WHERE conversationKey = :key")
    suspend fun countForConversation(key: String): Int
}
