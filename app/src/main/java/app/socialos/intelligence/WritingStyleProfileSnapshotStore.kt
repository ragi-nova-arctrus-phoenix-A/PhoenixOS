package app.socialos.intelligence

import app.socialos.data.SocialMessage
import app.socialos.data.WritingStyleProfileSnapshot
import java.security.MessageDigest

/** Persists aggregate-only metrics for the explicitly approved outgoing baseline. */
object WritingStyleProfileSnapshotStore {
    // Increment when the aggregate feature calculation changes so old snapshots rebuild.
    private const val ALGORITHM_VERSION = 1

    fun fingerprint(messages: List<SocialMessage>): String {
        val stableIds = messages.asSequence()
            .filter { it.id > 0L && it.isOutgoing && it.body.isNotBlank() }
            .map { it.id }
            .distinct()
            .sorted()
            .joinToString(",")
        return MessageDigest.getInstance("SHA-256")
            .digest(("writing-style-profile-v" + ALGORITHM_VERSION + "|" + stableIds).toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    }

    fun create(profile: CommunicationStyleProfile, messages: List<SocialMessage>, now: Long): WritingStyleProfileSnapshot =
        WritingStyleProfileSnapshot(
            messageCount = profile.messageCount,
            averageWords = profile.averageWords,
            shortMessagePercent = profile.shortMessagePercent,
            questionPercent = profile.questionPercent,
            exclamationPercent = profile.exclamationPercent,
            emojiMessagePercent = profile.emojiMessagePercent,
            lowercaseStartPercent = profile.lowercaseStartPercent,
            greetingPercent = profile.greetingPercent,
            sourceFingerprint = fingerprint(messages),
            updatedAt = now
        )

    fun isCurrent(snapshot: WritingStyleProfileSnapshot?, approvedMessages: List<SocialMessage>): Boolean =
        snapshot != null && snapshot.sourceFingerprint == fingerprint(approvedMessages)

    fun toProfile(snapshot: WritingStyleProfileSnapshot): CommunicationStyleProfile =
        CommunicationStyleProfile(
            messageCount = snapshot.messageCount,
            averageWords = snapshot.averageWords,
            shortMessagePercent = snapshot.shortMessagePercent,
            questionPercent = snapshot.questionPercent,
            exclamationPercent = snapshot.exclamationPercent,
            emojiMessagePercent = snapshot.emojiMessagePercent,
            lowercaseStartPercent = snapshot.lowercaseStartPercent,
            greetingPercent = snapshot.greetingPercent
        )
}
