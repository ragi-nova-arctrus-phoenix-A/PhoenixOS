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
    platform: String?,
    query: String = ""
): List<ContactSourceImport> {
    val platformFiltered = if (platform.isNullOrBlank() || platform.equals("All", ignoreCase = true)) {
        sources
    } else {
        sources.filter { it.platform.trim().equals(platform.trim(), ignoreCase = true) }
    }
    val normalizedQuery = query.trim()
    if (normalizedQuery.isEmpty()) return platformFiltered
    return platformFiltered.filter { source ->
        sequenceOf(
            source.sourceLabel,
            source.platform,
            source.conversationLabel,
            source.senderLabel,
            source.importId
        ).any { it.contains(normalizedQuery, ignoreCase = true) }
    }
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
