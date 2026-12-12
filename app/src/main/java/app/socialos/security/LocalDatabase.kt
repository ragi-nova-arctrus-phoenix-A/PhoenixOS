package app.socialos.security

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import app.socialos.data.MessageDao
import app.socialos.data.SocialMessage
import net.sqlcipher.database.SupportFactory

@Database(entities = [SocialMessage::class], version = 1, exportSchema = false)
abstract class SocialDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
}

object LocalDatabase {
    @Volatile private var instance: SocialDatabase? = null
    fun get(context: Context): SocialDatabase = instance ?: synchronized(this) {
        instance ?: run {
            val passphrase = DatabaseKeyStore.getOrCreatePassphrase(context)
            val factory = SupportFactory(passphrase)
            Room.databaseBuilder(context.applicationContext, SocialDatabase::class.java,
                "phoenixos.db").openHelperFactory(factory).build().also { instance = it }
        }
    }
}
