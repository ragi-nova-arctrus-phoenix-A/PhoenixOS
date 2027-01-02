package app.socialos.data
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import app.socialos.intelligence.PersonInsightUpdatePolicy
@Dao
interface ArchiveDao {
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun insertImport(record:SourceImport):Long
 @Query("""INSERT INTO conversations (conversationKey,platform,displayLabel,firstImportedAt,lastImportedAt) VALUES (:conversationKey,:platform,:displayLabel,:firstImportedAt,:lastImportedAt) ON CONFLICT(conversationKey) DO UPDATE SET displayLabel=excluded.displayLabel,lastImportedAt=excluded.lastImportedAt""")
 suspend fun upsertConversation(conversationKey:String,platform:String,displayLabel:String,firstImportedAt:Long,lastImportedAt:Long)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun upsertParticipants(participants:List<ConversationParticipant>)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveIdentity(identity:UserIdentity)
 @Query("SELECT * FROM user_identity WHERE id=1 LIMIT 1") suspend fun identity():UserIdentity?
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveAliases(aliases:List<ParticipantAlias>)
 @Query("SELECT * FROM participant_aliases WHERE conversationKey=:conversationKey") suspend fun aliasesForConversation(conversationKey:String):List<ParticipantAlias>
 @Query("SELECT * FROM source_imports ORDER BY importedAt DESC") suspend fun imports():List<SourceImport>
 @Query("SELECT * FROM source_imports WHERE conversationKey=:conversationKey ORDER BY importedAt DESC,sourceLabel COLLATE NOCASE") suspend fun importsForConversation(conversationKey:String):List<SourceImport>
 @Query("""SELECT s.importId AS importId,s.platform AS platform,s.sourceLabel AS sourceLabel,s.importedAt AS importedAt,s.messageCount AS messageCount,c.displayLabel AS conversationLabel,l.senderLabel AS senderLabel FROM source_imports s INNER JOIN participant_contact_links l ON l.conversationKey=s.conversationKey INNER JOIN conversations c ON c.conversationKey=s.conversationKey LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 ORDER BY s.importedAt DESC,s.sourceLabel COLLATE NOCASE,s.importId COLLATE NOCASE,l.senderLabel COLLATE NOCASE LIMIT :limit OFFSET :offset""")
 suspend fun contactImportSources(contactId:String,limit:Int,offset:Int):List<ContactSourceImport>
 @Query("""SELECT s.importId AS importId,s.platform AS platform,s.sourceLabel AS sourceLabel,s.importedAt AS importedAt,s.messageCount AS messageCount,c.displayLabel AS conversationLabel,l.senderLabel AS senderLabel FROM source_imports s INNER JOIN participant_contact_links l ON l.conversationKey=s.conversationKey INNER JOIN conversations c ON c.conversationKey=s.conversationKey LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND (:platform IS NULL OR TRIM(s.platform)=TRIM(:platform) COLLATE NOCASE) AND (:query='' OR INSTR(LOWER(s.sourceLabel),LOWER(:query))>0 OR INSTR(LOWER(s.platform),LOWER(:query))>0 OR INSTR(LOWER(c.displayLabel),LOWER(:query))>0 OR INSTR(LOWER(l.senderLabel),LOWER(:query))>0 OR INSTR(LOWER(s.importId),LOWER(:query))>0) ORDER BY s.importedAt DESC,s.sourceLabel COLLATE NOCASE,s.importId COLLATE NOCASE,l.senderLabel COLLATE NOCASE LIMIT :limit OFFSET :offset""")
 suspend fun searchContactImportSources(contactId:String,platform:String?,query:String,limit:Int,offset:Int):List<ContactSourceImport>
 @Query("""SELECT COUNT(*) FROM source_imports s INNER JOIN participant_contact_links l ON l.conversationKey=s.conversationKey INNER JOIN conversations c ON c.conversationKey=s.conversationKey LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND (:platform IS NULL OR TRIM(s.platform)=TRIM(:platform) COLLATE NOCASE) AND (:query='' OR INSTR(LOWER(s.sourceLabel),LOWER(:query))>0 OR INSTR(LOWER(s.platform),LOWER(:query))>0 OR INSTR(LOWER(c.displayLabel),LOWER(:query))>0 OR INSTR(LOWER(l.senderLabel),LOWER(:query))>0 OR INSTR(LOWER(s.importId),LOWER(:query))>0)""")
 suspend fun countContactImportSources(contactId:String,platform:String?,query:String):Int
 @Query("""SELECT DISTINCT TRIM(s.platform) FROM source_imports s INNER JOIN participant_contact_links l ON l.conversationKey=s.conversationKey INNER JOIN conversations c ON c.conversationKey=s.conversationKey LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND TRIM(s.platform)<>'' ORDER BY TRIM(s.platform) COLLATE NOCASE""")
 suspend fun contactImportPlatforms(contactId:String):List<String>
 @Query("SELECT * FROM conversations ORDER BY lastImportedAt DESC") suspend fun conversations():List<ArchivedConversation>
 @Query("UPDATE conversations SET firstImportedAt=(SELECT MIN(receivedAt) FROM social_messages WHERE conversationKey=:conversationKey),lastImportedAt=(SELECT MAX(receivedAt) FROM social_messages WHERE conversationKey=:conversationKey) WHERE conversationKey=:conversationKey AND EXISTS (SELECT 1 FROM social_messages WHERE conversationKey=:conversationKey)") suspend fun refreshConversationMessageBounds(conversationKey:String)
 @Query("""SELECT c.* FROM conversations c INNER JOIN conversation_participants p ON p.conversationKey=c.conversationKey WHERE c.platform=:platform GROUP BY c.conversationKey HAVING COUNT(DISTINCT p.senderLabel)=:participantCount AND SUM(CASE WHEN p.senderLabel IN (:senderLabels) THEN 1 ELSE 0 END)=:participantCount ORDER BY c.lastImportedAt DESC""")
 suspend fun matchingConversations(platform:String,senderLabels:List<String>,participantCount:Int):List<ArchivedConversation>
 @Query("SELECT * FROM conversation_participants WHERE conversationKey=:key") suspend fun participants(key:String):List<ConversationParticipant>
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun linkMessageSource(link:MessageSource)
 @Query("SELECT COUNT(*) FROM source_imports WHERE contentHash=:hash") suspend fun hasImport(hash:String):Int
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun createContact(contact:ContactIdentity):Long
 @Query("""INSERT INTO contact_identities (contactId,displayName,createdAt,updatedAt,avatarKey,phoneNumbers,emailAddresses,organization,notes) VALUES (:contactId,:displayName,:createdAt,:updatedAt,:avatarKey,:phoneNumbers,:emailAddresses,:organization,:notes) ON CONFLICT(contactId) DO UPDATE SET displayName=excluded.displayName,updatedAt=excluded.updatedAt,phoneNumbers=excluded.phoneNumbers,emailAddresses=excluded.emailAddresses,organization=excluded.organization,notes=excluded.notes""")
 suspend fun saveImportedContact(contactId:String,displayName:String,createdAt:Long,updatedAt:Long,avatarKey:String,phoneNumbers:String,emailAddresses:String,organization:String,notes:String)
 @Query("""INSERT INTO contact_identities (contactId,displayName,createdAt,updatedAt,avatarKey,phoneNumbers,emailAddresses,organization,notes) VALUES (:contactId,:displayName,:createdAt,:updatedAt,:avatarKey,:phoneNumbers,'','','Source: Telegram Desktop contacts-only export') ON CONFLICT(contactId) DO UPDATE SET displayName=excluded.displayName,updatedAt=excluded.updatedAt,phoneNumbers=excluded.phoneNumbers""")
 suspend fun saveTelegramImportedContact(contactId:String,displayName:String,createdAt:Long,updatedAt:Long,avatarKey:String,phoneNumbers:String)
 @Query("""SELECT * FROM contact_identities WHERE contactId NOT IN (SELECT l.contactId FROM participant_contact_links l INNER JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE a.isSelf=1) ORDER BY displayName COLLATE NOCASE""")
 suspend fun contacts():List<ContactIdentity>
 @Query("SELECT * FROM contact_identities WHERE contactId=:contactId LIMIT 1")
 suspend fun contactById(contactId:String):ContactIdentity?
 @Transaction suspend fun confirmParticipantContactLink(link:ParticipantContactLink) {
    insertParticipantContactLink(link)
    invalidateRelationshipAnalysisForConversation(link.conversationKey)
 }
 /** Confirms a reviewed group of sender aliases atomically, so a partial group is never left behind. */
 @Transaction
 suspend fun confirmParticipantContactLinks(links:List<ParticipantContactLink>):Boolean {
    if (links.isEmpty() || links.any { it.conversationKey.isBlank() || it.senderLabel.isBlank() || it.contactId.isBlank() }) return false
    val uniqueLinks = links.distinctBy { it.conversationKey to it.senderLabel }
    // A stale suggestion must never overwrite a link confirmed elsewhere after it was displayed.
    if (uniqueLinks.any { contactLinkForParticipant(it.conversationKey, it.senderLabel) != null }) return false
    uniqueLinks.forEach { insertParticipantContactLink(it) }
    uniqueLinks.map { it.conversationKey }.distinct().forEach { invalidateRelationshipAnalysisForConversation(it) }
    return true
 }
 /** Creates one canonical person and links the reviewed aliases in the same transaction. */
 @Transaction
 suspend fun createContactAndLinkParticipants(contact:ContactIdentity,links:List<ParticipantContactLink>):Boolean {
    if (contact.contactId.isBlank() || contact.displayName.isBlank() || links.isEmpty()) return false
    if (links.any { it.contactId != contact.contactId || it.conversationKey.isBlank() || it.senderLabel.isBlank() }) return false
    val uniqueLinks = links.distinctBy { it.conversationKey to it.senderLabel }
    if (uniqueLinks.any { contactLinkForParticipant(it.conversationKey, it.senderLabel) != null }) return false
    if (createContact(contact) == -1L) return false
    check(confirmParticipantContactLinks(uniqueLinks)) { "Participant links changed while the identity group was being saved." }
    return true
 }
 @Query("""SELECT l.conversationKey AS conversationKey,c.displayLabel AS conversationLabel,l.senderLabel AS senderLabel,l.contactId AS contactId,p.displayName AS contactName,l.linkedAt AS linkedAt FROM participant_contact_links l INNER JOIN conversations c ON c.conversationKey=l.conversationKey INNER JOIN contact_identities p ON p.contactId=l.contactId LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE COALESCE(a.isSelf,0)=0 ORDER BY p.displayName COLLATE NOCASE,c.displayLabel COLLATE NOCASE""")
 suspend fun linkedParticipants():List<LinkedParticipant>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun insertParticipantContactLink(link:ParticipantContactLink)
 @Query("DELETE FROM relationship_analysis_state WHERE conversationKey=:conversationKey") suspend fun resetRelationshipAnalysisCursor(conversationKey:String)
 @Query("DELETE FROM relationship_suggestions WHERE status IN ('pending','stale') AND suggestionId IN (SELECT suggestionId FROM relationship_suggestion_evidence WHERE conversationKey=:conversationKey)") suspend fun deleteUnconfirmedRelationshipSuggestionsForConversation(conversationKey:String)
 @Transaction suspend fun invalidateRelationshipAnalysisForConversation(conversationKey:String) {
    if (conversationKey.isBlank()) return
    deleteUnconfirmedRelationshipSuggestionsForConversation(conversationKey)
    resetRelationshipAnalysisCursor("__phoenix_relationship_analysis_all__")
    resetRelationshipAnalysisCursor("__phoenix_relationship_pair_scan_all__")
    resetRelationshipAnalysisCursor("__phoenix_relationship_pair_window_all__")
    resetRelationshipAnalysisCursor("__phoenix_relationship_reconciliation_all__")
 }
 @Query("SELECT DISTINCT l.contactId FROM participant_contact_links l LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.conversationKey=:conversationKey AND COALESCE(a.isSelf,0)=0 ORDER BY l.contactId") suspend fun linkedContactIdsForConversation(conversationKey:String):List<String>
 @Query("SELECT * FROM participant_contact_links WHERE conversationKey=:conversationKey AND senderLabel=:senderLabel LIMIT 1") suspend fun contactLinkForParticipant(conversationKey:String,senderLabel:String):ParticipantContactLink?
 @Query("DELETE FROM participant_contact_links WHERE conversationKey=:conversationKey AND senderLabel=:senderLabel") suspend fun unlinkParticipant(conversationKey:String,senderLabel:String)
 @Query("DELETE FROM person_insight_evidence WHERE insightId IN (SELECT insightId FROM person_insights WHERE contactId=:contactId) AND NOT EXISTS (SELECT 1 FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE m.id=person_insight_evidence.messageId AND m.conversationKey=person_insight_evidence.conversationKey AND l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0)")
 suspend fun deleteUnlinkedPersonInsightEvidence(contactId:String):Int
 @Query("DELETE FROM pending_person_insight_update_evidence WHERE insightId IN (SELECT insightId FROM person_insights WHERE contactId=:contactId) AND NOT EXISTS (SELECT 1 FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE m.id=pending_person_insight_update_evidence.messageId AND m.conversationKey=pending_person_insight_update_evidence.conversationKey AND l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0)")
 suspend fun deleteUnlinkedPendingInsightEvidence(contactId:String):Int
 @Query("UPDATE pending_person_insight_updates SET status='dismissed' WHERE status='pending' AND insightId IN (SELECT i.insightId FROM person_insights i WHERE i.contactId=:contactId) AND NOT EXISTS (SELECT 1 FROM pending_person_insight_update_evidence e WHERE e.insightId=pending_person_insight_updates.insightId)")
 suspend fun dismissProposalsWithoutLinkedEvidence(contactId:String):Int
 @Query("UPDATE person_insights SET status='evidence_unavailable',updatedAt=:updatedAt WHERE contactId=:contactId AND status='active' AND origin!='user_confirmed' AND NOT EXISTS (SELECT 1 FROM person_insight_evidence e WHERE e.insightId=person_insights.insightId)")
 suspend fun markObservedInsightsWithoutEvidence(contactId:String,updatedAt:Long):Int
 @Transaction suspend fun refreshPersonInsightsAfterIdentityChange(contactId:String,now:Long) {
    if (contactId.isBlank()) return
    deleteUnlinkedPersonInsightEvidence(contactId)
    deleteUnlinkedPendingInsightEvidence(contactId)
    dismissProposalsWithoutLinkedEvidence(contactId)
    markObservedInsightsWithoutEvidence(contactId,now)
    insertPersonInsightAnalysisWork(PersonInsightAnalysisWork(contactId=contactId,enqueuedAt=now))
    invalidatePersonInsightAnalysisCursor(contactId,now)
    insertPersonModelInsightWork(PersonModelInsightWork(contactId=contactId,enqueuedAt=now))
    invalidatePersonModelInsightCursor(contactId,now)
 }
 @Transaction suspend fun unlinkParticipantAndRefresh(conversationKey:String,senderLabel:String,now:Long):String? {
    val previous = contactLinkForParticipant(conversationKey,senderLabel) ?: return null
    unlinkParticipant(conversationKey,senderLabel)
    invalidateRelationshipAnalysisForConversation(conversationKey)
    refreshPersonInsightsAfterIdentityChange(previous.contactId,now)
    return previous.contactId
 }
 @Transaction suspend fun changeParticipantContactLinkAndRefresh(link:ParticipantContactLink,now:Long):String? {
    val previous = contactLinkForParticipant(link.conversationKey,link.senderLabel)
    confirmParticipantContactLink(link)
    if (previous != null && previous.contactId != link.contactId) {
        refreshPersonInsightsAfterIdentityChange(previous.contactId,now)
    }
    insertPersonInsightAnalysisWork(PersonInsightAnalysisWork(contactId=link.contactId,enqueuedAt=now))
    invalidatePersonInsightAnalysisCursor(link.contactId,now)
    insertPersonModelInsightWork(PersonModelInsightWork(contactId=link.contactId,enqueuedAt=now))
    invalidatePersonModelInsightCursor(link.contactId,now)
    return previous?.contactId
 }
 @Query("UPDATE contact_identities SET displayName=:displayName,updatedAt=:updatedAt WHERE contactId=:contactId") suspend fun renameContact(contactId:String,displayName:String,updatedAt:Long)
 @Query("UPDATE contact_identities SET avatarKey=:avatarKey,updatedAt=:updatedAt WHERE contactId=:contactId") suspend fun updateContactAvatar(contactId:String,avatarKey:String,updatedAt:Long)
 @Query("DELETE FROM participant_contact_links WHERE contactId=:contactId") suspend fun deleteLinksForContact(contactId:String)
 @Query("DELETE FROM contact_identities WHERE contactId=:contactId") suspend fun deleteContact(contactId:String)
 @Query("""SELECT p.conversationKey AS conversationKey,c.displayLabel AS conversationLabel,p.senderLabel AS senderLabel,p.messageCount AS messageCount,l.contactId AS linkedContactId,ci.displayName AS linkedContactName FROM conversation_participants p INNER JOIN conversations c ON c.conversationKey=p.conversationKey LEFT JOIN participant_contact_links l ON l.conversationKey=p.conversationKey AND l.senderLabel=p.senderLabel LEFT JOIN contact_identities ci ON ci.contactId=l.contactId LEFT JOIN participant_aliases a ON a.conversationKey=p.conversationKey AND a.senderLabel=p.senderLabel WHERE COALESCE(a.isSelf,0)=0 ORDER BY c.displayLabel COLLATE NOCASE,p.senderLabel COLLATE NOCASE""")
 suspend fun participantCandidates():List<ParticipantCandidate>
 @Query("""SELECT m.id AS messageId,m.conversationKey AS conversationKey,m.platform AS platform,c.displayLabel AS conversationLabel,m.sender AS sender,m.body AS body,m.receivedAt AS receivedAt,m.isOutgoing AS isOutgoing FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender INNER JOIN conversations c ON c.conversationKey=m.conversationKey LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND (:beforeReceivedAt IS NULL OR m.receivedAt < :beforeReceivedAt OR (m.receivedAt = :beforeReceivedAt AND m.id < :beforeMessageId)) ORDER BY m.receivedAt DESC,m.id DESC LIMIT :limit""")
 suspend fun contactMessagesPage(contactId:String,limit:Int,beforeReceivedAt:Long?,beforeMessageId:Long?):List<ContactMessagePreview>
 @Query("""SELECT m.id AS messageId,m.conversationKey AS conversationKey,m.platform AS platform,c.displayLabel AS conversationLabel,m.sender AS sender,m.body AS body,m.receivedAt AS receivedAt,m.isOutgoing AS isOutgoing FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender INNER JOIN conversations c ON c.conversationKey=m.conversationKey LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND (:direction=-1 OR m.isOutgoing=:direction) AND (:platformFilter IS NULL OR m.platform=:platformFilter COLLATE NOCASE) AND (:beforeReceivedAt IS NULL OR m.receivedAt < :beforeReceivedAt OR (m.receivedAt=:beforeReceivedAt AND m.id < :beforeMessageId)) AND (:query='' OR c.displayLabel LIKE '%' || :query || '%' ESCAPE '\' OR m.platform LIKE '%' || :query || '%' ESCAPE '\' OR m.sender LIKE '%' || :query || '%' ESCAPE '\' OR m.body LIKE '%' || :query || '%' ESCAPE '\' OR (m.isOutgoing=1 AND 'You' LIKE '%' || :query || '%' ESCAPE '\')) ORDER BY m.receivedAt DESC,m.id DESC LIMIT :limit""")
 suspend fun searchContactMessages(contactId:String,query:String,direction:Int,limit:Int,beforeReceivedAt:Long?,beforeMessageId:Long?,platformFilter:String?):List<ContactMessagePreview>

