package app.socialos.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface MessageDao {
    @Insert
    suspend fun insert(message: SocialMessage)

    @Query("SELECT * FROM social_messages ORDER BY receivedAt DESC LIMIT 100")
    suspend fun latest(): List<SocialMessage>
}
