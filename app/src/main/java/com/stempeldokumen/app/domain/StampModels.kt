package com.stempeldokumen.app.domain

import android.net.Uri

/** Canonical stamp fields (trimmed, collapsed whitespace, charset-validated, 1..60 chars). */
data class StampFields(val purpose: String, val recipient: String) {
    val isValid: Boolean
        get() = StampTextRules.isValidCanonical(purpose) && StampTextRules.isValidCanonical(recipient)

    companion object {
        val EMPTY = StampFields("", "")
    }
}

/** Everything the stamp engine needs to render: canonical fields plus Indonesian date text. */
data class StampData(val fields: StampFields, val dateText: String)

/** Result of a successful save to MediaStore. */
data class SavedStamp(val uri: Uri, val displayName: String, val relativePath: String)
