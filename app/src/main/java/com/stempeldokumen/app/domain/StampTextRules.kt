package com.stempeldokumen.app.domain

/**
 * Input rules for the two stamp fields (FITUR §F-03, §5.1).
 *
 * Filtering is done per character so forbidden characters (emoji, control chars, newlines,
 * non-ASCII punctuation) never enter the field, including through paste.
 */
object StampTextRules {
    const val MAX_LENGTH = 60
    private const val PUNCTUATION = " .,&'()/+-:\""

    fun isAllowed(ch: Char): Boolean =
        (ch in 'A'..'Z') || (ch in 'a'..'z') || (ch in '0'..'9') || PUNCTUATION.indexOf(ch) >= 0

    /** Keep only allowed characters, stopping at [MAX_LENGTH] accepted characters. */
    fun filterInput(raw: String): String {
        val builder = StringBuilder(minOf(raw.length, MAX_LENGTH))
        for (ch in raw) {
            if (builder.length >= MAX_LENGTH) break
            if (isAllowed(ch)) builder.append(ch)
        }
        return builder.toString()
    }

    /** Trim leading/trailing whitespace and collapse any whitespace run to one ASCII space. */
    fun canonicalize(raw: String): String {
        val builder = StringBuilder(raw.length)
        var pendingSpace = false
        for (ch in raw) {
            if (ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r') {
                if (builder.isNotEmpty()) pendingSpace = true
            } else {
                if (pendingSpace) {
                    builder.append(' ')
                    pendingSpace = false
                }
                builder.append(ch)
            }
        }
        return builder.toString()
    }

    /** Raw field values (as typed) -> canonical fields safe to render. */
    fun toFields(purposeRaw: String, recipientRaw: String): StampFields = StampFields(
        purpose = canonicalize(filterInput(purposeRaw)),
        recipient = canonicalize(filterInput(recipientRaw)),
    )

    /** Validate a value that is already supposed to be canonical. */
    fun isValidCanonical(value: String): Boolean =
        value.isNotEmpty() &&
            value.length <= MAX_LENGTH &&
            value.all(::isAllowed) &&
            canonicalize(value) == value
}
