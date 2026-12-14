package com.example.timeapk.ui.detail

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import androidx.compose.ui.graphics.toArgb
import com.example.timeapk.ui.common.solveSingleLineFontSizeSp

const val SHARE_IMAGE_WIDTH_PX = 1080
const val SHARE_IMAGE_HEIGHT_PX = 1350

class EventShareImageRenderer {
    fun render(data: EventShareCardData): Bitmap {
        return createBitmap(SHARE_IMAGE_WIDTH_PX, SHARE_IMAGE_HEIGHT_PX).also { bitmap ->
            val canvas = Canvas(bitmap)
            drawShareCard(canvas, data)
        }
    }

    fun renderPreview(data: EventShareCardData, scale: Float = 0.5f): Bitmap {
        val safeScale = scale.coerceIn(0.25f, 1f)
        val width = (SHARE_IMAGE_WIDTH_PX * safeScale).toInt().coerceAtLeast(1)
        val height = (SHARE_IMAGE_HEIGHT_PX * safeScale).toInt().coerceAtLeast(1)
        return createBitmap(width, height).also { bitmap ->
            val canvas = Canvas(bitmap)
            canvas.scale(safeScale, safeScale)
            drawShareCard(canvas, data)
        }
    }

    private fun drawShareCard(canvas: Canvas, data: EventShareCardData) {
        val palette = when (data.paper) {
            SharePaper.Xuan -> Palette(0xFFF6F3EB, 0xFFFFFCF5, 0xFF242E2A, 0xFF59635D, 0xFFA3462A)
            SharePaper.Ink -> Palette(0xFF1B2220, 0xFF242E29, 0xFFEEECE3, 0xFFBAC7BD, 0xFFE29881)
            SharePaper.Celadon -> Palette(0xFFDDE6E0, 0xFFE8EEE6, 0xFF242E2A, 0xFF475C57, 0xFF3E6675)
        }
        val (surround, paper, ink, mutedInk, seal) = palette
        val selectedAccent = withAlpha(data.accentColor.toArgb(), 255)
        val accent = if (ColorUtils.calculateContrast(selectedAccent, paper) >= 4.5) selectedAccent else seal
        val paperWash = withAlpha(accent, 18)
        val typeface = data.typeface ?: Typeface.DEFAULT

        canvas.drawColor(surround)
        val bounds = RectF(54f, 54f, 1026f, 1296f)
        val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = paper
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(bounds, 20f, 20f, surfacePaint)
        surfacePaint.color = paperWash
        canvas.drawRoundRect(bounds, 20f, 20f, surfacePaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accent, 92)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        data.backgroundImage?.takeIf { !it.isRecycled }?.let { image ->
            drawCardImage(canvas, image, bounds, if (data.paper == SharePaper.Ink) 22 else 42)
        }
        drawPaperTexture(canvas, ink)
        canvas.drawRoundRect(bounds, 20f, 20f, borderPaint)

        val categoryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 43f
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        val category = TextUtils.ellipsize(data.categoryLabel, categoryPaint, 730f, TextUtils.TruncateAt.END).toString()
        val sealHalfWidth = categoryPaint.measureText(category) / 2f + 22f
        canvas.drawRoundRect(540f - sealHalfWidth, 103f, 540f + sealHalfWidth, 180f, 8f, 8f, borderPaint)
        canvas.drawText(category, 540f, 154f, categoryPaint)

        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 42f
            this.typeface = typeface
        }
        val dateLayout = buildStaticLayout(data.dateText, datePaint, 790, maxLines = 1)
        val dateTop = 207f
        drawStaticLayout(canvas, dateLayout, 540f, dateTop)
        var y = dateTop + dateLayout.height