 /** Only messages authored by the explicitly linked person; excludes self aliases and all other group participants. */
 @Query("""SELECT DISTINCT m.* FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0 ORDER BY m.receivedAt DESC LIMIT :limit""")
 suspend fun incomingMessagesForContactAnalysis(contactId:String,limit:Int):List<SocialMessage>
 /** Exact count used to select a bounded, evenly distributed model sample across the full linked history. */
 @Query("""SELECT COUNT(DISTINCT m.id) FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0""")
 suspend fun countIncomingMessagesForContactAnalysis(contactId:String):Int
 /** Stable newest-first keyset page for complete, bounded-memory People analysis. */
 @Query("""SELECT DISTINCT m.* FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0 AND (:beforeReceivedAt IS NULL OR m.receivedAt<:beforeReceivedAt OR (m.receivedAt=:beforeReceivedAt AND m.id<:beforeMessageId)) ORDER BY m.receivedAt DESC,m.id DESC LIMIT :limit""")
 suspend fun incomingMessagesForContactAnalysisPage(contactId:String,limit:Int,beforeReceivedAt:Long?,beforeMessageId:Long?):List<SocialMessage>
 /** Next bounded model-analysis batch, ordered by stable insertion ID so the durable cursor covers every linked message. */
 @Query("""SELECT DISTINCT m.* FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0 AND m.id>:afterMessageId ORDER BY m.id ASC LIMIT :limit""")
 suspend fun incomingMessagesForContactAnalysisAfterId(contactId:String,afterMessageId:Long,limit:Int):List<SocialMessage>
 /** Small overlap for a final model batch with fewer than three new messages. */
 @Query("""SELECT DISTINCT m.* FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0 AND m.id<:beforeMessageId ORDER BY m.id DESC LIMIT :limit""")
 suspend fun incomingMessagesForContactAnalysisBeforeId(contactId:String,beforeMessageId:Long,limit:Int):List<SocialMessage>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveRelationshipLink(link:RelationshipLink)
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun insertRelationshipSuggestion(suggestion:RelationshipSuggestion):Long
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun insertRelationshipSuggestionEvidence(evidence:List<RelationshipSuggestionEvidence>)
 @Query("SELECT * FROM relationship_suggestions WHERE suggestionId=:suggestionId LIMIT 1") suspend fun relationshipSuggestion(suggestionId:String):RelationshipSuggestion?
 @Query("SELECT * FROM relationship_suggestions WHERE status='pending' ORDER BY createdAt DESC LIMIT :limit") suspend fun pendingRelationshipSuggestions(limit:Int=50):List<RelationshipSuggestion>
 @Query("SELECT COUNT(*) FROM relationship_suggestions WHERE status IN ('pending','stale')") suspend fun countRelationshipSuggestionsForReconciliation():Int
 @Query("SELECT * FROM relationship_suggestions WHERE status IN ('pending','stale') ORDER BY createdAt ASC,suggestionId ASC LIMIT :limit OFFSET :offset") suspend fun relationshipSuggestionsForReconciliation(limit:Int,offset:Int):List<RelationshipSuggestion>

