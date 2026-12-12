package app.socialos.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: SocialMessage)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(messages: List<SocialMessage>)

    @Query("SELECT * FROM social_messages ORDER BY receivedAt DESC LIMIT 100")
    suspend fun latest(): List<SocialMessage>

    @Query("SELECT * FROM social_messages WHERE conversationKey = :key ORDER BY receivedAt ASC")
    suspend fun messagesForConversation(key: String): List<SocialMessage>

    @Query("SELECT COUNT(*) FROM social_messages WHERE conversationKey = :key")
    suspend fun countForConversation(key: String): Int
}
