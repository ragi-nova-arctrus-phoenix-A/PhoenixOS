package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationMemoryIndexerTest {
    @Test fun extractsUsefulTermsFromEnglishAndHinglishText() {
        val terms = ConversationMemoryIndexer.extractTerms(
            "Kal college project ke liye database design discuss karte hain"
        )
        assertTrue(terms.contains("college"))
        assertTrue(terms.contains("project"))
        assertTrue(terms.contains("database"))
        assertFalse(terms.contains("liye"))
        assertFalse(terms.contains("karte"))
    }

    @Test fun termExtractionIsDeterministicAndBounded() {
        val body = "travel travel plans weekend beach hotel booking train tickets"
        val first = ConversationMemoryIndexer.extractTerms(body)
        val second = ConversationMemoryIndexer.extractTerms(body)
        assertEquals(first, second)
        assertTrue(first.size <= 8)
        assertEquals("travel", first.first())
    }

    @Test fun extractsPlanCommitmentDecisionAndDateSignalsWithEvidenceTypes() {
        assertTrue(ConversationMemoryIndexer.extractSignals("We should meet tomorrow").containsAll(listOf("plan", "date")))
        assertTrue(ConversationMemoryIndexer.extractSignals("I'll send the notes next week").containsAll(listOf("commitment", "date")))
        assertTrue(ConversationMemoryIndexer.extractSignals("We agreed and finalized the plan").contains("decision"))
        assertTrue(ConversationMemoryIndexer.extractSignals("Kal milte hain, main bhej dunga").containsAll(listOf("plan", "commitment")))
        assertTrue(ConversationMemoryIndexer.extractSignals("कल मिलते हैं, मैं भेज दूँगा").containsAll(listOf("plan", "commitment")))
    }

    @Test fun indexesExplicitPreferenceAndMilestoneCandidatesWithEvidenceTypes() {
        assertTrue(ConversationMemoryIndexer.extractSignals("I really prefer tea and I love music").contains("preference"))
        assertTrue(ConversationMemoryIndexer.extractSignals("I graduated and got a new job").contains("milestone"))
        assertTrue(ConversationMemoryIndexer.extractSignals("Mujhe chai pasand hai").contains("preference"))
        assertTrue(ConversationMemoryIndexer.extractSignals("मुझे संगीत पसंद है").contains("preference"))
    }

    @Test fun indexesReminderCandidatesAcrossEnglishAndHinglish() {
        assertTrue(ConversationMemoryIndexer.extractSignals("Please remind me to call tomorrow").containsAll(listOf("reminder", "date")))
        assertTrue(ConversationMemoryIndexer.extractSignals("Yaad rakhna, kal milna hai").contains("reminder"))
        assertTrue(ConversationMemoryIndexer.extractSignals("याद दिलाना कि टिकट बुक करनी है").contains("reminder"))
    }

    @Test fun routesMemoryQuestionsAboutInterestsAndReminders() {
        assertTrue(ConversationMemoryIndexer.signalTypesForQuery("What are their hobbies and interests?").contains("preference"))
        assertTrue(ConversationMemoryIndexer.signalTypesForQuery("What did I ask you to remember?").contains("reminder"))
        assertTrue(ConversationMemoryIndexer.expandQueryTerms("hobbies").containsAll(listOf("hobbies", "hobby", "interest", "शौक")))
    }

    @Test fun routesPreferenceAndMilestoneQuestionsToTheirEvidenceTypes() {
        assertTrue(ConversationMemoryIndexer.signalTypesForQuery("What kind of music do they like?").contains("preference"))
        assertTrue(ConversationMemoryIndexer.signalTypesForQuery("Did they graduate or get selected?").contains("milestone"))
    }

    @Test fun routesQuestionsToRelevantCandidateSignalTypes() {
        val types = ConversationMemoryIndexer.signalTypesForQuery("What did we decide about the meeting tomorrow?")
        assertTrue(types.contains("decision"))
        assertTrue(types.contains("plan"))
        assertTrue(types.contains("date"))
    }

    @Test fun querySignalMatchingDoesNotMatchInsideUnrelatedWords() {
        val types = ConversationMemoryIndexer.signalTypesForQuery(
            "William likes planets and planetary science."
        )
        assertTrue(types.isEmpty())
    }

    @Test fun querySignalMatchingSupportsWholeHindiPhrasesAndAvoidsLatinSubstrings() {
        val hindi = ConversationMemoryIndexer.signalTypesForQuery("हमने कल मिलना तय किया था")
        assertTrue(hindi.contains("plan"))
        assertTrue(hindi.contains("date"))
        val unrelated = ConversationMemoryIndexer.signalTypesForQuery("I williams-ed a calendar")
        assertFalse(unrelated.contains("commitment"))
    }

    @Test fun countsEachSynonymFamilyOnceWhenRankingContext() {
        val tripQuery = ConversationMemoryIndexer.expandQueryTerms("trip").toSet()

        assertEquals(
            1,
            ConversationMemoryIndexer.countDistinctQueryConceptMatches(
                tripQuery,
                setOf("trip", "travel", "journey", "safar")
            )
        )
        assertEquals(
            1,
            ConversationMemoryIndexer.countDistinctQueryConceptMatches(
                tripQuery,
                setOf("यात्रा")
            )
        )
    }

    @Test fun countsDifferentQueryConceptsIndependently() {
        val query = ConversationMemoryIndexer.expandQueryTerms("trip plan").toSet()

        assertEquals(
            2,
            ConversationMemoryIndexer.countDistinctQueryConceptMatches(
                query,
                setOf("travel", "journey", "schedule", "planning")
            )
        )
    }

    @Test fun expandsEnglishHinglishAndHindiQueryTermsDeterministically() {
        val expanded = ConversationMemoryIndexer.expandQueryTerms("trip")
        assertTrue(expanded.containsAll(listOf("trip", "travel", "journey", "safar", "यात्रा")))
        assertEquals(expanded, ConversationMemoryIndexer.expandQueryTerms("trip"))
        assertTrue(ConversationMemoryIndexer.expandQueryTerms("पैसा").contains("money"))
    }

    @Test fun expandsAdditionalHindiAndHinglishSchoolHealthAndEventQueries() {
        val health = ConversationMemoryIndexer.expandQueryTerms("doctor")
        assertTrue(health.containsAll(listOf("doctor", "health", "hospital", "sehat", "डॉक्टर", "अस्पताल")))

        val education = ConversationMemoryIndexer.expandQueryTerms("padhai")
        assertTrue(education.containsAll(listOf("padhai", "school", "study", "पढ़ाई", "विद्यालय")))

        val wedding = ConversationMemoryIndexer.expandQueryTerms("shaadi")
        assertTrue(wedding.containsAll(listOf("shaadi", "wedding", "marriage", "विवाह")))
    }

    @Test fun queryExpansionPreservesAllBaseTermsBeforeSynonyms() {
        val expanded = ConversationMemoryIndexer.expandQueryTerms(
            "trip plan money doctor birthday",
            maxTerms = 5
        )

        assertEquals(
            listOf("trip", "plan", "money", "doctor", "birthday"),
            expanded
        )
    }

    @Test fun expandsShoppingAndTransportTermsAcrossScripts() {
        val shopping = ConversationMemoryIndexer.expandQueryTerms("dukan")
        assertTrue(shopping.containsAll(listOf("dukan", "shop", "market", "दुकान", "बाजार")))

        val transport = ConversationMemoryIndexer.expandQueryTerms("railway")
        assertTrue(transport.containsAll(listOf("railway", "train", "ticket", "स्टेशन", "ट्रेन")))
    }

    @Test fun ignoresCommonHinglishPronounsDuringQueryExpansion() {
        val expanded = ConversationMemoryIndexer.expandQueryTerms("main tumhe trip ke baare mein bataunga")
        assertTrue(expanded.contains("trip"))
        assertFalse(expanded.contains("main"))
        assertFalse(expanded.contains("tumhe"))
        assertFalse(expanded.contains("mein"))
    }

    @Test fun expandsRelationshipAndFamilyTermsAcrossScripts() {
        assertTrue(
            ConversationMemoryIndexer.expandQueryTerms("dost").containsAll(
                listOf("dost", "friend", "friends", "दोस्त", "मित्र")
            )
        )
        assertTrue(
            ConversationMemoryIndexer.expandQueryTerms("parivaar").containsAll(
                listOf("parivaar", "family", "परिवार", "घरवाले")
            )
        )
        assertTrue(
            ConversationMemoryIndexer.expandQueryTerms("bhai").containsAll(
                listOf("bhai", "brother", "भाई", "भैया")
            )
        )
    }

    @Test fun extractsDevanagariWordsIncludingCombiningMarks() {
        val terms = ConversationMemoryIndexer.extractTerms("यात्रा के लिए पैसा जमा करें")
        assertTrue(terms.contains("यात्रा"))
        assertTrue(terms.contains("पैसा"))
    }

    @Test fun boundsMessageAndQueryTextBeforeLexicalAnalysis() {
        val oversizedMessage = "x".repeat(20_000) + " we should meet tomorrow"
        assertTrue(ConversationMemoryIndexer.extractTerms(oversizedMessage).isEmpty())
        assertTrue(ConversationMemoryIndexer.extractSignals(oversizedMessage).isEmpty())

        val oversizedQuery = "x ".repeat(2_001) + "trip"
        assertTrue(ConversationMemoryIndexer.expandQueryTerms(oversizedQuery).isEmpty())
        assertTrue(ConversationMemoryIndexer.signalTypesForQuery(oversizedQuery).isEmpty())
    }

    @Test fun ignoresOversizedSingleTokensInsteadOfIndexingThemAsTopics() {
        assertTrue(ConversationMemoryIndexer.extractTerms("x".repeat(20_000)).isEmpty())
        assertTrue(ConversationMemoryIndexer.expandQueryTerms("x".repeat(4_000)).isEmpty())
    }

    @Test fun ignoresCommonHindiFunctionWordsDuringIndexingAndQueryExpansion() {
        val terms = ConversationMemoryIndexer.extractTerms("मैं और आप कल के लिए यात्रा की योजना बना रहे हैं")
        assertTrue(terms.contains("यात्रा"))
        assertTrue(terms.contains("योजना"))
        assertFalse(terms.contains("मैं"))
        assertFalse(terms.contains("और"))
        assertFalse(terms.contains("लिए"))
        assertFalse(terms.contains("रहे"))
        assertFalse(terms.contains("नहीं"))

        val expanded = ConversationMemoryIndexer.expandQueryTerms("हम कल के लिए यात्रा की योजना बनाएं")
        assertTrue(expanded.contains("यात्रा"))
        assertTrue(expanded.contains("योजना"))
        assertFalse(expanded.contains("हम"))
        assertFalse(expanded.contains("लिए"))
        assertFalse(expanded.contains("क्या"))
        assertFalse(expanded.contains("क्यों"))
    }

    @Test fun filtersAdditionalHindiPronounsAndFunctionWordsButKeepsTopicTerms() {
        val terms = ConversationMemoryIndexer.extractTerms("इस यात्रा में अपने दोस्तों के साथ बहुत कुछ हुआ")
        assertTrue(terms.contains("यात्रा"))
        assertTrue(terms.contains("दोस्तों"))
        assertFalse(terms.contains("इस"))
        assertFalse(terms.contains("अपने"))
        assertFalse(terms.contains("बहुत"))
        assertFalse(terms.contains("कुछ"))
        assertFalse(terms.contains("हुआ"))

        val expanded = ConversationMemoryIndexer.expandQueryTerms("उस यात्रा के बारे में कुछ बताओ")
        assertTrue(expanded.contains("यात्रा"))
        assertFalse(expanded.contains("उस"))
        assertFalse(expanded.contains("कुछ"))
        assertFalse(expanded.contains("बारे"))
    }

    @Test fun ignoresNumericNoiseAndShortTokens() {
        val terms = ConversationMemoryIndexer.extractTerms("ok 123 45 x2 plan 2026")
        assertFalse(terms.contains("123"))
        assertFalse(terms.contains("45"))
        assertFalse(terms.contains("ok"))
        assertTrue(terms.contains("plan"))
    }
}
