package com.stempeldokumen.app.imaging

import android.graphics.Paint
import android.graphics.Typeface
import com.stempeldokumen.app.domain.TextMetrics

/** [TextMetrics] backed by android.graphics.Paint with the bundled Roboto Bold typeface. */
class AndroidTextMetrics(typeface: Typeface) : TextMetrics {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        this.typeface = typeface
        textAlign = Paint.Align.LEFT
    }

    override fun measureText(text: String, fontSize: Float): Float {
        paint.textSize = fontSize
        return paint.measureText(text)
    }

    override fun ascent(fontSize: Float): Float {
        paint.textSize = fontSize
        return -paint.fontMetrics.ascent
    }

    override fun descent(fontSize: Float): Float {
        paint.textSize = fontSize
        return paint.fontMetrics.descent
    }
}
