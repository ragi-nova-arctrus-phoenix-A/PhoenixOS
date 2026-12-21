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

        val declarations = Regex(
            """<uses-permission(?:-sdk-23)?\b([^>]*)>"""
        ).findAll(manifest).map { it.groupValues[1] }.toList()
        val activeDeclarations = declarations.filterNot { attributes ->
            Regex("""tools:node\s*=\s*["']remove["']""").containsMatchIn(attributes)
        }
        val internetRemovalExists = declarations.any { attributes ->
            Regex("""android:name\s*=\s*["']android.permission.INTERNET["']""").containsMatchIn(attributes) &&
                Regex("""tools:node\s*=\s*["']remove["']""").containsMatchIn(attributes)
        }
        assertTrue(
            "Transitive INTERNET permission must be explicitly removed",
            internetRemovalExists
        )
        networkPermissions.forEach { permission ->
            val declaration = Regex(
                """android:name\s*=\s*["']$permission["']"""
            )
            assertFalse(
                "Strictly local app must not request $permission",
                activeDeclarations.any(declaration::containsMatchIn)
            )
        }
    }

    @Test
    fun appDisablesBackupAndCleartextTraffic() {
        val manifest = manifestText()
        assertTrue(
            "App data backup must remain disabled",
            Regex("""android:allowBackup\s*=\s*"false"""").containsMatchIn(manifest)
        )
        assertTrue(
            "Cleartext network traffic must remain disabled",
            Regex("""android:usesCleartextTraffic\s*=\s*"false"""").containsMatchIn(manifest)
        )
    }
}