 @Query("""DELETE FROM relationship_suggestions WHERE status='pending' AND suggestionId IN (
    SELECT s.suggestionId FROM relationship_suggestions s
    LEFT JOIN relationship_suggestion_evidence e ON e.suggestionId=s.suggestionId
    GROUP BY s.suggestionId
    HAVING COUNT(e.messageId)<2 OR COUNT(DISTINCT e.authorContactId)<2
    )""") suspend fun purgePendingRelationshipSuggestionsWithInsufficientEvidence()
 @Query("""SELECT s.*, a.displayName AS personAName, b.displayName AS personBName,
    (SELECT COUNT(*) FROM relationship_suggestion_evidence e WHERE e.suggestionId=s.suggestionId) AS evidenceCount
    FROM relationship_suggestions s
    INNER JOIN contact_identities a ON a.contactId=s.personAId
    INNER JOIN contact_identities b ON b.contactId=s.personBId
    WHERE s.status='pending' ORDER BY s.createdAt DESC LIMIT :limit""")
 suspend fun loadPendingRelationshipSuggestionsWithPeople(limit:Int):List<RelationshipSuggestionWithPeople>
 @Transaction suspend fun pendingRelationshipSuggestionsWithPeople(limit:Int=30):List<RelationshipSuggestionWithPeople> {
    purgePendingRelationshipSuggestionsWithInsufficientEvidence()
    return loadPendingRelationshipSuggestionsWithPeople(limit)
 }
 @Query("""SELECT s.*, a.displayName AS personAName, b.displayName AS personBName,
    (SELECT COUNT(*) FROM relationship_suggestion_evidence e WHERE e.suggestionId=s.suggestionId) AS evidenceCount
    FROM relationship_suggestions s
    INNER JOIN contact_identities a ON a.contactId=s.personAId
    INNER JOIN contact_identities b ON b.contactId=s.personBId
    WHERE s.status='pending' AND (s.personAId=:contactId OR s.personBId=:contactId)
    ORDER BY s.createdAt DESC LIMIT :limit""")
 suspend fun loadPendingRelationshipSuggestionsForPersonWithPeople(contactId:String,limit:Int):List<RelationshipSuggestionWithPeople>
 @Transaction suspend fun pendingRelationshipSuggestionsForPersonWithPeople(contactId:String,limit:Int=3):List<RelationshipSuggestionWithPeople> {
    purgePendingRelationshipSuggestionsWithInsufficientEvidence()
    return loadPendingRelationshipSuggestionsForPersonWithPeople(contactId,limit)
 }
 @Query("""SELECT e.messageId, e.senderLabel, e.authorContactId,
    COALESCE(c.displayName, e.senderLabel) AS authorName,
    COALESCE(v.displayLabel, m.conversationKey) AS conversationLabel,
    e.observedAt, m.body
    FROM relationship_suggestion_evidence e
    INNER JOIN social_messages m ON m.id=e.messageId
    LEFT JOIN contact_identities c ON c.contactId=e.authorContactId
    LEFT JOIN conversations v ON v.conversationKey=e.conversationKey
    WHERE e.suggestionId=:suggestionId ORDER BY e.observedAt ASC,e.messageId ASC LIMIT 20""")
 suspend fun relationshipSuggestionEvidencePreviews(suggestionId:String):List<RelationshipSuggestionEvidencePreview>
 @Query("SELECT COUNT(*) FROM relationship_suggestions WHERE (personAId=:personAId AND personBId=:personBId) OR (personAId=:personBId AND personBId=:personAId)") suspend fun relationshipSuggestionPairCount(personAId:String,personBId:String):Int
 @Query("SELECT lastMessageId FROM relationship_analysis_state WHERE conversationKey=:conversationKey LIMIT 1") suspend fun relationshipAnalysisCursor(conversationKey:String):Long?
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveRelationshipAnalysisState(state:RelationshipAnalysisState)
 /** Save a cursor only if no sender identity changed while the model was analysing. */
 @Transaction suspend fun saveRelationshipAnalysisStateIfMappingsUnchanged(state:RelationshipAnalysisState,expectedMappings:List<LinkedParticipant>):Boolean {
    if (!RelationshipSuggestionPolicy.sameSenderMappings(expectedMappings, linkedParticipants())) return false
    saveRelationshipAnalysisState(state)
    return true
 }
 @Query("""SELECT m.* FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE m.id>:afterMessageId AND m.isOutgoing=0 AND COALESCE(a.isSelf,0)=0 ORDER BY m.id ASC LIMIT :limit""")
 suspend fun incomingLinkedMessagesForRelationshipAnalysis(afterMessageId:Long,limit:Int):List<SocialMessage>
 @Query("""SELECT m.* FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE m.id<=:beforeMessageId AND m.isOutgoing=0 AND COALESCE(a.isSelf,0)=0 ORDER BY m.id DESC LIMIT :limit""")
 suspend fun relationshipAnalysisContextMessages(beforeMessageId:Long,limit:Int):List<SocialMessage>
 @Query("SELECT m.* FROM relationship_suggestion_evidence e INNER JOIN social_messages m ON m.id=e.messageId WHERE e.suggestionId=:suggestionId ORDER BY e.observedAt ASC,e.messageId ASC") suspend fun relationshipSuggestionEvidenceMessages(suggestionId:String):List<SocialMessage>
 @Query("""SELECT m.* FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId IN (:contactIds) AND m.isOutgoing=0 AND COALESCE(a.isSelf,0)=0 ORDER BY m.receivedAt DESC,m.id DESC LIMIT :limit""")
 suspend fun recentRelationshipMessagesForPeople(contactIds:List<String>,limit:Int):List<SocialMessage>
 @Query("""SELECT m.* FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId IN (:contactIds) AND m.isOutgoing=0 AND COALESCE(a.isSelf,0)=0 ORDER BY m.receivedAt ASC,m.id ASC LIMIT :limit""")
 suspend fun oldestRelationshipMessagesForPeople(contactIds:List<String>,limit:Int):List<SocialMessage>
 @Query("""SELECT COUNT(*) FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId IN (:contactIds) AND m.isOutgoing=0 AND COALESCE(a.isSelf,0)=0""")
 suspend fun countRelationshipMessagesForPeople(contactIds:List<String>):Int
 @Query("""SELECT m.* FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE l.contactId IN (:contactIds) AND m.isOutgoing=0 AND COALESCE(a.isSelf,0)=0 ORDER BY m.receivedAt ASC,m.id ASC LIMIT :limit OFFSET :offset""")
 suspend fun relationshipMessageWindowForPeople(contactIds:List<String>,limit:Int,offset:Int):List<SocialMessage>

