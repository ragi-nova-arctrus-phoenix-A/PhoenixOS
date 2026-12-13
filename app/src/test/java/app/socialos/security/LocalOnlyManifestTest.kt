package app.socialos.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocalOnlyManifestTest {
    private fun manifestText(): String =
        File("src/main/AndroidManifest.xml").readText()

    @Test
    fun appDoesNotRequestInternetOrNetworkStatePermissions() {
        val manifest = manifestText()
        val networkPermissions = listOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE"
        )

        networkPermissions.forEach { permission ->
            val declaration = Regex(
                """<uses-permission\\b[^>]*android:name\\s*=\\s*["']$permission["']"""
            )
            assertFalse(
                "Strictly local app must not request $permission",
                declaration.containsMatchIn(manifest)
            )
        }
    }

    @Test
    fun appDisablesBackupAndCleartextTraffic() {
        val manifest = manifestText()
        assertTrue(
            "App data backup must remain disabled",
            Regex("""android:allowBackup\\s*=\\s*"false"""").containsMatchIn(manifest)
        )
        assertTrue(
            "Cleartext network traffic must remain disabled",
            Regex("""android:usesCleartextTraffic\\s*=\\s*"false"""").containsMatchIn(manifest)
        )
    }
}
