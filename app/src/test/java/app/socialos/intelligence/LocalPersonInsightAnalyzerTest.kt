package app.socialos.intelligence
import app.socialos.data.SocialMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
class LocalPersonInsightAnalyzerTest {
 private fun msg(id:Long,body:String,outgoing:Boolean=false,chat:String="chat-a")=SocialMessage(id=id,platform="test",sender=if(outgoing)"self" else "peer",body=body,receivedAt=id*1000,conversationKey=chat,isOutgoing=outgoing)
 @Test fun recurringTopicRequiresThreeSeparatePersonMessages(){val result=LocalPersonInsightAnalyzer.analyse("contact-a",listOf(msg(1,"I am planning a trip"),msg(2,"The train is booked"),msg(3,"That vacation sounds good")),10000).single();assertEquals("Recurring topic",result.insight.category);assertEquals("observed",result.insight.origin);assertEquals(3,result.evidence.size);assertEquals(1f,result.insight.confidence,0.001f)}
 @Test fun userMessagesDoNotContribute(){assertTrue(LocalPersonInsightAnalyzer.analyse("contact-a",listOf(msg(1,"trip"),msg(2,"train",true),msg(3,"holiday",true),msg(4,"journey",true)),10000).isEmpty())}
 @Test fun unrelatedMessagesDoNotCreateInsight(){assertTrue(LocalPersonInsightAnalyzer.analyse("contact-a",listOf(msg(1,"hello"),msg(2,"thanks"),msg(3,"see you")),10000).isEmpty())}
 @Test fun evidenceKeepsMessageAndConversationReferences(){val result=LocalPersonInsightAnalyzer.analyse("contact-a",listOf(msg(1,"trip soon",chat="chat-a"),msg(2,"train tomorrow",chat="chat-b"),msg(3,"holiday later",chat="chat-a")),10000).single();assertEquals(listOf(1L,2L,3L),result.evidence.map{it.messageId});assertEquals(setOf("chat-a","chat-b"),result.evidence.map{it.conversationKey}.toSet())}
 @Test fun duplicateIdsDoNotInflateEvidence(){val duplicate=msg(1,"trip");val result=LocalPersonInsightAnalyzer.analyse("contact-a",listOf(duplicate,duplicate,msg(2,"train"),msg(3,"holiday")),10000);assertEquals(3,result.single().evidence.size)}
 @Test fun idsRemainStable(){val messages=listOf(msg(1,"trip"),msg(2,"train"),msg(3,"holiday"));assertEquals(LocalPersonInsightAnalyzer.analyse("contact-a",messages,10000).single().insight.insightId,LocalPersonInsightAnalyzer.analyse("contact-a",messages,20000).single().insight.insightId)}
 @Test fun topicMatchingIsIndependentOfTurkishDeviceLocale() {
  val previousLocale = Locale.getDefault()
  try {
   Locale.setDefault(Locale.forLanguageTag("tr-TR"))
   val result = LocalPersonInsightAnalyzer.analyse(
    "contact-a",
    listOf(msg(1,"TRIP"),msg(2,"TRAIN"),msg(3,"HOLIDAY")),
    10000
   )
   assertTrue(result.single().insight.statement.contains("travel and places"))
   assertEquals(3, result.single().evidence.size)
  } finally {
   Locale.setDefault(previousLocale)
  }
 }
 @Test fun newestDuplicateMessageWinsBeforeTopicEvidenceIsCounted() {
  val staleTopic = msg(1,"trip").copy(receivedAt=1000)
  val latestNonTopic = msg(1,"hello there").copy(receivedAt=2000)
  val result = LocalPersonInsightAnalyzer.analyse(
   "contact-a",
   listOf(staleTopic, latestNonTopic, msg(2,"train"), msg(3,"holiday")),
   10000
  )
  assertTrue(result.isEmpty())
 }