 @Query("DELETE FROM relationship_suggestion_evidence WHERE suggestionId=:suggestionId") suspend fun deleteRelationshipSuggestionEvidence(suggestionId:String)
 @Query("UPDATE relationship_suggestions SET relationshipLabel=:label,rationale=:rationale,createdAt=:updatedAt,status='pending',reviewedAt=NULL WHERE suggestionId=:suggestionId AND status IN ('pending','stale')") suspend fun updateReconciledRelationshipSuggestion(suggestionId:String,label:String,rationale:String,updatedAt:Long):Int
 @Query("UPDATE relationship_suggestions SET status='stale',reviewedAt=:reviewedAt,createdAt=:reviewedAt WHERE suggestionId=:suggestionId AND status='pending'") suspend fun markRelationshipSuggestionStale(suggestionId:String,reviewedAt:Long):Int
 @Query("SELECT * FROM relationship_suggestion_evidence WHERE suggestionId=:suggestionId ORDER BY observedAt DESC,messageId DESC") suspend fun relationshipSuggestionEvidence(suggestionId:String):List<RelationshipSuggestionEvidence>
 @Query("SELECT COUNT(*) FROM social_messages WHERE id IN (:messageIds)") suspend fun countExistingSuggestionEvidence(messageIds:List<Long>):Int
 @Query("SELECT COUNT(*) FROM social_messages m INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel WHERE m.id=:messageId AND m.conversationKey=:conversationKey AND m.sender=:senderLabel AND l.contactId=:authorContactId AND m.isOutgoing=0 AND COALESCE(a.isSelf,0)=0") suspend fun validRelationshipSuggestionEvidence(messageId:Long,conversationKey:String,senderLabel:String,authorContactId:String):Int
 @Query("SELECT COUNT(*) FROM contact_identities WHERE contactId IN (:contactIds)") suspend fun countExistingSuggestionPeople(contactIds:List<String>):Int
 @Query("SELECT COUNT(*) FROM relationship_links WHERE (personAId=:personAId AND personBId=:personBId) OR (personAId=:personBId AND personBId=:personAId)") suspend fun confirmedRelationshipPairCount(personAId:String,personBId:String):Int
 @Query("UPDATE relationship_suggestions SET status=:status,reviewedAt=:reviewedAt WHERE suggestionId=:suggestionId AND status='pending'") suspend fun updateRelationshipSuggestionStatus(suggestionId:String,status:String,reviewedAt:Long):Int
 @Transaction
 suspend fun reconcileRelationshipSuggestion(suggestionId:String,label:String,rationale:String,evidence:List<RelationshipSuggestionEvidence>,reviewedAt:Long,expectedMappings:List<LinkedParticipant>):Boolean {
    val existing = relationshipSuggestion(suggestionId) ?: return false
    if (existing.status !in setOf("pending","stale") || label.isBlank() || rationale.isBlank()) return false
    if (!RelationshipSuggestionPolicy.sameSenderMappings(expectedMappings,linkedParticipants())) return false
    if (evidence.any { it.suggestionId != suggestionId || it.authorContactId !in setOf(existing.personAId,existing.personBId) }) return false
    if (!RelationshipSuggestionPolicy.isValidCandidate(existing.personAId,existing.personBId,label,rationale,evidence.map { it.messageId },evidence.map { it.authorContactId })) return false
    if (countExistingSuggestionPeople(listOf(existing.personAId,existing.personBId)) != 2) return false
    if (confirmedRelationshipPairCount(existing.personAId,existing.personBId) > 0) return false
    val ids = evidence.map { it.messageId }.distinct()
    if (countExistingSuggestionEvidence(ids) != ids.size) return false
    if (evidence.any { validRelationshipSuggestionEvidence(it.messageId,it.conversationKey,it.senderLabel,it.authorContactId) != 1 }) return false
    if (updateReconciledRelationshipSuggestion(suggestionId,label,rationale,reviewedAt) != 1) return false
    deleteRelationshipSuggestionEvidence(suggestionId)
    insertRelationshipSuggestionEvidence(evidence.distinctBy { it.messageId })
    return true
 }
 @Transaction
 suspend fun withdrawContradictedRelationshipSuggestion(suggestionId:String,reviewedAt:Long,expectedMappings:List<LinkedParticipant>):Boolean {
    if (!RelationshipSuggestionPolicy.sameSenderMappings(expectedMappings,linkedParticipants())) return false
    return markRelationshipSuggestionStale(suggestionId,reviewedAt) == 1
 }
 @Transaction
 suspend fun savePendingRelationshipSuggestion(suggestion:RelationshipSuggestion,evidence:List<RelationshipSuggestionEvidence>):Boolean {
    if (suggestion.suggestionId.isBlank() || suggestion.status != "pending" || suggestion.reviewedAt != null ||
        !RelationshipSuggestionPolicy.isValidCandidate(suggestion.personAId,suggestion.personBId,suggestion.relationshipLabel,suggestion.rationale,evidence.map { it.messageId },evidence.map { it.authorContactId }) ||
        evidence.any { it.suggestionId != suggestion.suggestionId || it.conversationKey.isBlank() || it.authorContactId !in setOf(suggestion.personAId,suggestion.personBId) } ||
        evidence.map { it.authorContactId }.distinct().size < 2 ||
        evidence.map { it.messageId }.distinct().size != evidence.size) return false
    if (countExistingSuggestionPeople(listOf(suggestion.personAId,suggestion.personBId).distinct()) != 2) return false
    if (confirmedRelationshipPairCount(suggestion.personAId,suggestion.personBId) > 0 ||
        relationshipSuggestionPairCount(suggestion.personAId,suggestion.personBId) > 0) return false
    val ids = evidence.map { it.messageId }.distinct()
    if (countExistingSuggestionEvidence(ids) != ids.size) return false
    if (evidence.any { validRelationshipSuggestionEvidence(it.messageId,it.conversationKey,it.senderLabel,it.authorContactId) != 1 }) return false
    val inserted = insertRelationshipSuggestion(suggestion)
    if (inserted == -1L) return false
    insertRelationshipSuggestionEvidence(evidence.distinctBy { it.messageId })
    return true
 }
 @Transaction
 suspend fun confirmRelationshipSuggestion(suggestionId:String,reviewedAt:Long):Boolean {
    val suggestion = relationshipSuggestion(suggestionId) ?: return false
    if (suggestion.status != "pending") return false
    val evidence = relationshipSuggestionEvidence(suggestionId)
    if (evidence.map { it.messageId }.distinct().size != evidence.size) return false
    if (!RelationshipSuggestionPolicy.isValidCandidate(suggestion.personAId,suggestion.personBId,suggestion.relationshipLabel,suggestion.rationale,evidence.map { it.messageId },evidence.map { it.authorContactId })) return false
    val ids = evidence.map { it.messageId }.distinct()
    if (countExistingSuggestionEvidence(ids) != ids.size) return false
    if (evidence.map { it.authorContactId }.distinct().size < 2 ||
        evidence.any { it.authorContactId !in setOf(suggestion.personAId,suggestion.personBId) ||
            validRelationshipSuggestionEvidence(it.messageId,it.conversationKey,it.senderLabel,it.authorContactId) != 1 }) return false
    if (countExistingSuggestionPeople(listOf(suggestion.personAId,suggestion.personBId).distinct()) != 2) return false
    if (confirmedRelationshipPairCount(suggestion.personAId,suggestion.personBId) > 0) return false
    val pair = RelationshipSuggestionPolicy.normalizedPair(suggestion.personAId,suggestion.personBId) ?: return false
    saveRelationshipLink(RelationshipLink(pair.first,pair.second,suggestion.relationshipLabel,suggestion.rationale,reviewedAt))
    return updateRelationshipSuggestionStatus(suggestionId,"confirmed",reviewedAt) == 1
 }
 @Transaction
 suspend fun dismissRelationshipSuggestion(suggestionId:String,reviewedAt:Long):Boolean {
    val suggestion = relationshipSuggestion(suggestionId) ?: return false
    if (suggestion.status != "pending") return false
    return updateRelationshipSuggestionStatus(suggestionId,"dismissed",reviewedAt) == 1
 }
 @Query("SELECT * FROM relationship_links ORDER BY createdAt DESC") suspend fun relationshipLinks():List<RelationshipLink>
 @Query("DELETE FROM relationship_links WHERE personAId=:personAId AND personBId=:personBId") suspend fun deleteRelationshipLink(personAId:String,personBId:String)
 @Query("SELECT * FROM person_insights WHERE contactId=:contactId AND category IN ('Preference','Communication preference','Plan or commitment','Milestone') ORDER BY CASE WHEN status='active' THEN 0 ELSE 1 END,updatedAt DESC LIMIT :limit")
 suspend fun personInsightsForLongitudinalReconciliation(contactId:String,limit:Int=256):List<PersonInsight>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun savePersonInsight(insight:PersonInsight)
 @Transaction
 suspend fun rememberObservedPersonInsight(insight:PersonInsight,evidence:List<PersonInsightEvidence>):Boolean {
    if (insight.origin != "observed" || insight.status != "active" || insight.insightId.isBlank()) return false
    if (evidence.isEmpty() || evidence.any { it.insightId != insight.insightId || it.messageId <= 0L || it.conversationKey.isBlank() }) return false
    val existing = personInsight(insight.insightId)
    if (existing != null) {
        if (existing.status == "evidence_unavailable" && existing.origin != "user_confirmed") {
            // A previously unsupported machine observation may become valid again only
            // when fresh, currently linked source evidence is available.
            savePersonInsight(insight.copy(createdAt = existing.createdAt))
            deleteEvidenceForInsight(insight.insightId)
            evidence.distinctBy { it.messageId }.takeLast(50).forEach { addPersonInsightEvidence(it) }
            return true
        }
        if (existing.status != "active") return false
        if (existing.origin == "user_confirmed" || existing.statement != insight.statement) {
            // New evidence or changed machine observations become review proposals.
            // The active, user-confirmed wording is never replaced automatically.
            val currentEvidenceIds = evidenceForInsight(insight.insightId).map { it.messageId }
            val proposedEvidenceIds = evidence.map { it.messageId }
            val previousProposal = pendingUpdateForInsight(insight.insightId)
            if (!PersonInsightUpdatePolicy.shouldCreateProposal(
                    currentEvidenceIds,
                    proposedEvidenceIds,
                    previousProposal?.fingerprint
                )
            ) return false
            val fingerprint = PersonInsightUpdatePolicy.fingerprint(proposedEvidenceIds)
            savePendingPersonInsightUpdate(
                PendingPersonInsightUpdate(
                    insightId = insight.insightId,
                    proposedStatement = insight.statement,
                    confidence = insight.confidence,
                    fingerprint = fingerprint,
                    observedAt = insight.lastObservedAt,
                    status = "pending"
                )
            )
            deletePendingUpdateEvidence(insight.insightId)
            savePendingPersonInsightUpdateEvidence(
                evidence.distinctBy { it.messageId }.map {
                    PendingPersonInsightUpdateEvidence(it.insightId, it.messageId, it.conversationKey, it.observedAt)
                }
            )
            return false
        }
        // Same claim: refresh only its bounded evidence window and recency.
        val combinedEvidence = (evidenceForInsight(insight.insightId) + evidence)
            .distinctBy { it.messageId }
            .sortedBy { it.observedAt }
            .takeLast(50)
        savePersonInsight(insight.copy(createdAt = existing.createdAt))
        deleteEvidenceForInsight(insight.insightId)
        combinedEvidence.forEach { addPersonInsightEvidence(it) }
        return true
    }
    savePersonInsight(insight)
    evidence.distinctBy { it.messageId }.takeLast(50).forEach { addPersonInsightEvidence(it) }
    return true
 }
 @Transaction
 suspend fun rememberObservedPersonInsightAutomatically(insight:PersonInsight,evidence:List<PersonInsightEvidence>,historyId:String):Boolean {
    if (insight.origin != "observed" || insight.status != "active" || insight.insightId.isBlank()) return false
    if (evidence.size < 3 || evidence.any { it.insightId != insight.insightId || it.messageId <= 0L || it.conversationKey.isBlank() }) return false
    val existing = personInsight(insight.insightId)
    if (existing == null) {
        savePersonInsight(insight)
        evidence.distinctBy { it.messageId }.takeLast(50).forEach { addPersonInsightEvidence(it) }
        return true
    }
    if (existing.status != "active" || existing.origin == "user_confirmed") return false
    val nextEvidence = evidence.distinctBy { it.messageId }.takeLast(50)
    if (existing.statement != insight.statement) {
        if (historyId.isBlank()) return false
        val oldEvidence = evidenceForInsight(insight.insightId)
        val snapshot = PersonInsightHistorySnapshot.create(
            historyId, existing, oldEvidence.map { it.messageId }, insight.updatedAt
        ) ?: return false
        savePersonInsightHistory(snapshot)
        prunePersonInsightHistory(insight.insightId, MAX_PERSON_INSIGHT_HISTORY_PER_INSIGHT)
    }
    savePersonInsight(insight.copy(createdAt = existing.createdAt))
    deleteEvidenceForInsight(insight.insightId)
    nextEvidence.forEach { addPersonInsightEvidence(it) }
    deletePendingUpdate(insight.insightId)
    deletePendingUpdateEvidence(insight.insightId)
    deletePendingUpdate(insight.insightId)
    return true
 }
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun addPersonInsightEvidence(evidence:PersonInsightEvidence)
 @Query("SELECT * FROM person_insights WHERE contactId=:contactId AND status='active' ORDER BY updatedAt DESC") suspend fun activePersonInsights(contactId:String):List<PersonInsight>
 @Query("""SELECT i.category AS category,i.statement AS statement,i.confidence AS confidence,i.origin AS origin FROM person_insights i WHERE i.contactId=:contactId AND i.status='active' AND (i.origin='user_confirmed' OR EXISTS (SELECT 1 FROM person_insight_evidence e INNER JOIN social_messages m ON m.id=e.messageId AND m.conversationKey=e.conversationKey WHERE e.insightId=i.insightId AND e.messageId>0)) ORDER BY CASE WHEN i.origin='user_confirmed' THEN 0 ELSE 1 END,i.updatedAt DESC LIMIT 256""")
 suspend fun promptInsightsForContact(contactId:String):List<PersonInsightPromptContext>
 @Query("SELECT * FROM person_insights WHERE insightId=:insightId LIMIT 1") suspend fun personInsight(insightId:String):PersonInsight?
 @Query("SELECT * FROM person_insight_evidence WHERE insightId=:insightId ORDER BY observedAt DESC") suspend fun evidenceForInsight(insightId:String):List<PersonInsightEvidence>
 @Query("DELETE FROM person_insight_evidence WHERE insightId=:insightId") suspend fun deleteEvidenceForInsight(insightId:String)
 @Query("UPDATE person_insights SET status=:status,statement=:statement,updatedAt=:updatedAt WHERE insightId=:insightId AND status='active'") suspend fun updateActivePersonInsightReview(insightId:String,status:String,statement:String,updatedAt:Long):Int
 @Transaction suspend fun reviewPersonInsight(insightId:String,status:String,statement:String,updatedAt:Long):Boolean {
    if (!PersonInsightReviewPolicy.canDismiss(status, statement)) return false
    val updated = updateActivePersonInsightReview(insightId,status,statement.trim(),updatedAt) == 1
    if (PersonInsightReviewPolicy.shouldDismissPendingProposal(updated,status)) {
        dismissPendingInsightProposal(insightId)
    }
    return updated
 }
 @Query("UPDATE pending_person_insight_updates SET status='dismissed' WHERE insightId=:insightId AND status='pending'") suspend fun dismissPendingInsightProposal(insightId:String):Int
 @Query("UPDATE person_insights SET status='active',origin='user_confirmed',statement=:statement,updatedAt=:updatedAt WHERE insightId=:insightId AND status='active'") suspend fun updateActivePersonInsightConfirmation(insightId:String,statement:String,updatedAt:Long):Int
 @Transaction suspend fun confirmPersonInsight(insightId:String,statement:String,historyId:String,updatedAt:Long):Boolean {
    if (!PersonInsightReviewPolicy.canConfirm(statement) || historyId.isBlank()) return false
    val current = personInsight(insightId) ?: return false
    if (current.status != "active" || !PersonInsightReviewPolicy.isMeaningfulCorrection(current.statement,statement)) return false
    val evidenceIds = evidenceForInsight(insightId).map { it.messageId }
    val history = PersonInsightHistorySnapshot.create(historyId,current,evidenceIds,updatedAt) ?: return false
    val updated = updateActivePersonInsightConfirmation(insightId,statement.trim(),updatedAt) == 1
    if (!updated) return false
    savePersonInsightHistory(history)
    prunePersonInsightHistory(insightId,MAX_PERSON_INSIGHT_HISTORY_PER_INSIGHT)
    // Prior machine evidence is archived with the previous wording; it must not be shown as proof for a user rewrite.
    deleteEvidenceForInsight(insightId)
    if (PersonInsightReviewPolicy.shouldDismissPendingProposal(updated,"corrected")) {
        dismissPendingInsightProposal(insightId)
    }
    return true
 }
 @Query("DELETE FROM person_insights WHERE insightId=:insightId") suspend fun deletePersonInsight(insightId:String)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun savePendingPersonInsightUpdate(update:PendingPersonInsightUpdate)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun savePendingPersonInsightUpdateEvidence(evidence:List<PendingPersonInsightUpdateEvidence>)
 @Query("SELECT * FROM pending_person_insight_updates WHERE insightId=:insightId LIMIT 1") suspend fun pendingUpdateForInsight(insightId:String):PendingPersonInsightUpdate?
 @Query("SELECT * FROM pending_person_insight_updates WHERE insightId=:insightId AND status='pending' LIMIT 1") suspend fun pendingUpdate(insightId:String):PendingPersonInsightUpdate?
 @Query("SELECT u.* FROM pending_person_insight_updates u INNER JOIN person_insights i ON i.insightId=u.insightId WHERE i.contactId=:contactId AND u.status='pending' ORDER BY u.observedAt DESC") suspend fun pendingUpdatesForContact(contactId:String):List<PendingPersonInsightUpdate>
 @Query("SELECT * FROM pending_person_insight_update_evidence WHERE insightId=:insightId ORDER BY observedAt DESC") suspend fun pendingUpdateEvidence(insightId:String):List<PendingPersonInsightUpdateEvidence>
 @Query("SELECT COUNT(*) FROM pending_person_insight_update_evidence e INNER JOIN social_messages m ON m.id=e.messageId AND m.conversationKey=e.conversationKey WHERE e.insightId=:insightId AND e.messageId>0")
 suspend fun countLivePendingUpdateEvidence(insightId:String):Int
 @Query("DELETE FROM pending_person_insight_update_evidence WHERE insightId=:insightId") suspend fun deletePendingUpdateEvidence(insightId:String)
 @Query("UPDATE pending_person_insight_updates SET status='kept' WHERE insightId=:insightId AND status='pending' AND EXISTS (SELECT 1 FROM person_insights WHERE person_insights.insightId=:insightId AND person_insights.status='active')") suspend fun markPendingInsightKept(insightId:String):Int
 @Transaction suspend fun keepCurrentInsight(insightId:String):Boolean =
    markPendingInsightKept(insightId) == 1
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun savePersonInsightHistory(history:PersonInsightHistory)
 @Query("SELECT * FROM person_insight_history WHERE insightId=:insightId AND historyId=:historyId LIMIT 1") suspend fun personInsightHistoryVersion(insightId:String,historyId:String):PersonInsightHistory?
 @Query("SELECT * FROM social_messages WHERE id IN (:messageIds)") suspend fun messagesForInsightHistory(messageIds:List<Long>):List<SocialMessage>
 @Query("UPDATE person_insights SET statement=:statement,confidence=:confidence,origin='user_confirmed',updatedAt=:updatedAt,lastObservedAt=:lastObservedAt WHERE insightId=:insightId AND status='active'") suspend fun updateActivePersonInsightFromHistory(insightId:String,statement:String,confidence:Float,updatedAt:Long,lastObservedAt:Long):Int
 @Transaction suspend fun restorePersonInsightHistory(insightId:String,historyId:String,newHistoryId:String,now:Long):Boolean {
    if (historyId.isBlank() || newHistoryId.isBlank()) return false
    val current = personInsight(insightId) ?: return false
    val version = personInsightHistoryVersion(insightId,historyId) ?: return false
    val historicalIds = PersonInsightReviewPolicy.parseHistoryEvidenceIds(version.evidenceMessageIds) ?: return false
    val historicalMessages = messagesForInsightHistory(historicalIds)
    if (!PersonInsightReviewPolicy.canRestoreHistory(current.insightId,current.status,version.insightId,version.status,version.statement,version.confidence,historicalIds,historicalMessages.map { it.id })) return false
    val currentEvidence = evidenceForInsight(insightId)
    val currentMessages = if (currentEvidence.isEmpty()) emptyList() else messagesForInsightHistory(currentEvidence.map { it.messageId }.distinct())
    val currentLiveIds = currentEvidence.map { it.messageId }.filter { id -> currentMessages.any { it.id == id } }
    val snapshot = PersonInsightHistorySnapshot.create(newHistoryId,current,currentLiveIds,now) ?: return false
    if (updateActivePersonInsightFromHistory(insightId,version.statement,version.confidence,now,version.lastObservedAt) != 1) return false
    savePersonInsightHistory(snapshot)
    prunePersonInsightHistory(insightId,MAX_PERSON_INSIGHT_HISTORY_PER_INSIGHT)
    deleteEvidenceForInsight(insightId)
    historicalMessages.sortedBy { it.id }.forEach { message ->
        addPersonInsightEvidence(PersonInsightEvidence(insightId,message.id,message.conversationKey,message.receivedAt))
    }
    dismissPendingInsightProposal(insightId)
    return true
 }
 @Query("DELETE FROM person_insight_history WHERE insightId=:insightId AND historyId NOT IN (SELECT historyId FROM person_insight_history WHERE insightId=:insightId ORDER BY archivedAt DESC, historyId DESC LIMIT :limit)") suspend fun prunePersonInsightHistory(insightId:String,limit:Int):Int
 @Query("SELECT * FROM person_insight_history WHERE insightId=:insightId ORDER BY archivedAt DESC, historyId DESC") suspend fun personInsightHistory(insightId:String):List<PersonInsightHistory>
 @androidx.room.Transaction
 suspend fun acceptPendingPersonInsightUpdate(insightId:String,historyId:String,now:Long):Boolean {
    val current = personInsight(insightId) ?: return false
    val proposal = pendingUpdate(insightId) ?: return false
    val proposedEvidence = pendingUpdateEvidence(insightId)
    if (!PersonInsightReviewPolicy.isValidPendingProposal(proposal.proposedStatement,proposal.confidence)) return false
    if (!PersonInsightReviewPolicy.canAcceptPendingUpdate(current.status,proposal.status,proposal.fingerprint,proposedEvidence.map { it.messageId },countLivePendingUpdateEvidence(insightId))) return false
    if (historyId.isBlank()) return false
    val previousEvidence = evidenceForInsight(insightId)
    savePersonInsightHistory(PersonInsightHistory(historyId,current.insightId,current.statement,current.confidence,current.origin,current.status,current.createdAt,current.updatedAt,current.lastObservedAt,previousEvidence.joinToString(",") { it.messageId.toString() },now))
    prunePersonInsightHistory(insightId,MAX_PERSON_INSIGHT_HISTORY_PER_INSIGHT)
    savePersonInsight(current.copy(statement=proposal.proposedStatement,confidence=proposal.confidence,origin="observed",status="active",updatedAt=now,lastObservedAt=proposal.observedAt))
    deleteEvidenceForInsight(insightId)
    pendingUpdateEvidence(insightId).forEach { item -> addPersonInsightEvidence(PersonInsightEvidence(insightId,item.messageId,item.conversationKey,item.observedAt)) }
    deletePendingUpdateEvidence(insightId)
    deletePendingUpdate(insightId)
    return true
 }
 @Query("DELETE FROM pending_person_insight_updates WHERE insightId=:insightId") suspend fun deletePendingUpdate(insightId:String)