        data.lunarText?.let { lunar ->
            val lunarPaint = TextPaint(datePaint).apply { textSize = 36f }
            val lunarLayout = buildStaticLayout(lunar, lunarPaint, 790, maxLines = 1)
            val lunarTop = y + 8f
            drawStaticLayout(canvas, lunarLayout, 540f, lunarTop)
            y = lunarTop + lunarLayout.height
        }

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(ink, 42)
            strokeWidth = 2f
        }
        val topDividerY = maxOf(335f, y + 24f)
        canvas.drawLine(240f, topDividerY, 840f, topDividerY, dividerPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(ink, 235)
            textSize = if (data.title.length > 12) 62f else 82f
            this.typeface = typeface
        }
        val titleLayout = buildStaticLayout(data.title, titlePaint, 800, maxLines = 3)
        val numberTypeface = data.numberTypeface ?: typeface
        val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            fontFeatureSettings = "tnum"
            this.typeface = numberTypeface
        }
        val maxTimeTextSize = if (data.timeText.length > 8) 96f else 121f
        timePaint.textSize = solveSingleLineFontSizeSp(maxTimeTextSize, 40f) { candidatePx ->
            timePaint.textSize = candidatePx
            timePaint.measureText(data.timeText) <= 820f
        }
        val timeLayout = buildStaticLayout(data.timeText, timePaint, 820, maxLines = 1)
        val timeLabelLayout = data.timeLabel.takeIf { it.isNotBlank() }?.let { label ->
            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedInk
                textSize = 44f
                this.typeface = typeface
            }
            buildStaticLayout(label, labelPaint, 820, maxLines = 1)
        }
        val noteLayout = data.note?.takeIf { it.isNotBlank() }?.let { note ->
            val notePaint = TextPaint(datePaint).apply { textSize = 36f }
            buildStaticLayout(note, notePaint, 760, maxLines = 2)
        }

        val fixedTextHeight = titleLayout.height +
            timeLayout.height +
            (timeLabelLayout?.height ?: 0) +
            (noteLayout?.height ?: 0)
        val contentCeiling = 1140f
        val availableHeight = (contentCeiling - topDividerY).coerceAtLeast(fixedTextHeight.toFloat() + 60f)
        val defaultGaps = 64f + 56f + 40f +
            (if (timeLabelLayout != null) 20f else 0f) +
            (if (noteLayout != null) 34f else 0f)
        val maxGapBudget = (availableHeight - fixedTextHeight).coerceAtLeast(40f)
        val gapScale = (maxGapBudget / defaultGaps).coerceIn(0.45f, 1.35f)

        val titleTop = maxOf(topDividerY + 48f * gapScale, if (titleLayout.lineCount <= 2) 399f else topDividerY + 36f * gapScale)
        drawStaticLayout(canvas, titleLayout, 540f, titleTop)

        val midDividerY = maxOf(686f, titleTop + titleLayout.height + 44f * gapScale)
            .coerceAtMost(contentCeiling - (timeLayout.height + (timeLabelLayout?.height ?: 0) + (noteLayout?.height ?: 0) + 64f))
        canvas.drawLine(280f, midDividerY, 800f, midDividerY, dividerPaint)

        val timeTop = midDividerY + 36f * gapScale
        drawStaticLayout(canvas, timeLayout, 540f, timeTop)
        var lowerY = timeTop + timeLayout.height

        timeLabelLayout?.let { labelLayout ->
            val labelTop = lowerY + 18f * gapScale
            drawStaticLayout(canvas, labelLayout, 540f, labelTop)
            lowerY = labelTop + labelLayout.height
        }

        noteLayout?.let { nLayout ->
            val noteTop = (lowerY + 34f * gapScale).coerceAtMost(contentCeiling - nLayout.height)
            drawStaticLayout(canvas, nLayout, 540f, noteTop)
        }

        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 38f
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(data.brandText, 540f, 1220f, brandPaint)
    }

    private data class Palette(val surround: Int, val paper: Int, val ink: Int, val mutedInk: Int, val seal: Int) {
        constructor(surround: Long, paper: Long, ink: Long, mutedInk: Long, seal: Long) :
            this(surround.toInt(), paper.toInt(), ink.toInt(), mutedInk.toInt(), seal.toInt())
    }

    private fun drawPaperTexture(canvas: Canvas, ink: Int) {
        canvas.drawPoints(PAPER_TEXTURE_POINTS, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(ink, 14)
            strokeWidth = 2f
            strokeCap = Paint.Cap.ROUND
        })
    }

    private fun buildStaticLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        maxLines: Int
    ): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setMaxLines(maxLines)
            .setLineSpacing(0f, 1f)
            .build()
    }

    private fun drawStaticLayout(
        canvas: Canvas,
        layout: StaticLayout,
        centerX: Float,
        topY: Float
    ) {
        canvas.withTranslation(centerX - layout.width / 2f, topY) {
            layout.draw(this)
        }
    }

    private companion object {
        private val PAPER_TEXTURE_POINTS: FloatArray by lazy {
            val random = java.util.Random(434L)
            FloatArray(16_000) { index ->
                if (index % 2 == 0) 76f + random.nextFloat() * 928f
                else 76f + random.nextFloat() * 1198f
            }
        }
    }

    /** 配图按居中裁切铺满卡片，低透明度保证文字对比度。 */
    private fun drawCardImage(canvas: Canvas, image: Bitmap, bounds: RectF, opacity: Int) {
        val scale = maxOf(bounds.width() / image.width, bounds.height() / image.height)
        val drawWidth = image.width * scale
        val drawHeight = image.height * scale
        val left = bounds.centerX() - drawWidth / 2f
        val top = bounds.centerY() - drawHeight / 2f
        val clip = android.graphics.Path().apply {
            addRoundRect(bounds, 20f, 20f, android.graphics.Path.Direction.CW)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = opacity }
        canvas.withSave {
            clipPath(clip)
            drawBitmap(image, null, RectF(left, top, left + drawWidth, top + drawHeight), paint)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
    }
}
