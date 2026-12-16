package app.socialos

import app.socialos.data.ContactSourceImport
import java.util.Locale

internal data class PersonPlatformCoverage(
    val platform: String,
    val sourceFileCount: Int
)

internal fun summarizePersonPlatformCoverage(
    sources: List<ContactSourceImport>
): List<PersonPlatformCoverage> {
    return sources
        .filter { it.platform.isNotBlank() }
        .groupBy { it.platform.trim().lowercase(Locale.ROOT) }
        .map { (_, records) ->
            val displayPlatform = records.map { it.platform.trim() }
                .firstOrNull { it.firstOrNull()?.isUpperCase() == true }
                ?: records.first().platform.trim()
            PersonPlatformCoverage(
                platform = displayPlatform,
                sourceFileCount = records.map { it.importId }.filter { it.isNotBlank() }.distinct().size
            )
        }
        .filter { it.sourceFileCount > 0 }
        .sortedBy { it.platform.lowercase(Locale.ROOT) }
}