 @Test fun recurringTravelTopicRecognizesHinglishMessages() {
  val result = LocalPersonInsightAnalyzer.analyse(
   "contact-a",
   listOf(
    msg(1,"Kal hum safar par chalenge"),
    msg(2,"Yatra ki planning karte hain"),
    msg(3,"Train ticket book ho gayi")
   ),
   10000
  )
  assertTrue(result.single().insight.statement.contains("travel and places"))
  assertEquals(3, result.single().evidence.size)
 }
 @Test fun recurringTravelTopicRecognizesDevanagariCombiningMarks() {
  val result = LocalPersonInsightAnalyzer.analyse(
   "contact-a",
   listOf(
    msg(1,"हम यात्रा पर जाएंगे"),
    msg(2,"सफर की तैयारी चल रही है"),
    msg(3,"ट्रेन टिकट बुक हो गई")
   ),
   10000
  )
  assertTrue(result.single().insight.statement.contains("travel and places"))
  assertEquals(3, result.single().evidence.size)
 }

 @Test fun evidenceIsBoundedAndKeepsNewestMatchingMessages() {
  val messages = (1L..75L).map { id -> msg(id, "trip planned") }
  val result = LocalPersonInsightAnalyzer.analyse("contact-a", messages, 100000).single()

  assertTrue(result.insight.statement.contains("75 separate messages"))
  assertEquals(50, result.evidence.size)
  assertEquals((26L..75L).toList(), result.evidence.map { it.messageId })
 }


 @Test fun modelObservationsRequireThreeVerifiedIncomingMessageIds() {
  val messages = listOf(msg(1,"we discussed cricket"),msg(2,"the match is tomorrow"),msg(3,"our team won"),msg(4,"I like football",true))
  val result = LocalPersonInsightAnalyzer.parseModelObservations(
   "contact-a", messages,
   "Preference | This person enjoys cricket matches. | message_ids=1,2,3",
   10000
  )
  assertEquals(1,result.size)
  assertEquals("Preference",result.single().insight.category)
  assertEquals(listOf(1L,2L,3L),result.single().evidence.map { it.messageId })
 }

 @Test fun modelCannotAttachOutgoingOrUnlinkedMessagesAsEvidence() {
  val messages = listOf(msg(1,"cricket"),msg(2,"match"),msg(3,"team"),msg(4,"user wrote this",true))
  val result = LocalPersonInsightAnalyzer.parseModelObservations(
   "contact-a", messages,
   "Preference | This person likes cricket. | message_ids=1,2,4\n" +
    "Milestone | A made-up milestone happened. | message_ids=1,2,999",
   10000
  )
  assertTrue(result.isEmpty())
 }

 @Test fun modelObservationIdsRemainStableForTheSameNormalizedClaim() {
  val messages = listOf(msg(1,"cricket"),msg(2,"match"),msg(3,"team"))
  val first = LocalPersonInsightAnalyzer.parseModelObservations("contact-a",messages,"Preference | Enjoys cricket matches. | message_ids=1,2,3",10000).single()
  val same = LocalPersonInsightAnalyzer.parseModelObservations("contact-a",messages,"Preference | Enjoys cricket matches. | message_ids=1,2,3",20000).single()
  assertEquals(first.insight.insightId,same.insight.insightId)
 }

 @Test fun distinctClaimsInTheSameCategoryKeepSeparateStableIds() {
  val messages = listOf(msg(1,"cricket"),msg(2,"match"),msg(3,"team"))
  val cricket = LocalPersonInsightAnalyzer.parseModelObservations(
   "contact-a", messages, "Preference | Enjoys cricket matches. | message_ids=1,2,3", 10000
  ).single()
  val music = LocalPersonInsightAnalyzer.parseModelObservations(
   "contact-a", messages, "Preference | Enjoys listening to music. | message_ids=1,2,3", 10000
  ).single()
  assertTrue(cricket.insight.insightId != music.insight.insightId)
  assertEquals("Preference", cricket.insight.category)
  assertEquals("Preference", music.insight.category)
 }

