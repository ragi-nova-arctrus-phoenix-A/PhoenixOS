package app.socialos.intelligence

/** Formats labelled reply drafts for an explicit user-initiated clipboard action. */
object ReplyDraftCopyFormatter {
    fun format(drafts: List<ReplyDraft>, edits: Map<String, String> = emptyMap()): String =
        drafts.joinToString("\n\n") { draft ->
            val body = edits[draft.style.name] ?: draft.text
            "${draft.style.label.uppercase()}\n$body"
        }
}
