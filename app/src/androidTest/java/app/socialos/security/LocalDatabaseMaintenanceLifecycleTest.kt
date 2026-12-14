package app.socialos.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class LocalDatabaseMaintenanceLifecycleTest {

    @Test
    fun exclusiveMaintenanceClosesRoomAndNextAccessOpensFreshInstance() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "maintenance-${UUID.randomUUID()}.db"
        val scope = DatabaseAccessScope(DatabaseMaintenanceGate(), Dispatchers.IO)
        var firstDatabase: SocialDatabase? = null

        try {
            val openedDatabase = scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    // Record the instance before opening so cleanup still closes it if open fails.
                    firstDatabase = it
                    it.openHelper.writableDatabase
                }
            }
            assertTrue(openedDatabase.isOpen)

            scope.withMaintenance {
                LocalDatabase.closeForMaintenance()
            }
            assertFalse(openedDatabase.isOpen)

            val reopenedDatabase = scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    it.openHelper.writableDatabase
                }
            }

            assertNotSame(firstDatabase, reopenedDatabase)
            assertTrue(reopenedDatabase.isOpen)
        } finally {
            if (firstDatabase != null) {
                scope.withMaintenance {
                    LocalDatabase.closeForMaintenance()
                }
            }
            // The unique file avoids touching the user's real phoenixos.db.
            context.deleteDatabase(databaseName)
        }
    }
}
