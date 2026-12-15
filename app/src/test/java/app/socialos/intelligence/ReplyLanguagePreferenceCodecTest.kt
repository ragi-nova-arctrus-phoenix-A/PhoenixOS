package app.socialos.intelligence

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplyLanguagePreferenceCodecTest {
    @Test fun missingPreferenceDefaultsToEnglish() {
        assertEquals(
            ReplyLanguagePreference.ENGLISH,
            ReplyLanguagePreferenceCodec.decode(null)
        )
    }

    @Test fun unknownOrMalformedPreferenceDefaultsToEnglish() {
        listOf("", "unknown", "hindi", "ENGLISH ", " HINGLISH-extra ").forEach { value ->
            assertEquals(
                ReplyLanguagePreference.ENGLISH,
                ReplyLanguagePreferenceCodec.decode(value)
            )
        }
    }

    @Test fun decodesHinglishCaseInsensitivelyAndWithWhitespace() {
        assertEquals(
            ReplyLanguagePreference.HINGLISH,
            ReplyLanguagePreferenceCodec.decode("  hinglish ")
        )
    }

    @Test fun bothSupportedPreferencesRoundTrip() {
        ReplyLanguagePreference.entries.forEach { preference ->
            assertEquals(
                preference,
                ReplyLanguagePreferenceCodec.decode(ReplyLanguagePreferenceCodec.encode(preference))
            )
        }
    }
}
