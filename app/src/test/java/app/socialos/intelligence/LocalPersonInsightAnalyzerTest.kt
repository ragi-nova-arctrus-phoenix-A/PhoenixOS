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

 @Test fun streamingPagesMatchOneShotAnalysisAcrossCompleteHistory() {
  val messages = (1L..1_275L).map { id ->
   msg(id, if (id % 3L == 0L) "trip planned" else if (id % 3L == 1L) "train tomorrow" else "holiday later", chat = "chat-${id % 4L}")
  }.reversed()
  val oneShot = LocalPersonInsightAnalyzer.analyse("contact-a", messages, 99_000)
  val accumulator = LocalPersonInsightAnalyzer.newAccumulator("contact-a", 99_000)
  messages.chunked(125).forEach(accumulator::addNewestFirst)
  val streamed = accumulator.finish()

  assertEquals(oneShot.map { it.insight.statement }, streamed.map { it.insight.statement })
  assertEquals(oneShot.map { it.insight.confidence }, streamed.map { it.insight.confidence })
  assertEquals(oneShot.map { it.evidence.map { item -> item.messageId } }, streamed.map { it.evidence.map { item -> item.messageId } })
  assertEquals(1_275, accumulator.processedMessageCount())
 }

 @Test fun streamingAnalysisBoundsEvidenceToNewestFiftyWithoutHistorySizedDedupState() {
  val messages = (1L..80L).map { id -> msg(id, "trip planned") }.reversed()
  val accumulator = LocalPersonInsightAnalyzer.newAccumulator("contact-a", 99_000)
  accumulator.addNewestFirst(messages.take(40))
  accumulator.addNewestFirst(messages.drop(40))

  val result = accumulator.finish().single()
  assertTrue(result.insight.statement.contains("80 separate messages"))
  assertEquals(50, result.evidence.size)
  assertEquals((31L..80L).toList(), result.evidence.map { it.messageId })
  assertEquals(80, accumulator.processedMessageCount())
 }

}