 @Query("SELECT * FROM source_imports WHERE importId=:importId LIMIT 1")
 suspend fun sourceImport(importId:String):SourceImport?

 @Query("""SELECT
     (SELECT COUNT(*) FROM message_sources ms WHERE ms.importId=:importId
       AND NOT EXISTS (SELECT 1 FROM message_sources other WHERE other.messageId=ms.messageId AND other.importId!=:importId)
     ) AS uniqueMessageCount,
     (SELECT COUNT(*) FROM message_sources ms WHERE ms.importId=:importId
       AND EXISTS (SELECT 1 FROM message_sources other WHERE other.messageId=ms.messageId AND other.importId!=:importId)
     ) AS sharedMessageCount
     WHERE EXISTS (SELECT 1 FROM source_imports WHERE importId=:importId)""")
 suspend fun sourceImportDeletionPreview(importId:String):SourceImportDeletionPreview?

 @Query("""SELECT COUNT(*) FROM message_sources ms
     WHERE ms.importId=:importId
       AND NOT EXISTS (SELECT 1 FROM message_sources other WHERE other.messageId=ms.messageId AND other.importId!=:importId)""")
 suspend fun orphanedMessageCountForImport(importId:String):Int

 @Query("""UPDATE pending_person_insight_updates SET status='dismissed'
     WHERE status='pending' AND insightId IN (
       SELECT DISTINCT e.insightId FROM pending_person_insight_update_evidence e
       WHERE e.messageId IN (
         SELECT ms.messageId FROM message_sources ms WHERE ms.importId=:importId
           AND NOT EXISTS (SELECT 1 FROM message_sources other WHERE other.messageId=ms.messageId AND other.importId!=:importId)
       )
     )""")
 suspend fun dismissPendingProposalsForImport(importId:String):Int

