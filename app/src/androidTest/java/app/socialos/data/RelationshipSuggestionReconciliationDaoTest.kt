package app.socialos.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.socialos.security.DatabaseAccess
import app.socialos.security.LocalDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RelationshipSuggestionReconciliationDaoTest {
    @Test
    fun reconciliationRefreshesSameSuggestionAndWithdrawsContradictedHypothesis() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "relationship-reconcile-${UUID.randomUUID()}.db"
        var openedDatabase: app.socialos.security.SocialDatabase? = null
        try {
            val db = DatabaseAccess.scope.withAccess {
                LocalDatabase.get(context, databaseName).also {
                    openedDatabase = it
                    it.openHelper.writableDatabase
                }
            }
            val archive = db.archiveDao()
            val messages = db.messageDao()
            lateinit var mappingSnapshot: List<LinkedParticipant>
            lateinit var evidence: List<RelationshipSuggestionEvidence>
            var firstId = 0L
            var secondId = 0L
            val suggestionId = "suggestion-stable-id"

            DatabaseAccess.scope.withAccess {
                archive.createContact(ContactIdentity("person-a", "Alex", 1L, 1L))
                archive.createContact(ContactIdentity("person-b", "Sam", 1L, 1L))
                archive.upsertConversation("chat-a", "WhatsApp", "Alex chat", 1L, 1L)
                archive.upsertConversation("chat-b", "WhatsApp", "Sam chat", 1L, 1L)
                archive.saveAliases(listOf(
                    ParticipantAlias("chat-a", "Alex", false, 1L),
                    ParticipantAlias("chat-b", "Sam", false, 1L)
                ))
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-a", "Alex", "person-a", 1L))
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-b", "Sam", "person-b", 1L))

                firstId = messages.insert(
                    SocialMessage(platform = "WhatsApp", sender = "Alex", body = "Sam and I planned the project together.", receivedAt = 10L, conversationKey = "chat-a")
                )
                secondId = messages.insert(
                    SocialMessage(platform = "WhatsApp", sender = "Sam", body = "Alex and I completed the project.", receivedAt = 20L, conversationKey = "chat-b")
                )
                assertTrue(firstId > 0L)
                assertTrue(secondId > 0L)
                mappingSnapshot = archive.linkedParticipants()
                archive.saveRelationshipAnalysisState(
                    RelationshipAnalysisState("__phoenix_relationship_pair_scan_all__", 1L, 35L)
                )
                archive.saveRelationshipAnalysisState(
                    RelationshipAnalysisState("__phoenix_relationship_pair_window_all__", 24L, 35L)
                )
                archive.saveRelationshipAnalysisState(
                    RelationshipAnalysisState("__phoenix_relationship_reconciliation_all__", 1L, 35L)
                )
                assertTrue(archive.relationshipAnalysisCursor("__phoenix_relationship_pair_scan_all__") == 1L)
                assertTrue(archive.relationshipAnalysisCursor("__phoenix_relationship_pair_window_all__") == 24L)
                assertTrue(archive.relationshipAnalysisCursor("__phoenix_relationship_reconciliation_all__") == 1L)
                archive.createContact(ContactIdentity("person-c", "Taylor", 1L, 1L))
                archive.upsertConversation("chat-c", "Telegram", "Taylor chat", 1L, 1L)
                archive.saveAliases(listOf(ParticipantAlias("chat-c", "Taylor", false, 1L)))
                archive.confirmParticipantContactLink(ParticipantContactLink("chat-c", "Taylor", "person-c", 1L))
                mappingSnapshot = archive.linkedParticipants()
                assertTrue(archive.relationshipAnalysisCursor("__phoenix_relationship_pair_scan_all__") == null)
                assertTrue(archive.relationshipAnalysisCursor("__phoenix_relationship_pair_window_all__") == null)
                assertTrue(archive.relationshipAnalysisCursor("__phoenix_relationship_reconciliation_all__") == null)
                assertEquals(setOf(firstId, secondId), archive.oldestRelationshipMessagesForPeople(listOf("person-a", "person-b"), 8).map { it.id }.toSet())
                assertEquals(setOf(firstId, secondId), archive.recentRelationshipMessagesForPeople(listOf("person-a", "person-b"), 8).map { it.id }.toSet())
                assertEquals(2, archive.countRelationshipMessagesForPeople(listOf("person-a", "person-b")))
                assertEquals(setOf(firstId, secondId), archive.relationshipMessageWindowForPeople(listOf("person-a", "person-b"), 8, 0).map { it.id }.toSet())
                evidence = listOf(
                    RelationshipSuggestionEvidence(suggestionId, firstId, "chat-a", "person-a", "Alex", 10L),
                    RelationshipSuggestionEvidence(suggestionId, secondId, "chat-b", "person-b", "Sam", 20L)
                )
                assertTrue(archive.savePendingRelationshipSuggestion(
                    RelationshipSuggestion(
                        suggestionId = suggestionId,
                        personAId = "person-a",
                        personBId = "person-b",
                        relationshipLabel = "Project collaborators",
                        rationale = "SUPPORT: shared project; ALTERNATIVE: temporary task; UNCERTAINTY: current status.",
                        status = "pending",
                        createdAt = 30L,
                        reviewedAt = null
                    ),
                    evidence
                ))
                val attributedPreviews = archive.relationshipSuggestionEvidencePreviews(suggestionId)
                assertEquals(2, attributedPreviews.size)
                assertEquals("Alex", attributedPreviews.first().authorName)
                assertEquals("Alex chat", attributedPreviews.first().conversationLabel)
                assertEquals("Alex", attributedPreviews.first().senderLabel)
                assertEquals("Sam", attributedPreviews.last().authorName)
                assertEquals("Sam chat", attributedPreviews.last().conversationLabel)
            }

            val updated = DatabaseAccess.scope.withAccess {
                archive.reconcileRelationshipSuggestion(
                    suggestionId = suggestionId,
                    label = "Former project collaborators",
                    rationale = "Updated after checking newer archive messages: SUPPORT: completed project; ALTERNATIVE: no ongoing contact; UNCERTAINTY: current relationship unknown.",
                    evidence = evidence,
                    reviewedAt = 40L,
                    expectedMappings = mappingSnapshot
                )
            }
            assertTrue(updated)
            assertEquals("Former project collaborators", DatabaseAccess.scope.withAccess {
                archive.relationshipSuggestion(suggestionId)?.relationshipLabel
            })

            val withdrawn = DatabaseAccess.scope.withAccess {
                archive.withdrawContradictedRelationshipSuggestion(suggestionId, 50L, mappingSnapshot)
            }
            assertTrue(withdrawn)
            assertEquals("stale", DatabaseAccess.scope.withAccess {
                archive.relationshipSuggestion(suggestionId)?.status
            })
            assertFalse(DatabaseAccess.scope.withAccess {
                archive.pendingRelationshipSuggestions(20).any { it.suggestionId == suggestionId }
            })

            val reactivated = DatabaseAccess.scope.withAccess {
                archive.reconcileRelationshipSuggestion(
                    suggestionId = suggestionId,
                    label = "Project collaborators",
                    rationale = "Updated after new evidence: SUPPORT: renewed joint project; ALTERNATIVE: temporary coordination; UNCERTAINTY: friendship not established.",
                    evidence = evidence,
                    reviewedAt = 60L,
                    expectedMappings = mappingSnapshot
                )
            }
            assertTrue(reactivated)
            assertEquals("pending", DatabaseAccess.scope.withAccess {
                archive.relationshipSuggestion(suggestionId)?.status
            })
            assertEquals(1, DatabaseAccess.scope.withAccess {
                archive.relationshipSuggestionPairCount("person-a", "person-b")
            })
            assertEquals(2, DatabaseAccess.scope.withAccess {
                archive.relationshipSuggestionEvidence(suggestionId).size
            })

            val thirdId = DatabaseAccess.scope.withAccess {
                messages.insert(
                    SocialMessage(platform = "WhatsApp", sender = "Taylor", body = "Alex and I also worked on a separate task.", receivedAt = 25L, conversationKey = "chat-c")
                )
            }
            assertTrue(thirdId > 0L)
            val secondSuggestionId = "second-pair-suggestion"
            val secondEvidence = listOf(
                RelationshipSuggestionEvidence(secondSuggestionId, firstId, "chat-a", "person-a", "Alex", 10L),
                RelationshipSuggestionEvidence(secondSuggestionId, thirdId, "chat-c", "person-c", "Taylor", 25L)
            )
            assertTrue(DatabaseAccess.scope.withAccess {
                archive.savePendingRelationshipSuggestion(
                    RelationshipSuggestion(
                        suggestionId = secondSuggestionId,
                        personAId = "person-a",
                        personBId = "person-c",
                        relationshipLabel = "Task collaborators",
                        rationale = "SUPPORT: shared task; ALTERNATIVE: temporary coordination; UNCERTAINTY: wider relationship unknown.",
                        status = "pending",
                        createdAt = 70L,
                        reviewedAt = null
                    ),
                    secondEvidence
                )
            })
            assertEquals(2, DatabaseAccess.scope.withAccess {
                archive.countRelationshipSuggestionsForReconciliation()
            })
            val firstQueuePage = DatabaseAccess.scope.withAccess {
                archive.relationshipSuggestionsForReconciliation(limit = 1, offset = 0)
            }
            val secondQueuePage = DatabaseAccess.scope.withAccess {
                archive.relationshipSuggestionsForReconciliation(limit = 1, offset = 1)
            }
            assertEquals(suggestionId, firstQueuePage.single().suggestionId)
            assertEquals(secondSuggestionId, secondQueuePage.single().suggestionId)

            val savedQueueCursor = DatabaseAccess.scope.withAccess {
                archive.saveRelationshipAnalysisStateIfMappingsUnchanged(
                    RelationshipAnalysisState("__phoenix_relationship_reconciliation_all__", 1L, 110L),
                    mappingSnapshot
                )
            }
            assertTrue(savedQueueCursor)
            val rejectedStaleQueueCursor = DatabaseAccess.scope.withAccess {
                archive.saveRelationshipAnalysisStateIfMappingsUnchanged(
                    RelationshipAnalysisState("__phoenix_relationship_reconciliation_all__", 0L, 120L),
                    emptyList()
                )
            }
            assertFalse(rejectedStaleQueueCursor)
            assertEquals(1L, DatabaseAccess.scope.withAccess {
                archive.relationshipAnalysisCursor("__phoenix_relationship_reconciliation_all__")
            })
            // Reconciliation scheduling must not rewrite the user's creation/review ordering.
            assertEquals(60L, DatabaseAccess.scope.withAccess {
                archive.relationshipSuggestion(suggestionId)?.createdAt
            })
        } finally {
            if (openedDatabase != null) {
                DatabaseAccess.scope.withMaintenance { LocalDatabase.closeForMaintenance() }
            }
            context.deleteDatabase(databaseName)
        }
    }
}
