package app.socialos.intelligence
import app.socialos.data.PersonInsight
import app.socialos.data.PersonInsightEvidence
import app.socialos.data.SocialMessage
import java.security.MessageDigest
/** Deterministic local topic observations only; never infers personality, feelings, demographics, or relationships. */
object LocalPersonInsightAnalyzer {
 private data class Topic(val key:String,val label:String,val terms:Set<String>)
 private val topics=listOf(
  Topic("study","Study and learning",setOf("study","studying","exam","exams","homework","assignment","class","school","college","revision")),
  Topic("work","Work and projects",setOf("work","working","project","projects","office","meeting","deadline","task")),
  Topic("travel","Travel and places",setOf("travel","trip","trips","train","flight","hotel","journey","vacation","holiday")),
  Topic("food","Food and meals",setOf("food","lunch","dinner","breakfast","recipe","restaurant","cooking","coffee")),
  Topic("entertainment","Movies and entertainment",setOf("movie","movies","film","films","series","episode","show","music","song","songs")),
  Topic("sports","Sports and games",setOf("sport","sports","cricket","football","match","matches","game","games","team")),
  Topic("technology","Technology",setOf("technology","tech","computer","phone","app","apps","software","coding","code","programming"))
 )
 data class Draft(val insight:PersonInsight,val evidence:List<PersonInsightEvidence>)
 fun analyse(contactId:String,messages:List<SocialMessage>,now:Long):List<Draft>{
  require(contactId.isNotBlank())
  val authored=messages.asSequence().filter{!it.isOutgoing&&it.id>0L&&it.body.isNotBlank()}.distinctBy{it.id}.toList()
  if(authored.size<3)return emptyList()
  return topics.mapNotNull{topic->
   val matches=authored.filter{m->m.body.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter(String::isNotBlank).any{it in topic.terms}}
   if(matches.size<3)return@mapNotNull null
   val id=stableId(contactId,topic.key)
   val evidence=matches.map{PersonInsightEvidence(id,it.id,it.conversationKey,it.receivedAt)}
   val prevalence=(matches.size.toFloat()/authored.size.toFloat()).coerceIn(0f,1f)
   Draft(PersonInsight(id,contactId,"Recurring topic","This person has discussed ${topic.label.lowercase()} in ${matches.size} separate messages.",prevalence,"observed","active",now,now,matches.maxOf{it.receivedAt}),evidence)
  }
 }
 private fun stableId(contactId:String,key:String):String=MessageDigest.getInstance("SHA-256").digest("$contactId|recurring_topic|$key".toByteArray(Charsets.UTF_8)).take(16).joinToString(""){"%02x".format(it)}
}