 @Query("""DELETE FROM pending_person_insight_update_evidence WHERE messageId IN (
       SELECT ms.messageId FROM message_sources ms WHERE ms.importId=:importId
         AND NOT EXISTS (SELECT 1 FROM message_sources other WHERE other.messageId=ms.messageId AND other.importId!=:importId)
     )""")
 suspend fun deletePendingUpdateEvidenceForImport(importId:String):Int

 @Query("""UPDATE person_insights SET status='evidence_unavailable',updatedAt=:updatedAt
     WHERE status='active' AND origin!='user_confirmed'
       AND insightId IN (
         SELECT DISTINCT e.insightId FROM person_insight_evidence e
         WHERE e.messageId IN (
           SELECT ms.messageId FROM message_sources ms WHERE ms.importId=:importId
             AND NOT EXISTS (SELECT 1 FROM message_sources other WHERE other.messageId=ms.messageId AND other.importId!=:importId)
         )
       )
       AND NOT EXISTS (
         SELECT 1 FROM person_insight_evidence remaining
         WHERE remaining.insightId=person_insights.insightId
           AND remaining.messageId NOT IN (
             SELECT ms.messageId FROM message_sources ms WHERE ms.importId=:importId
               AND NOT EXISTS (SELECT 1 FROM message_sources other WHERE other.messageId=ms.messageId AND other.importId!=:importId)
           )
       )""")
 suspend fun markInsightsWithoutRemainingEvidence(importId:String,updatedAt:Long):Int

 @Query("""DELETE FROM person_insight_evidence WHERE messageId IN (
       SELECT ms.messageId FROM message_sources ms WHERE ms.importId=:importId
         AND NOT EXISTS (SELECT 1 FROM message_sources other WHERE other.messageId=ms.messageId AND other.importId!=:importId)
     )""")
 suspend fun deletePersonInsightEvidenceForImport(importId:String):Int

 @Query("""DELETE FROM social_messages WHERE id IN (
       SELECT ms.messageId FROM message_sources ms WHERE ms.importId=:importId
         AND NOT EXISTS (SELECT 1 FROM message_sources other WHERE other.messageId=ms.messageId AND other.importId!=:importId)
     )""")
 suspend fun deleteOrphanedMessagesForImport(importId:String):Int

 @Query("DELETE FROM message_sources WHERE importId=:importId")
 suspend fun deleteMessageSourcesForImport(importId:String):Int

 @Query("DELETE FROM source_imports WHERE importId=:importId")
 suspend fun deleteSourceImport(importId:String):Int

 @Query("SELECT COUNT(*) FROM source_imports WHERE conversationKey=:conversationKey")
 suspend fun sourceImportCount(conversationKey:String):Int

 @Query("UPDATE conversations SET firstImportedAt=(SELECT MIN(importedAt) FROM source_imports WHERE conversationKey=:conversationKey), lastImportedAt=(SELECT MAX(importedAt) FROM source_imports WHERE conversationKey=:conversationKey) WHERE conversationKey=:conversationKey")
 suspend fun recomputeConversationImportRange(conversationKey:String):Int

 @Query("SELECT sender AS senderLabel,COUNT(*) AS messageCount FROM social_messages WHERE conversationKey=:conversationKey GROUP BY sender")
 suspend fun senderCountsForConversation(conversationKey:String):List<SenderMessageCount>

 @Query("DELETE FROM participant_aliases WHERE conversationKey=:conversationKey AND NOT EXISTS (SELECT 1 FROM social_messages m WHERE m.conversationKey=participant_aliases.conversationKey AND m.sender=participant_aliases.senderLabel)")
 suspend fun deleteAliasesWithoutMessages(conversationKey:String):Int

 @Query("DELETE FROM participant_contact_links WHERE conversationKey=:conversationKey AND NOT EXISTS (SELECT 1 FROM social_messages m WHERE m.conversationKey=participant_contact_links.conversationKey AND m.sender=participant_contact_links.senderLabel)")
 suspend fun deleteContactLinksWithoutMessages(conversationKey:String):Int

 /**
  * Removes one source file. Deduplicated messages remain whenever another import still
  * references them. Only newly orphaned messages and their message-derived evidence are
  * removed. Conversation-scoped memory aggregates are maintained by the existing
  * message-delete triggers; manual person links remain when their sender still exists.
  */
 @Transaction
 suspend fun deleteSourceImportData(importId:String):SourceImportDeletionResult? {
    if (importId.isBlank()) return null
    val source = sourceImport(importId) ?: return null
    // Assistant transcripts can quote removed source material; purge affected local sessions.
    deleteLocalAiChatSessionsForConversation(source.conversationKey)
    // Keep this set-based: large exports can contain more message IDs than SQLite's
    // bind-parameter limit, so do not materialize a giant IN (:ids) collection.
    val orphanedCount = orphanedMessageCountForImport(importId)
    if (orphanedCount > 0) {
        dismissPendingProposalsForImport(importId)
        deletePendingUpdateEvidenceForImport(importId)
        markInsightsWithoutRemainingEvidence(importId,System.currentTimeMillis())
        deletePersonInsightEvidenceForImport(importId)
        // Message FKs cascade media, memory evidence/signals and writing-style review rows.
        deleteOrphanedMessagesForImport(importId)
    }
    deleteMessageSourcesForImport(importId)
    deleteSourceImport(importId)
    val remainingSources = sourceImportCount(source.conversationKey)
    if (remainingSources == 0) {
        // Reuse full conversation cleanup for legacy/unlinked rows and aggregate state.
        val remainingMessages = deleteConversationData(source.conversationKey) ?: 0
        return SourceImportDeletionResult(
            deletedMessageCount = orphanedCount + remainingMessages,
            remainingSourceCount = 0,
            conversationDeleted = true
        )
    }
    // Rebuild participant counts and prune only sender identities no longer in this chat.
    deleteConversationParticipants(source.conversationKey)
    val survivingParticipants = senderCountsForConversation(source.conversationKey).map { count ->
        ConversationParticipant(source.conversationKey,count.senderLabel,count.messageCount)
    }
    if (survivingParticipants.isNotEmpty()) upsertParticipants(survivingParticipants)
    deleteAliasesWithoutMessages(source.conversationKey)
    deleteContactLinksWithoutMessages(source.conversationKey)
    recomputeConversationImportRange(source.conversationKey)
    return SourceImportDeletionResult(
        deletedMessageCount = orphanedCount,
        remainingSourceCount = remainingSources,
        conversationDeleted = false
    )
 }

