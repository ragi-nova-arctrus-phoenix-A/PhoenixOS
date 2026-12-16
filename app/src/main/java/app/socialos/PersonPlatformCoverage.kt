package app.socialos

import app.socialos.data.ContactSourceImport
import java.util.Locale

internal data class PersonPlatformCoverage(
    val platform: String,
    val sourceFileCount: Int,
    val exportedMessageCount: Int,
    val latestImportAt: Long
)

internal fun filterPersonImportSources(
    sources: List<ContactSourceImport>,
    platform: String?
): List<ContactSourceImport> {
    if (platform.isNullOrBlank() || platform.equals("All", ignoreCase = true)) return sources
    return sources.filter { it.platform.trim().equals(platform.trim(), ignoreCase = true) }
}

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
            val uniqueImports = records.filter { it.importId.isNotBlank() }.distinctBy { it.importId }
            PersonPlatformCoverage(
                platform = displayPlatform,
                sourceFileCount = uniqueImports.size,
                exportedMessageCount = uniqueImports.sumOf { it.messageCount.coerceAtLeast(0) },
                latestImportAt = uniqueImports.maxOfOrNull { it.importedAt } ?: 0L
            )
        }
        .filter { it.sourceFileCount > 0 }
        .sortedBy { it.platform.lowercase(Locale.ROOT) }
}
