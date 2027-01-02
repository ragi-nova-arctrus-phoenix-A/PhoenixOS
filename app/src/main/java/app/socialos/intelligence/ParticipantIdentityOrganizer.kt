package app.socialos.intelligence

import android.content.Context
import app.socialos.data.ContactIdentity
import app.socialos.data.ParticipantContactLink
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import java.util.UUID

/**
 * Import-time People organisation. A sender gets a provisional card automatically;
 * only unique exact phone/email evidence may attach it to an existing person without review.
 */
internal object ParticipantIdentityOrganizer {
    suspend fun organizeConversation(context: Context, conversationKey: String) {
        if (conversationKey.isBlank()) return
        val appContext = context.applicationContext
        val snapshot = DatabaseAccess.scope.withAccess {
            val dao = LocalDatabase.get(appContext).archiveDao()
            dao.contacts() to dao.participantCandidates()
        }
        val plan = planParticipantIdentityOrganization(conversationKey, snapshot.second, snapshot.first)
        val now = System.currentTimeMillis()

        plan.automaticGroups
            .filter { group -> group.candidates.any { it.conversationKey == conversationKey } }
            .forEach { group ->
                val contactId = group.matchingContactId ?: return@forEach
                val links = group.candidates.map { candidate ->
                    ParticipantContactLink(
                        conversationKey = candidate.conversationKey,
                        senderLabel = candidate.senderLabel,
                        contactId = contactId,
                        linkedAt = now,
                        confirmation = "auto_exact_identifier"
                    )
                }
                DatabaseAccess.scope.withAccess {
                    LocalDatabase.get(appContext).archiveDao().confirmParticipantContactLinks(links)
                }
            }

        if (plan.provisionalCandidates.isNotEmpty()) {
            DatabaseAccess.scope.withAccess {
                val dao = LocalDatabase.get(appContext).archiveDao()
                plan.provisionalCandidates.forEach { candidate ->
                    val contactId = UUID.randomUUID().toString()
                    dao.createContactAndLinkParticipants(
                        ContactIdentity(
                            contactId = contactId,
                            displayName = candidate.senderLabel.trim(),
                            createdAt = now,
                            updatedAt = now
                        ),
                        listOf(
                            ParticipantContactLink(
                                conversationKey = candidate.conversationKey,
                                senderLabel = candidate.senderLabel,
                                contactId = contactId,
                                linkedAt = now,
                                confirmation = "auto_imported_sender"
                            )
                        )
                    )
                }
            }
        }
    }
}