 @Query("SELECT COUNT(*) FROM conversations WHERE conversationKey=:conversationKey")
 suspend fun conversationExists(conversationKey:String):Int
 @Query("DELETE FROM message_sources WHERE messageId IN (SELECT id FROM social_messages WHERE conversationKey=:conversationKey)")
 suspend fun deleteMessageSourcesForConversation(conversationKey:String):Int
 @Query("UPDATE pending_person_insight_updates SET status='dismissed' WHERE status='pending' AND insightId IN (SELECT DISTINCT insightId FROM pending_person_insight_update_evidence WHERE conversationKey=:conversationKey)")
 suspend fun dismissPendingProposalsForConversation(conversationKey:String):Int
 @Query("DELETE FROM pending_person_insight_update_evidence WHERE conversationKey=:conversationKey")
 suspend fun deletePendingUpdateEvidenceForConversation(conversationKey:String):Int
 @Query("DELETE FROM person_insight_evidence WHERE conversationKey=:conversationKey")
 suspend fun deletePersonInsightEvidenceForConversation(conversationKey:String):Int
 @Query("DELETE FROM social_messages WHERE conversationKey=:conversationKey")
 suspend fun deleteMessagesForConversation(conversationKey:String):Int
 @Query("DELETE FROM conversation_memory_terms WHERE conversationKey=:conversationKey")
 suspend fun deleteConversationMemoryTerms(conversationKey:String):Int
 @Query("DELETE FROM conversation_memory_index WHERE conversationKey=:conversationKey")
 suspend fun deleteConversationMemoryIndex(conversationKey:String):Int
 @Query("DELETE FROM conversation_participants WHERE conversationKey=:conversationKey")
 suspend fun deleteConversationParticipants(conversationKey:String):Int
 @Query("DELETE FROM participant_aliases WHERE conversationKey=:conversationKey")
 suspend fun deleteConversationAliases(conversationKey:String):Int
 @Query("DELETE FROM participant_contact_links WHERE conversationKey=:conversationKey")
 suspend fun deleteConversationContactLinks(conversationKey:String):Int
 @Query("DELETE FROM source_imports WHERE conversationKey=:conversationKey")
 suspend fun deleteConversationImports(conversationKey:String):Int
 @Query("DELETE FROM conversations WHERE conversationKey=:conversationKey")
 suspend fun deleteConversationRecord(conversationKey:String):Int

 /**
  * Removes one imported conversation and its derived, conversation-scoped data atomically.
  * Person records and manually confirmed person-to-person relationships are intentionally retained.
  * Archived insight versions remain as an audit trail, but their deleted source evidence will show as unavailable.
  */
 @Transaction
 suspend fun deleteConversationData(conversationKey:String):Int? {
    if (conversationKey.isBlank() || conversationExists(conversationKey) == 0) return null
    // Assistant transcripts can quote this conversation or a linked person's history.
    deleteLocalAiChatSessionsForConversation(conversationKey)
    // A proposal that loses any of its source evidence must no longer be accept-able.
    dismissPendingProposalsForConversation(conversationKey)
    deletePendingUpdateEvidenceForConversation(conversationKey)
    deletePersonInsightEvidenceForConversation(conversationKey)
    deleteMessageSourcesForConversation(conversationKey)
    val deletedMessages = deleteMessagesForConversation(conversationKey)
    // Message deletion cascades memory evidence/signals and media/style rows. These aggregates
    // have no message foreign key, so remove the remaining per-conversation index state explicitly.
    deleteConversationMemoryTerms(conversationKey)
    deleteConversationMemoryIndex(conversationKey)
    deleteConversationParticipants(conversationKey)
    deleteConversationAliases(conversationKey)
    deleteConversationContactLinks(conversationKey)
    deleteConversationImports(conversationKey)
    deleteConversationRecord(conversationKey)
    return deletedMessages
 }

 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveArchivedAttachment(attachment:ArchivedAttachment)
 @Query("SELECT * FROM archived_attachments WHERE messageId=:messageId ORDER BY createdAt ASC") suspend fun attachmentsForMessage(messageId:Long):List<ArchivedAttachment>
 @Query("SELECT * FROM archived_attachments WHERE conversationKey=:conversationKey ORDER BY createdAt DESC LIMIT :limit") suspend fun attachmentsForConversation(conversationKey:String,limit:Int):List<ArchivedAttachment>
 @Query("SELECT * FROM archived_attachments WHERE analysisState IN ('matched_zip_pending','analysis_failed') AND sourceUri IS NOT NULL ORDER BY createdAt DESC LIMIT :limit") suspend fun pendingMediaAttachments(limit:Int):List<ArchivedAttachment>
 @Query("UPDATE archived_attachments SET analysisState=:state WHERE attachmentId=:attachmentId") suspend fun updateAttachmentAnalysisState(attachmentId:String,state:String)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveMediaObservation(observation:MediaObservation)
 @Query("SELECT * FROM media_observations WHERE attachmentId=:attachmentId ORDER BY createdAt DESC") suspend fun mediaObservationsForAttachment(attachmentId:String):List<MediaObservation>
 @Query("""SELECT a.attachmentId AS attachmentId,a.messageId AS messageId,a.senderLabel AS senderLabel,a.mimeType AS mimeType,o.category AS category,o.description AS description,o.transcript AS transcript,o.createdAt AS observedAt FROM archived_attachments a INNER JOIN media_observations o ON o.attachmentId=a.attachmentId WHERE a.messageId IN (:messageIds) ORDER BY o.createdAt DESC""") suspend fun mediaContextForMessages(messageIds:List<Long>):List<MediaContextRecord>
 @Query("DELETE FROM archived_attachments WHERE attachmentId=:attachmentId") suspend fun deleteArchivedAttachment(attachmentId:String)
 @Query("DELETE FROM archived_attachments WHERE messageId=:messageId") suspend fun deleteAttachmentsForMessage(messageId:Long)

 @Query("""SELECT c.conversationKey FROM conversations c
  INNER JOIN social_messages m ON m.conversationKey=c.conversationKey
  LEFT JOIN conversation_memory_index i ON i.conversationKey=c.conversationKey
  GROUP BY c.conversationKey,i.lastIndexedMessageId
  HAVING COALESCE(i.lastIndexedMessageId,0) < MAX(m.id)
  ORDER BY MAX(m.id) DESC LIMIT :limit""")
 suspend fun conversationsNeedingMemoryIndex(limit:Int):List<String>
 @Insert(onConflict=OnConflictStrategy.IGNORE)
 suspend fun enqueueConversationMemoryWork(work:ConversationMemoryWork)
 @Query("""SELECT DISTINCT l.contactId FROM participant_contact_links l
  INNER JOIN social_messages m ON m.conversationKey=l.conversationKey AND m.sender=l.senderLabel
  LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel
  WHERE l.conversationKey=:conversationKey AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0
  ORDER BY l.contactId""")
 suspend fun linkedContactsWithIncomingMessages(conversationKey:String):List<String>
 @Query("""SELECT COALESCE(MAX(m.id),0) FROM social_messages m
  INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender
  LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel
  WHERE l.contactId=:contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0""")
 suspend fun latestIncomingMessageIdForPersonAnalysis(contactId:String):Long
 @Query("""SELECT ci.contactId FROM contact_identities ci
  INNER JOIN participant_contact_links l ON l.contactId=ci.contactId
  INNER JOIN social_messages m ON m.conversationKey=l.conversationKey AND m.sender=l.senderLabel
  LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel
  LEFT JOIN person_insight_analysis_work w ON w.contactId=ci.contactId
  WHERE COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0
  GROUP BY ci.contactId,w.lastAnalyzedMessageId
  HAVING COALESCE(w.lastAnalyzedMessageId,0)<MAX(m.id)
  ORDER BY MAX(m.receivedAt) DESC LIMIT :limit""")
 suspend fun contactsNeedingPersonInsightAnalysis(limit:Int):List<String>
 @Insert(onConflict=OnConflictStrategy.IGNORE)
 suspend fun insertPersonInsightAnalysisWork(work:PersonInsightAnalysisWork):Long
 @Query("UPDATE person_insight_analysis_work SET lastAnalyzedMessageId=0,attemptCount=0,lastAttemptAt=0,enqueuedAt=:enqueuedAt WHERE contactId=:contactId")
 suspend fun invalidatePersonInsightAnalysisCursor(contactId:String,enqueuedAt:Long):Int
 @Query("UPDATE person_insight_analysis_work SET enqueuedAt=:enqueuedAt WHERE contactId=:contactId")
 suspend fun refreshPersonInsightAnalysisEnqueueTime(contactId:String,enqueuedAt:Long):Int
 @Query("""SELECT * FROM person_insight_analysis_work
  WHERE lastAnalyzedMessageId < (
   SELECT COALESCE(MAX(m.id),0) FROM social_messages m
   INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender
   LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel
   WHERE l.contactId=person_insight_analysis_work.contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0
  )
  AND (attemptCount=0 OR lastAttemptAt <= :now - CASE WHEN attemptCount>=8 THEN 21600000 ELSE (60000 * (1 << attemptCount)) END)
  ORDER BY enqueuedAt,contactId LIMIT :limit""")
 suspend fun pendingPersonInsightAnalysisWork(limit:Int,now:Long):List<PersonInsightAnalysisWork>
 @Query("UPDATE person_insight_analysis_work SET lastAnalyzedMessageId=:lastMessageId,attemptCount=0,lastAttemptAt=:analyzedAt WHERE contactId=:contactId")
 suspend fun completePersonInsightAnalysisWork(contactId:String,lastMessageId:Long,analyzedAt:Long):Int
 @Query("UPDATE person_insight_analysis_work SET attemptCount=attemptCount+1,lastAttemptAt=:attemptedAt,enqueuedAt=:attemptedAt WHERE contactId=:contactId")
 suspend fun recordPersonInsightAnalysisFailure(contactId:String,attemptedAt:Long):Int
 @Insert(onConflict=OnConflictStrategy.IGNORE)
 suspend fun insertPersonModelInsightWork(work:PersonModelInsightWork):Long
 @Query("UPDATE person_model_insight_work SET enqueuedAt=:enqueuedAt WHERE contactId=:contactId")
 suspend fun refreshPersonModelInsightEnqueueTime(contactId:String,enqueuedAt:Long):Int
 @Query("UPDATE person_model_insight_work SET lastAnalyzedMessageId=0,attemptCount=0,lastAttemptAt=0,enqueuedAt=:enqueuedAt WHERE contactId=:contactId")
 suspend fun invalidatePersonModelInsightCursor(contactId:String,enqueuedAt:Long):Int
 @Query("""SELECT * FROM person_model_insight_work
  WHERE lastAnalyzedMessageId < (
   SELECT COALESCE(MAX(m.id),0) FROM social_messages m
   INNER JOIN participant_contact_links l ON l.conversationKey=m.conversationKey AND l.senderLabel=m.sender
   LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel
   WHERE l.contactId=person_model_insight_work.contactId AND COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0
  )
  AND (attemptCount=0 OR lastAttemptAt <= :now - CASE WHEN attemptCount>=8 THEN 21600000 ELSE (60000 * (1 << attemptCount)) END)
  ORDER BY enqueuedAt,contactId LIMIT :limit""")
 suspend fun pendingPersonModelInsightWork(limit:Int,now:Long):List<PersonModelInsightWork>
 @Query("""SELECT ci.contactId FROM contact_identities ci
  INNER JOIN participant_contact_links l ON l.contactId=ci.contactId
  INNER JOIN social_messages m ON m.conversationKey=l.conversationKey AND m.sender=l.senderLabel
  LEFT JOIN participant_aliases a ON a.conversationKey=l.conversationKey AND a.senderLabel=l.senderLabel
  LEFT JOIN person_model_insight_work w ON w.contactId=ci.contactId
  WHERE COALESCE(a.isSelf,0)=0 AND m.isOutgoing=0
  GROUP BY ci.contactId
  HAVING COALESCE(w.lastAnalyzedMessageId,0)<MAX(m.id)
  ORDER BY MAX(m.receivedAt) DESC LIMIT :limit""")
 suspend fun contactsNeedingPersonModelInsightAnalysis(limit:Int):List<String>
 @Query("UPDATE person_model_insight_work SET lastAnalyzedMessageId=:lastMessageId,attemptCount=0,lastAttemptAt=:analyzedAt,enqueuedAt=:analyzedAt WHERE contactId=:contactId")
 suspend fun completePersonModelInsightWork(contactId:String,lastMessageId:Long,analyzedAt:Long):Int
 @Query("UPDATE person_model_insight_work SET attemptCount=attemptCount+1,lastAttemptAt=:attemptedAt,enqueuedAt=:attemptedAt WHERE contactId=:contactId")
 suspend fun recordPersonModelInsightFailure(contactId:String,attemptedAt:Long):Int
 @Query("DELETE FROM person_model_insight_work WHERE contactId=:contactId")
 suspend fun deletePersonModelInsightWork(contactId:String):Int
 @Query("DELETE FROM person_insight_analysis_work WHERE contactId=:contactId")
 suspend fun deletePersonInsightAnalysisWork(contactId:String):Int
 @Query("""SELECT * FROM conversation_memory_work
  WHERE attemptCount=0 OR lastAttemptAt <= :now - CASE WHEN attemptCount>=8 THEN 21600000 ELSE (60000 * (1 << attemptCount)) END
  ORDER BY enqueuedAt,conversationKey LIMIT :limit""")
 suspend fun pendingConversationMemoryWork(limit:Int,now:Long):List<ConversationMemoryWork>
 @Query("""DELETE FROM conversation_memory_work
  WHERE conversationKey=:conversationKey
  AND COALESCE((SELECT lastIndexedMessageId FROM conversation_memory_index WHERE conversationKey=:conversationKey),0)
      >= COALESCE((SELECT MAX(id) FROM social_messages WHERE conversationKey=:conversationKey),0)""")
 suspend fun completeConversationMemoryWork(conversationKey:String):Int
 @Query("UPDATE conversation_memory_work SET attemptCount=attemptCount+1,lastAttemptAt=:attemptedAt,enqueuedAt=:attemptedAt WHERE conversationKey=:conversationKey")
 suspend fun recordConversationMemoryWorkFailure(conversationKey:String,attemptedAt:Long):Int

