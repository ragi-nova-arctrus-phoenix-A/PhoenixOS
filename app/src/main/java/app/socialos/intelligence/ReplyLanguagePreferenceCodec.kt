package app.socialos.intelligence

/**
 * Stable preference encoding for the reply output language.
 * Unknown or missing values intentionally fall back to English.
 */
object ReplyLanguagePreferenceCodec {
    const val STORAGE_KEY = "reply_language"

    fun decode(storedValue: String?): ReplyLanguagePreference =
        when (storedValue?.trim()?.uppercase(java.util.Locale.ROOT)) {
            ReplyLanguagePreference.HINGLISH.name -> ReplyLanguagePreference.HINGLISH
            else -> ReplyLanguagePreference.ENGLISH
        }

    fun encode(preference: ReplyLanguagePreference): String = preference.name
}
