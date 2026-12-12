package app.socialos.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ArchiveDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImport(record: SourceImport): Long

    @Query("""
        INSERT INTO conversations (conversationKey, platform, displayLabel, firstImportedAt, lastImportedAt)
        VALUES (:conversationKey, :platform, :displayLabel, :firstImportedAt, :lastImportedAt)
        ON CONFLICT(conversationKey) DO UPDATE SET
            displayLabel = excluded.displayLabel,
            lastImportedAt = excluded.lastImportedAt
    """)
    suspend fun upsertConversation(
        conversationKey: String,
        platform: String,
        displayLabel: String,
        firstImportedAt: Long,
        lastImportedAt: Long
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParticipants(participants: List<ConversationParticipant>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveIdentity(identity: UserIdentity)

    @Query("SELECT * FROM user_identity WHERE id = 1 LIMIT 1")
    suspend fun identity(): UserIdentity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAliases(aliases: List<ParticipantAlias>)

    @Query("SELECT * FROM participant_aliases WHERE conversationKey = :conversationKey")
    suspend fun aliasesForConversation(conversationKey: String): List<ParticipantAlias>

    @Query("SELECT * FROM source_imports ORDER BY importedAt DESC")
    suspend fun imports(): List<SourceImport>

    @Query("SELECT * FROM conversations ORDER BY lastImportedAt DESC")
    suspend fun conversations(): List<ArchivedConversation>

    /** Exact participant-set matches are suggestions only; the user must confirm before merging. */
    @Query("""
        SELECT c.* FROM conversations c
        INNER JOIN conversation_participants p ON p.conversationKey = c.conversationKey
        WHERE c.platform = :platform
        GROUP BY c.conversationKey
        HAVING COUNT(DISTINCT p.senderLabel) = :participantCount
           AND SUM(CASE WHEN p.senderLabel IN (:senderLabels) THEN 1 ELSE 0 END) = :participantCount
        ORDER BY c.lastImportedAt DESC
    """)
    suspend fun matchingConversations(platform: String, senderLabels: List<String>, participantCount: Int): List<ArchivedConversation>

    @Query("SELECT * FROM conversation_participants WHERE conversationKey = :key")
    suspend fun participants(key: String): List<ConversationParticipant>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun linkMessageSource(link: MessageSource)

    @Query("SELECT COUNT(*) FROM source_imports WHERE contentHash = :hash")
    suspend fun hasImport(hash: String): Int

    // These records are created only through explicit user confirmation.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun createContact(contact: ContactIdentity): Long

    @Query("""
        SELECT * FROM contact_identities
        WHERE contactId NOT IN (
            SELECT l.contactId
            FROM participant_contact_links l
            INNER JOIN participant_aliases a
              ON a.conversationKey = l.conversationKey
             AND a.senderLabel = l.senderLabel
            WHERE a.isSelf = 1
        )
        ORDER BY displayName COLLATE NOCASE
    """)
    suspend fun contacts(): List<ContactIdentity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun confirmParticipantContactLink(link: ParticipantContactLink)

    @Query("""
        SELECT l.conversationKey AS conversationKey,
               c.displayLabel AS conversationLabel,
               l.senderLabel AS senderLabel,
               l.contactId AS contactId,
               p.displayName AS contactName,
               l.linkedAt AS linkedAt
        FROM participant_contact_links l
        INNER JOIN conversations c ON c.conversationKey = l.conversationKey
        INNER JOIN contact_identities p ON p.contactId = l.contactId
        LEFT JOIN participant_aliases a
          ON a.conversationKey = l.conversationKey AND a.senderLabel = l.senderLabel
        WHERE COALESCE(a.isSelf, 0) = 0
        ORDER BY p.displayName COLLATE NOCASE, c.displayLabel COLLATE NOCASE
    """)
    suspend fun linkedParticipants(): List<LinkedParticipant>

    @Query("SELECT * FROM participant_contact_links WHERE conversationKey = :conversationKey AND senderLabel = :senderLabel LIMIT 1")
    suspend fun contactLinkForParticipant(conversationKey: String, senderLabel: String): ParticipantContactLink?

    @Query("DELETE FROM participant_contact_links WHERE conversationKey = :conversationKey AND senderLabel = :senderLabel")
    suspend fun unlinkParticipant(conversationKey: String, senderLabel: String)

    @Query("UPDATE contact_identities SET displayName = :displayName, updatedAt = :updatedAt WHERE contactId = :contactId")
    suspend fun renameContact(contactId: String, displayName: String, updatedAt: Long)

    @Query("UPDATE contact_identities SET avatarKey = :avatarKey, updatedAt = :updatedAt WHERE contactId = :contactId")
    suspend fun updateContactAvatar(contactId: String, avatarKey: String, updatedAt: Long)

    @Query("DELETE FROM participant_contact_links WHERE contactId = :contactId")
    suspend fun deleteLinksForContact(contactId: String)

    @Query("DELETE FROM contact_identities WHERE contactId = :contactId")
    suspend fun deleteContact(contactId: String)

    @Query("""
        SELECT p.conversationKey AS conversationKey,
               c.displayLabel AS conversationLabel,
               p.senderLabel AS senderLabel,
               p.messageCount AS messageCount,
               l.contactId AS linkedContactId,
               ci.displayName AS linkedContactName
        FROM conversation_participants p
        INNER JOIN conversations c ON c.conversationKey = p.conversationKey
        LEFT JOIN participant_contact_links l
          ON l.conversationKey = p.conversationKey AND l.senderLabel = p.senderLabel
        LEFT JOIN contact_identities ci ON ci.contactId = l.contactId
        LEFT JOIN participant_aliases a
          ON a.conversationKey = p.conversationKey AND a.senderLabel = p.senderLabel
        WHERE COALESCE(a.isSelf, 0) = 0
        ORDER BY c.displayLabel COLLATE NOCASE, p.senderLabel COLLATE NOCASE
    """)
    suspend fun participantCandidates(): List<ParticipantCandidate>

    @Query("""
        SELECT c.displayLabel AS conversationLabel,
               m.sender AS sender,
               m.body AS body,
               m.receivedAt AS receivedAt,
               m.isOutgoing AS isOutgoing
        FROM social_messages m
        INNER JOIN participant_contact_links l
          ON l.conversationKey = m.conversationKey
         AND l.senderLabel = m.sender
        INNER JOIN conversations c ON c.conversationKey = m.conversationKey
        LEFT JOIN participant_aliases a
          ON a.conversationKey = l.conversationKey
         AND a.senderLabel = l.senderLabel
        WHERE l.contactId = :contactId
          AND COALESCE(a.isSelf, 0) = 0
        ORDER BY m.receivedAt DESC
        LIMIT 20
    """)
    suspend fun recentMessagesForContact(contactId: String): List<ContactMessagePreview>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRelationshipLink(link: RelationshipLink)

    @Query("SELECT * FROM relationship_links ORDER BY createdAt DESC")
    suspend fun relationshipLinks(): List<RelationshipLink>

    @Query("DELETE FROM relationship_links WHERE personAId = :personAId AND personBId = :personBId")
    suspend fun deleteRelationshipLink(personAId: String, personBId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePersonInsight(insight: PersonInsight)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addPersonInsightEvidence(evidence: PersonInsightEvidence)

    @Query("SELECT * FROM person_insights WHERE contactId = :contactId AND status = 'active' ORDER BY updatedAt DESC")
    suspend fun activePersonInsights(contactId: String): List<PersonInsight>

    @Query("SELECT * FROM person_insight_evidence WHERE insightId = :insightId ORDER BY observedAt DESC")
    suspend fun evidenceForInsight(insightId: String): List<PersonInsightEvidence>

    @Query("UPDATE person_insights SET status = :status, statement = :statement, updatedAt = :updatedAt WHERE insightId = :insightId")
    suspend fun reviewPersonInsight(insightId: String, status: String, statement: String, updatedAt: Long)

    @Query("DELETE FROM person_insights WHERE insightId = :insightId")
    suspend fun deletePersonInsight(insightId: String)
}