 @Query("SELECT * FROM conversation_memory_index WHERE conversationKey=:conversationKey LIMIT 1")
 suspend fun conversationMemoryIndex(conversationKey:String):ConversationMemoryIndex?

 @Query("SELECT * FROM conversation_memory_terms WHERE conversationKey=:conversationKey ORDER BY occurrenceCount DESC, latestObservedAt DESC LIMIT :limit")
 suspend fun conversationMemoryTerms(conversationKey:String,limit:Int):List<ConversationMemoryTerm>

 @Query("SELECT * FROM conversation_memory_evidence WHERE conversationKey=:conversationKey AND term IN (:terms) AND term != '__indexed__' ORDER BY observedAt DESC LIMIT :limit")
 suspend fun conversationMemoryEvidenceForTerms(conversationKey:String,terms:List<String>,limit:Int):List<ConversationMemoryEvidence>

 @Insert(onConflict=OnConflictStrategy.IGNORE)
 suspend fun insertConversationMemoryEvidence(evidence:ConversationMemoryEvidence):Long

 @Insert(onConflict=OnConflictStrategy.IGNORE)
 suspend fun insertConversationMemorySignal(signal:ConversationMemorySignal):Long

 @Query("SELECT * FROM conversation_memory_signals WHERE conversationKey=:conversationKey AND signalType IN (:signalTypes) ORDER BY observedAt DESC LIMIT :limit")
 suspend fun conversationMemorySignalsForTypes(conversationKey:String,signalTypes:List<String>,limit:Int):List<ConversationMemorySignal>


 @Query("""INSERT INTO conversation_memory_terms (conversationKey,term,occurrenceCount,latestObservedAt,latestEvidenceMessageId)
 VALUES (:conversationKey,:term,1,:observedAt,:messageId)
 ON CONFLICT(conversationKey,term) DO UPDATE SET occurrenceCount=occurrenceCount+1,latestObservedAt=MAX(latestObservedAt,excluded.latestObservedAt),latestEvidenceMessageId=CASE WHEN excluded.latestObservedAt>=latestObservedAt THEN excluded.latestEvidenceMessageId ELSE latestEvidenceMessageId END""")
 suspend fun incrementConversationMemoryTerm(conversationKey:String,term:String,messageId:Long,observedAt:Long)

 @Query("""INSERT INTO conversation_memory_index (conversationKey,lastIndexedMessageId,indexedMessageCount,updatedAt)
 VALUES (:conversationKey,:lastMessageId,:processedCount,:updatedAt)
 ON CONFLICT(conversationKey) DO UPDATE SET lastIndexedMessageId=MAX(lastIndexedMessageId,excluded.lastIndexedMessageId),indexedMessageCount=indexedMessageCount+excluded.indexedMessageCount,updatedAt=excluded.updatedAt""")
 suspend fun advanceConversationMemoryIndexBatch(conversationKey:String,lastMessageId:Long,processedCount:Int,updatedAt:Long)


 @Query("UPDATE conversation_memory_index SET lastSignalIndexedMessageId=:lastMessageId,updatedAt=:updatedAt WHERE conversationKey=:conversationKey")
 suspend fun advanceConversationMemorySignalCursor(conversationKey:String,lastMessageId:Long,updatedAt:Long)

 @androidx.room.Transaction
 suspend fun recordConversationMemorySignalsBatch(conversationKey:String,messages:List<ConversationMemoryMessageSignals>) {
    messages.forEach { message ->
        message.signalTypes.distinct().forEach { signalType ->
            insertConversationMemorySignal(
                ConversationMemorySignal(conversationKey,signalType,message.messageId,message.observedAt,0.65f)
            )
        }
    }
    if (messages.isNotEmpty()) {
        advanceConversationMemorySignalCursor(conversationKey,messages.last().messageId,System.currentTimeMillis())
    }
 }

 @androidx.room.Transaction
 suspend fun recordConversationMemoryBatch(conversationKey:String,messages:List<ConversationMemoryMessageTerms>) {
    var newlyIndexed = 0
    messages.forEach { message ->
        val marker = insertConversationMemoryEvidence(
            ConversationMemoryEvidence(conversationKey,"__indexed__",message.messageId,message.observedAt)
        )
        if (marker != -1L) {
            newlyIndexed++
            message.terms.distinct().forEach { term ->
                val inserted = insertConversationMemoryEvidence(
                    ConversationMemoryEvidence(conversationKey,term,message.messageId,message.observedAt)
                )
                if (inserted != -1L) incrementConversationMemoryTerm(conversationKey,term,message.messageId,message.observedAt)
            }
        }
    }
    if (messages.isNotEmpty()) {
        advanceConversationMemoryIndexBatch(conversationKey,messages.last().messageId,newlyIndexed,System.currentTimeMillis())
    }
 }


 @Query("""INSERT INTO local_ai_chat_sessions (sessionId,scopeType,scopeLabel,createdAt,updatedAt)
  VALUES (:sessionId,:scopeType,:scopeLabel,:now,:now)
  ON CONFLICT(sessionId) DO UPDATE SET scopeType=excluded.scopeType,scopeLabel=excluded.scopeLabel,updatedAt=excluded.updatedAt""")
 suspend fun touchLocalAiChatSession(sessionId:String,scopeType:String,scopeLabel:String,now:Long)
 @Query("SELECT * FROM local_ai_chat_turns WHERE sessionId=:sessionId AND turnId IN (SELECT turnId FROM local_ai_chat_turns WHERE sessionId=:sessionId ORDER BY turnIndex DESC LIMIT 100) ORDER BY turnIndex ASC")
 suspend fun localAiChatTurns(sessionId:String):List<LocalAiChatTurn>
 @Query("SELECT MAX(turnIndex) FROM local_ai_chat_turns WHERE sessionId=:sessionId")
 suspend fun lastLocalAiChatTurnIndex(sessionId:String):Int?
 @Insert(onConflict=OnConflictStrategy.IGNORE)
 suspend fun insertLocalAiChatTurn(turn:LocalAiChatTurn):Long
 @Query("DELETE FROM local_ai_chat_turns WHERE sessionId=:sessionId AND turnId NOT IN (SELECT turnId FROM local_ai_chat_turns WHERE sessionId=:sessionId ORDER BY turnIndex DESC LIMIT :keep)")
 suspend fun pruneLocalAiChatTurns(sessionId:String,keep:Int=100)
 @Query("DELETE FROM local_ai_chat_turns WHERE sessionId=:sessionId")
 suspend fun clearLocalAiChatTurns(sessionId:String)
 @Query("DELETE FROM local_ai_chat_sessions WHERE sessionId=:sessionId")
 suspend fun deleteLocalAiChatSession(sessionId:String)
 @Query("""DELETE FROM local_ai_chat_sessions
  WHERE sessionId='all-conversations'
     OR sessionId='conversation:' || :conversationKey
     OR sessionId IN (SELECT 'person:' || contactId FROM participant_contact_links WHERE conversationKey=:conversationKey)""")
 suspend fun deleteLocalAiChatSessionsForConversation(conversationKey:String):Int
}