 @Test fun normalizedWhitespaceAndCaseDoNotChangeClaimIdentity() {
  val messages = listOf(msg(1,"cricket"),msg(2,"match"),msg(3,"team"))
  val first = LocalPersonInsightAnalyzer.parseModelObservations(
   "contact-a", messages, "Preference | Enjoys cricket matches. | message_ids=1,2,3", 10000
  ).single()
  val normalized = LocalPersonInsightAnalyzer.parseModelObservations(
   "contact-a", messages, "preference |  ENJOYS   cricket matches.  | message_ids=1,2,3", 20000
  ).single()
  assertEquals(first.insight.insightId, normalized.insight.insightId)
 }

 @Test fun repeatedModelClaimsAccumulateEvidenceAcrossSeparateArchiveBatches() {
  val firstMessages = listOf(msg(1,"cricket"),msg(2,"match"),msg(3,"team"))
  val secondMessages = listOf(msg(4,"cricket"),msg(5,"match"),msg(6,"team"))
  val first = LocalPersonInsightAnalyzer.parseModelObservations(
   "contact-a", firstMessages,
   "Preference | Enjoys cricket matches. | message_ids=1,2,3", 10000
  ).single()
  val second = LocalPersonInsightAnalyzer.parseModelObservations(
   "contact-a", secondMessages,
   "preference | ENJOYS cricket matches. | message_ids=4,5,6", 20000
  ).single()

  val merged = LocalPersonInsightAnalyzer.mergeModelDrafts(first, second)
  assertEquals(first.insight.insightId, second.insight.insightId)
  assertEquals(listOf(1L,2L,3L,4L,5L,6L), merged.evidence.map { it.messageId })
  assertEquals(10000L, merged.insight.createdAt)
  assertEquals(6000L, merged.insight.lastObservedAt)
   assertEquals(20000L, merged.insight.updatedAt)
 }


 @Test fun explicitCommunicationPreferenceIsASeparatePeopleMemoryCategory() {
  val messages = listOf(msg(1,"I prefer phone calls for important things"),msg(2,"Please call me rather than texting"),msg(3,"I find calls easier for serious plans"))
  val result = LocalPersonInsightAnalyzer.parseModelObservations(
   "contact-a", messages,
   "Communication preference | Prefers phone calls for important conversations. | message_ids=1,2,3",
   10000
  )
  assertEquals("Communication preference", result.single().insight.category)
  assertEquals(3, result.single().evidence.size)
 }

 @Test fun pagedAnalysisIncludesMoreThanFiveHundredMessagesWithBoundedEvidence() {
  val accumulator = LocalPersonInsightAnalyzer.newAccumulator("contact-a", 100000)
  val newestFirst = (1L..750L).reversed().map { id -> msg(id, "trip planned") }
  newestFirst.chunked(250).forEach(accumulator::addPage)
  val result = accumulator.finish().single()
  assertTrue(result.insight.statement.contains("750 separate messages"))
  assertTrue(result.insight.statement.contains("50 recent examples retained"))
  assertEquals(50, result.evidence.size)
  assertEquals((701L..750L).toList(), result.evidence.map { it.messageId })
 }

 @Test fun pagedAnalysisDeduplicatesRepeatedRowsWithinEachPage() {
  val accumulator = LocalPersonInsightAnalyzer.newAccumulator("contact-a", 100000)
  accumulator.addPage(
   listOf(
    msg(3, "holiday").copy(receivedAt = 3000),
    msg(2, "train").copy(receivedAt = 2000),
    msg(2, "hello").copy(receivedAt = 1500),
    msg(1, "trip").copy(receivedAt = 1000)
   )
  )
  val result = accumulator.finish().single()
  assertTrue(result.insight.statement.contains("3 separate messages"))
  assertEquals(listOf(1L, 2L, 3L), result.evidence.map { it.messageId })
 }

}
