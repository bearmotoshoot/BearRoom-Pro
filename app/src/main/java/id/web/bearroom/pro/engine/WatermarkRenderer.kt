package id.web.bearroom.pro.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import id.web.bearroom.pro.data.WatermarkConfig
import id.web.bearroom.pro.data.WatermarkMode
import id.web.bearroom.pro.data.WatermarkPosition
import kotlin.math.max

object WatermarkRenderer {

    fun apply(context: Context, target: Bitmap, config: WatermarkConfig) {
        if (config.mode == WatermarkMode.NONE) return
        val canvas = Canvas(target)
        val w = target.width.toFloat()
        val h = target.height.toFloat()
        val minSide = minOf(w, h)
        val margin = minSide * (config.marginPercent / 100f)
        val alpha = ((config.opacityPercent / 100f) * 255f).toInt().coerceIn(25, 255)

        val typeface = when (config.fontFamily) {
            "serif" -> Typeface.SERIF
            "mono" -> Typeface.MONOSPACE
            else -> Typeface.create("sans-serif", Typeface.BOLD)
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = config.textColorHex.toInt()
            this.alpha = alpha
            textSize = (minSide * (config.sizePercent / 100f) * 0.24f).coerceAtLeast(16f)
            if (config.dropShadow) {
                setShadowLayer(textSize * 0.14f, 0f, textSize * 0.06f, 0xCC000000.toInt())
            }
        }

        val logoBitmap = if (config.mode == WatermarkMode.LOGO || config.mode == WatermarkMode.TEXT_AND_LOGO) {
            config.logoUri?.let { uriStr ->
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }.getOrNull()
            }
        } else null

        val logoHeight = (minSide * (config.sizePercent / 100f) * 0.55f).coerceAtLeast(24f)
        val logoWidth = logoBitmap?.let { logoHeight * (it.width.toFloat() / it.height.coerceAtLeast(1)) } ?: 0f
        val showText = (config.mode == WatermarkMode.TEXT || config.mode == WatermarkMode.TEXT_AND_LOGO) && config.text.isNotBlank()
        val textBounds = Rect()
        if (showText) textPaint.getTextBounds(config.text, 0, config.text.length, textBounds)
        val gap = if (logoBitmap != null && showText) textPaint.textSize * 0.35f else 0f
        val totalW = logoWidth + gap + (if (showText) textBounds.width().toFloat() else 0f)
        val totalH = max(logoHeight, if (showText) textBounds.height().toFloat() else 0f)

        val logoPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { this.alpha = alpha }

        fun drawStamp(x: Float, y: Float) {
            var cursorX = x
            if (logoBitmap != null) {
                val topY = y + (totalH - logoHeight) / 2f
                canvas.drawBitmap(
                    logoBitmap,
                    null,
                    android.graphics.RectF(cursorX, topY, cursorX + logoWidth, topY + logoHeight),
                    logoPaint
                )
                cursorX += logoWidth + gap
            }
            if (showText) {
                val baseline = y + totalH / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(config.text, cursorX, baseline, textPaint)
            }
        }

        if (config.position == WatermarkPosition.TILE_DIAGONAL) {
            canvas.save()
            canvas.rotate(-28f, w / 2f, h / 2f)
            val stepX = max(totalW * 1.9f, w * 0.24f)
            val stepY = max(totalH * 3.8f, h * 0.18f)
            var row = 0
            var yy = -h * 0.4f
            while (yy < h * 1.4f) {
                var xx = -w * 0.4f + (if (row % 2 == 0) 0f else stepX * 0.5f)
                while (xx < w * 1.4f) {
                    drawStamp(xx, yy)
                    xx += stepX
                }
                yy += stepY
                row++
            }
            canvas.restore()
        } else {
            val x = when (config.position) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.CENTER_LEFT, WatermarkPosition.BOTTOM_LEFT -> margin
                WatermarkPosition.TOP_CENTER, WatermarkPosition.CENTER, WatermarkPosition.BOTTOM_CENTER -> (w - totalW) / 2f
                else -> w - totalW - margin
            }
            val y = when (config.position) {
                WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_CENTER, WatermarkPosition.TOP_RIGHT -> margin
                WatermarkPosition.CENTER_LEFT, WatermarkPosition.CENTER, WatermarkPosition.CENTER_RIGHT -> (h - totalH) / 2f
                else -> h - totalH - margin
            }
            drawStamp(x, y)
        }

        logoBitmap?.recycle()
    }
}
