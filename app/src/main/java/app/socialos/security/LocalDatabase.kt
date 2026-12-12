package app.socialos.security

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.socialos.data.MessageDao
import app.socialos.data.SocialMessage
import net.sqlcipher.database.SupportFactory

@Database(entities = [SocialMessage::class], version = 2, exportSchema = false)
abstract class SocialDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
}

object LocalDatabase {
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE social_messages ADD COLUMN isOutgoing INTEGER NOT NULL DEFAULT 0")
            database.execSQL("DELETE FROM social_messages WHERE id NOT IN (SELECT MIN(id) FROM social_messages GROUP BY conversationKey, receivedAt, sender, body)")
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_social_messages_conversationKey_receivedAt_sender_body ON social_messages(conversationKey, receivedAt, sender, body)")
        }
    }

    @Volatile private var instance: SocialDatabase? = null

    fun get(context: Context): SocialDatabase = instance ?: synchronized(this) {
        instance ?: run {
            val passphrase = DatabaseKeyStore.getOrCreatePassphrase(context)
            val factory = SupportFactory(passphrase)
            Room.databaseBuilder(context.applicationContext, SocialDatabase::class.java, "phoenixos.db")
                .openHelperFactory(factory)
                .addMigrations(MIGRATION_1_2)
                .build()
                .also { instance = it }
        }
    }
}
