package com.bnbiswas.fieldsalesapp.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.bnbiswas.fieldsalesapp.core.time.BusinessDate
import java.util.Locale

object PhotoStamper {
    fun stamp(
        source: Bitmap,
        shopName: String,
        timestampMs: Long,
        lat: Double,
        lng: Double
    ): Bitmap {
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val textSize = (mutable.width * 0.032f).coerceIn(24f, 48f)
        val padding = textSize * 0.6f
        val barHeight = textSize * 2.8f + padding * 2

        val bgPaint = Paint().apply {
            color = Color.argb(170, 0, 0, 0)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, mutable.height - barHeight, mutable.width.toFloat(), mutable.height.toFloat(), bgPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
        }

        val line1 = shopName.take(36)
        val line2 = "${BusinessDate.formatDateTime(timestampMs)} | ${
            String.format(Locale.US, "%.5f, %.5f", lat, lng)
        }"

        val y1 = mutable.height - barHeight + padding + textSize
        val y2 = y1 + textSize * 1.3f
        canvas.drawText(line1, padding, y1, textPaint)
        canvas.drawText(line2, padding, y2, textPaint)
        return mutable
    }
}
