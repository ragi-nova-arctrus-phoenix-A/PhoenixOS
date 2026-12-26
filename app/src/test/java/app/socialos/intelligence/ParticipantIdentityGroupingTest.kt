package app.socialos.intelligence

import app.socialos.data.ContactIdentity
import app.socialos.data.ParticipantCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticipantIdentityGroupingTest {
    private fun candidate(
        conversationKey: String,
        sender: String = "Aarav Mehta",
        linkedContactId: String? = null
    ) = ParticipantCandidate(
        conversationKey = conversationKey,
        conversationLabel = "Chat $conversationKey",
        senderLabel = sender,
        messageCount = 12,
        linkedContactId = linkedContactId,
        linkedContactName = null
    )

    @Test
    fun exactSavedIdentifierRanksAboveRepeatedNameOnlyEvidence() {
        val saved = ContactIdentity(
            contactId = "person-phone",
            displayName = "Aarav Mehta",
            createdAt = 1L,
            updatedAt = 1L,
            phoneNumbers = "9876543210"
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", "Aarav Mehta"),
                candidate("tg-2", "Aarav Mehta"),
                candidate("sms-3", "9876543210")
            ),
            listOf(saved)
        )

        assertEquals("phone:9876543210", groups.first().normalizedLabel)
        assertTrue(groups.first().rankingScore > groups.last().rankingScore)
        assertTrue(groups.first().evidenceStrength.startsWith("Strong"))
    }

    @Test
    fun suppressesNameSuggestionWhenSameLabelIsAlreadyLinkedToDifferentPeople() {
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", linkedContactId = "person-1"),
                candidate("tg-2", linkedContactId = "person-2"),
                candidate("sms-3")
            ),
            emptyList()
        )
        assertTrue(groups.isEmpty())
    }

    @Test
    fun reusesOneConsistentExistingLinkForUnlinkedOccurrences() {
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", linkedContactId = "person-1"),
                candidate("tg-2"),
                candidate("sms-3")
            ),
            emptyList()
        )
        assertEquals(1, groups.size)
        assertEquals("person-1", groups.single().matchingContactId)
        assertEquals(2, groups.single().candidates.size)
        assertTrue(groups.single().matchReason.contains("already linked"))
    }

    @Test
    fun suppressesPhoneSuggestionWhenSavedOwnerConflictsWithConfirmedLink() {
        val saved = ContactIdentity(
            contactId = "person-saved",
            displayName = "Aarav Mehta",
            createdAt = 1L,
            updatedAt = 1L,
            phoneNumbers = "9876543210"
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", "9876543210", linkedContactId = "person-linked"),
                candidate("tg-2", "9876543210")
            ),
            listOf(saved)
        )
        assertTrue(groups.isEmpty())
    }

    @Test
    fun exactPhoneMatchRanksAboveExactSavedNameMatch() {
        val saved = ContactIdentity("person-1", "Aarav Mehta", 1L, 1L, phoneNumbers = "9876543210")
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("wa-1"), candidate("tg-2"), candidate("sms-3", "9876543210")),
            listOf(saved)
        )
        assertEquals("phone:9876543210", groups.first().normalizedLabel)
        assertTrue(groups.first().rankingScore > groups.last().rankingScore)
        assertEquals("Strong · exact phone/email match", groups.first().evidenceStrength)
        assertEquals("Corroborated · exact saved name", groups.last().evidenceStrength)
    }
    @Test
    fun suppressesSavedNameMatchWhenItConflictsWithExistingConfirmedLink() {
        val saved = ContactIdentity("saved-person", "Aarav Mehta", 1L, 1L)
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", "Aarav Mehta", linkedContactId = "confirmed-person"),
                candidate("tg-2", "Aarav Mehta")
            ),
            listOf(saved)
        )
        assertTrue(groups.isEmpty())
    }

    @Test
    fun suppressesEmailMatchWhenItConflictsWithExistingConfirmedLink() {
        val saved = ContactIdentity(
            contactId = "saved-person",
            displayName = "Aarav Mehta",
            createdAt = 1L,
            updatedAt = 1L,
            emailAddresses = "aarav@example.com"
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("meta-1", "aarav@example.com", linkedContactId = "confirmed-person"),
                candidate("meta-2", "aarav@example.com")
            ),
            listOf(saved)
        )
        assertTrue(groups.isEmpty())
    }

    @Test
    fun reusesOneConsistentConfirmedEmailOwnerForUnlinkedOccurrence() {
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("meta-1", "aarav@example.com", linkedContactId = "confirmed-person"),
                candidate("meta-2", "aarav@example.com")
            ),
            emptyList()
        )
        assertEquals(1, groups.size)
        assertEquals("confirmed-person", groups.single().matchingContactId)
        assertTrue(groups.single().matchReason.contains("already linked"))
    }
    @Test
    fun groupsExactFullNamesAcrossDifferentConversations() {
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("wa-1"), candidate("telegram-2")),
            emptyList()
        )

        assertEquals(1, groups.size)
        assertEquals("Aarav Mehta", groups.single().senderLabel)
        assertEquals(2, groups.single().conversationCount)
        assertEquals(24, groups.single().messageCount)
        assertEquals("Corroborated · repeated sender label", groups.single().evidenceStrength)
        assertNull(groups.single().matchingContactId)
    }

    @Test
    fun normalizesCaseSpacingAndDiacriticsWithoutFuzzyMerging() {
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", "José  García"),
                candidate("telegram-2", "Jose Garcia"),
                candidate("signal-3", "Jose Garci")
            ),
            emptyList()
        )

        assertEquals(1, groups.size)
        assertEquals(2, groups.single().conversationCount)
    }

    @Test
    fun doesNotSuggestSingleWordOrGenericSenderLabels() {
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", "Mom"),
                candidate("wa-2", "Mom"),
                candidate("tg-1", "Admin"),
                candidate("tg-2", "Admin"),
                candidate("d-1", "Deleted Account"),
                candidate("d-2", "Deleted Account")
            ),
            emptyList()
        )

        assertTrue(groups.isEmpty())
    }

    @Test
    fun ignoresAlreadyLinkedRowsAndRequiresDistinctConversations() {
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1"),
                candidate("wa-1"),
                candidate("tg-2", linkedContactId = "person-1")
            ),
            emptyList()
        )

        assertTrue(groups.isEmpty())
    }

    @Test
    fun resolvesOnlyOneExactExistingContact() {
        val person = ContactIdentity("person-1", "Aarav Mehta", 1L, 1L)
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("wa-1"), candidate("tg-2")),
            listOf(person)
        )

        assertEquals("person-1", groups.single().matchingContactId)
    }

    @Test
    fun suppressesSuggestionWhenSeveralSavedPeopleShareTheName() {
        val people = listOf(
            ContactIdentity("person-1", "Aarav Mehta", 1L, 1L),
            ContactIdentity("person-2", "Aarav Mehta", 2L, 2L)
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("wa-1"), candidate("tg-2")),
            people
        )

        assertTrue(groups.isEmpty())
    }

    @Test
    fun exactAddressBookPhoneMatchSuggestsExistingPerson() {
        val person = ContactIdentity(
            contactId = "person-phone",
            displayName = "Aarav Mehta",
            createdAt = 1L,
            updatedAt = 1L,
            phoneNumbers = "+91 98765 43210"
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(
                candidate("wa-1", "+91 98765 43210"),
                candidate("telegram-2", "919876543210")
            ),
            listOf(person)
        )

        assertEquals(1, groups.size)
        assertEquals("person-phone", groups.single().matchingContactId)
        assertTrue(groups.single().matchReason.contains("phone-number"))
    }

    @Test
    fun ambiguousPhoneSharedBySeveralContactsIsNotSuggested() {
        val people = listOf(
            ContactIdentity("person-1", "Aarav Mehta", 1L, 1L, phoneNumbers = "9876543210"),
            ContactIdentity("person-2", "Rohan Mehta", 2L, 2L, phoneNumbers = "9876543210")
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("wa-1", "9876543210")),
            people
        )

        assertTrue(groups.isEmpty())
    }

    @Test
    fun exactEmailMatchSuggestsOneSavedPersonCaseInsensitively() {
        val person = ContactIdentity(
            contactId = "person-email",
            displayName = "Aarav Mehta",
            createdAt = 1L,
            updatedAt = 1L,
            emailAddresses = "AARAV.Mehta@example.com"
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("meta-1", "aarav.mehta@example.com")),
            listOf(person)
        )

        assertEquals(1, groups.size)
        assertEquals("person-email", groups.single().matchingContactId)
        assertTrue(groups.single().matchReason.contains("email-address"))
    }

    @Test
    fun emailSharedBySeveralSavedPeopleIsNotSuggested() {
        val people = listOf(
            ContactIdentity("person-1", "Aarav Mehta", 1L, 1L, emailAddresses = "shared@example.com"),
            ContactIdentity("person-2", "Rohan Mehta", 2L, 2L, emailAddresses = "shared@example.com")
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("meta-1", "shared@example.com")),
            people
        )

        assertTrue(groups.isEmpty())
    }

    @Test
    fun malformedEmailSenderIsNotSuggested() {
        val person = ContactIdentity(
            contactId = "person-email",
            displayName = "Aarav Mehta",
            createdAt = 1L,
            updatedAt = 1L,
            emailAddresses = "aarav@example.com"
        )
        val groups = suggestParticipantIdentityGroups(
            listOf(candidate("meta-1", "aarav@@example")),
            listOf(person)
        )

        assertTrue(groups.isEmpty())
        assertNull(normalizeEmailIdentity("not-an-email"))
    }

    @Test
    fun phoneMatchRequiresACompletePlausibleNumber() {
        assertNull(normalizePhoneIdentity("12345"))
        assertNull(normalizePhoneIdentity("abc"))
        // Formatting is removed, but country codes are preserved; no suffix/country guessing.
        assertEquals("919876543210", normalizePhoneIdentity("+91 98765 43210"))
    }
    @Test
    fun onlyUniqueExactPhoneAndEmailMatchesAreEligibleForAutomaticLinking() {
        val phone = ContactIdentity("phone-person", "Aarav Mehta", 1L, 1L, phoneNumbers = "9876543210")
        val email = ContactIdentity("email-person", "Rohan Mehta", 1L, 1L, emailAddresses = "rohan@example.com")
        val suggestions = suggestParticipantIdentityGroups(
            listOf(candidate("wa", "9876543210"), candidate("meta", "rohan@example.com")),
            listOf(phone, email)
        )
        assertEquals(2, suggestions.size)
        assertTrue(suggestions.all(::canAutomaticallyLinkParticipantGroup))
    }

    @Test
    fun nameOnlyIdentityMatchesAlwaysWaitForUserConfirmation() {
        val saved = ContactIdentity("saved-person", "Aarav Mehta", 1L, 1L)
        val suggestions = suggestParticipantIdentityGroups(
            listOf(candidate("wa", "Aarav Mehta"), candidate("meta", "Aarav Mehta")),
            listOf(saved)
        )
        assertEquals(1, suggestions.size)
        assertTrue(!canAutomaticallyLinkParticipantGroup(suggestions.single()))
        assertEquals("saved-person", suggestions.single().matchingContactId)
    }

    @Test
    fun uniqueSendersBecomeProvisionalPeopleWhileAmbiguousNamesStayForReview() {
        val candidates = listOf(
            candidate("wa", "Aarav Mehta"),
            candidate("meta", "Aarav Mehta"),
            candidate("wa", "Mom")
        )
        val plan = planParticipantIdentityOrganization("wa", candidates, emptyList())
        assertEquals(1, plan.reviewGroups.size)
        assertEquals(1, plan.provisionalCandidates.size)
        assertEquals("Mom", plan.provisionalCandidates.single().senderLabel)
    }

    @Test
    fun genericSelfAndUnknownLabelsNeverBecomeProvisionalPeople() {
        listOf("You", "Admin", "Unknown sender", "Deleted Account", "Participant").forEach { label ->
            assertTrue(!isUsableProvisionalPersonLabel(label))
        }
    }

    @Test
    fun oneExactSavedNameMatchIsPresentedForReviewRatherThanAutoLinked() {
        val saved = ContactIdentity("saved-person", "Aarav Mehta", 1L, 1L)
        val suggestions = suggestParticipantIdentityGroups(
            listOf(candidate("wa", "Aarav Mehta")),
            listOf(saved)
        )
        assertEquals(1, suggestions.size)
        assertEquals("saved-person", suggestions.single().matchingContactId)
        assertTrue(!canAutomaticallyLinkParticipantGroup(suggestions.single()))
    }

}