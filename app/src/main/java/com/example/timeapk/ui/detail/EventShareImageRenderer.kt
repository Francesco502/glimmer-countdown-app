package com.example.timeapk.ui.detail

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import com.example.timeapk.ui.common.solveSingleLineFontSizeSp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

const val SHARE_IMAGE_WIDTH_PX = 1080
const val SHARE_IMAGE_HEIGHT_PX = 1350
const val SHARE_STORY_HEIGHT_PX = 1920

class EventShareImageRenderer {
    fun render(data: EventShareCardData): Bitmap {
        val heightPx = targetHeightPx(data.layout)
        return createBitmap(SHARE_IMAGE_WIDTH_PX, heightPx).also { bitmap ->
            val canvas = Canvas(bitmap)
            drawShareCard(canvas, data, heightPx.toFloat())
        }
    }

    fun renderPreview(data: EventShareCardData, scale: Float = 0.5f): Bitmap {
        val safeScale = scale.coerceIn(0.25f, 1f)
        val targetHeight = targetHeightPx(data.layout)
        val width = (SHARE_IMAGE_WIDTH_PX * safeScale).toInt().coerceAtLeast(1)
        val height = (targetHeight * safeScale).toInt().coerceAtLeast(1)
        return createBitmap(width, height).also { bitmap ->
            val canvas = Canvas(bitmap)
            canvas.scale(safeScale, safeScale)
            drawShareCard(canvas, data, targetHeight.toFloat())
        }
    }

    private fun targetHeightPx(layout: ShareLayout): Int = when (layout) {
        ShareLayout.Story -> SHARE_STORY_HEIGHT_PX
        ShareLayout.Classic, ShareLayout.FramedPhoto -> SHARE_IMAGE_HEIGHT_PX
    }

    private fun drawShareCard(canvas: Canvas, data: EventShareCardData, cardHeight: Float) {
        val palette = when (data.paper) {
            SharePaper.Xuan -> Palette(0xFFF6F3EB, 0xFFFFFCF5, 0xFF242E2A, 0xFF59635D, 0xFFA3462A, 0xFF3E6675)
            SharePaper.Ink -> Palette(0xFF1B2220, 0xFF242E29, 0xFFEEECE3, 0xFFBAC7BD, 0xFFE29881, 0xFF9ABFC5)
            SharePaper.Celadon -> Palette(0xFFDDE6E0, 0xFFE8EEE6, 0xFF242E2A, 0xFF475C57, 0xFF3E6675, 0xFF3E6675)
        }
        val (surround, paper, ink, mutedInk, seal, celadon) = palette
        val selectedAccent = withAlpha(data.accentColor.toArgb(), 255)
        val accent = if (ColorUtils.calculateContrast(selectedAccent, paper) >= 4.5) selectedAccent else seal
        val paperWash = withAlpha(accent, 14)
        val typeface = data.typeface ?: Typeface.DEFAULT

        canvas.drawColor(surround)
        val bounds = RectF(54f, 54f, 1026f, cardHeight - 54f)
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

        if (data.layout != ShareLayout.FramedPhoto) {
            data.backgroundImage?.takeIf { !it.isRecycled }?.let { image ->
                drawCardImage(canvas, image, bounds, if (data.paper == SharePaper.Ink) 22 else 38)
            }
        }
        drawPaperTexture(canvas, ink, bounds)

        // Top 3px pigment hairline clipped cleanly to card corners.
        val cardClip = Path().apply {
            addRoundRect(bounds, 20f, 20f, Path.Direction.CW)
        }
        canvas.withSave {
            clipPath(cardClip)
            drawRect(
                bounds.left,
                bounds.top,
                bounds.right,
                bounds.top + 5f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
            )
        }
        canvas.drawRoundRect(bounds, 20f, 20f, borderPaint)

        when (data.layout) {
            ShareLayout.Classic -> drawClassicBody(
                canvas = canvas,
                data = data,
                bounds = bounds,
                ink = ink,
                mutedInk = mutedInk,
                accent = accent,
                celadon = celadon,
                typeface = typeface,
                borderPaint = borderPaint
            )
            ShareLayout.FramedPhoto -> drawFramedPhotoBody(
                canvas = canvas,
                data = data,
                bounds = bounds,
                paper = paper,
                ink = ink,
                mutedInk = mutedInk,
                accent = accent,
                celadon = celadon,
                typeface = typeface,
                borderPaint = borderPaint
            )
            ShareLayout.Story -> drawStoryBody(
                canvas = canvas,
                data = data,
                bounds = bounds,
                ink = ink,
                mutedInk = mutedInk,
                accent = accent,
                celadon = celadon,
                typeface = typeface,
                borderPaint = borderPaint
            )
        }
    }

    private fun drawClassicBody(
        canvas: Canvas,
        data: EventShareCardData,
        bounds: RectF,
        ink: Int,
        mutedInk: Int,
        accent: Int,
        celadon: Int,
        typeface: Typeface,
        borderPaint: Paint
    ) {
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

        drawEditorialCoreBlock(
            canvas = canvas,
            data = data,
            topAnchorY = topDividerY,
            contentCeiling = bounds.bottom - 140f,
            ink = ink,
            mutedInk = mutedInk,
            typeface = typeface,
            dividerPaint = dividerPaint,
            maxNumeralSize = 132f,
            preferTitleTop = 399f,
            preferMidDividerY = 686f
        )

        drawColophonFooter(
            canvas = canvas,
            brandText = data.brandText,
            centerY = bounds.bottom - 76f,
            ink = ink,
            mutedInk = mutedInk,
            accent = celadon,
            typeface = typeface
        )
    }

    private fun drawFramedPhotoBody(
        canvas: Canvas,
        data: EventShareCardData,
        bounds: RectF,
        paper: Int,
        ink: Int,
        mutedInk: Int,
        accent: Int,
        celadon: Int,
        typeface: Typeface,
        borderPaint: Paint
    ) {
        // Editorial inset frame with a delicate hairline mat at the top of the card.
        val matOuter = RectF(bounds.left + 44f, bounds.top + 44f, bounds.right - 44f, bounds.top + 468f)
        val photoRect = RectF(matOuter.left + 10f, matOuter.top + 10f, matOuter.right - 10f, matOuter.bottom - 10f)
        val matBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(ink, 44)
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        canvas.drawRoundRect(matOuter, 12f, 12f, matBorderPaint)

        val photo = data.backgroundImage?.takeIf { !it.isRecycled }
        if (photo != null) {
            drawCardImage(canvas, photo, photoRect, opacity = 255, cornerRadius = 8f)
        } else {
            val matFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorUtils.blendARGB(paper, accent, 0.06f)
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(photoRect, 8f, 8f, matFill)
            val emptySealPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                textSize = 44f
                this.typeface = typeface
                textAlign = Paint.Align.CENTER
            }
            val label = TextUtils.ellipsize(data.categoryLabel, emptySealPaint, 620f, TextUtils.TruncateAt.END).toString()
            val halfW = emptySealPaint.measureText(label) / 2f + 24f
            canvas.drawRoundRect(540f - halfW, photoRect.centerY() - 38f, 540f + halfW, photoRect.centerY() + 38f, 8f, 8f, borderPaint)
            canvas.drawText(label, 540f, photoRect.centerY() + 15f, emptySealPaint)
        }

        // Category seal + date row directly beneath the framed photo mat.
        var y = matOuter.bottom + 34f
        val categoryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 34f
            this.typeface = typeface
            textAlign = Paint.Align.LEFT
        }
        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 36f
            this.typeface = typeface
            textAlign = Paint.Align.LEFT
        }
        val category = TextUtils.ellipsize(data.categoryLabel, categoryPaint, 300f, TextUtils.TruncateAt.END).toString()
        val sealPadX = 18f
        val sealW = categoryPaint.measureText(category) + sealPadX * 2f
        val gapBetween = 18f
        val dateW = datePaint.measureText(data.dateText).coerceAtMost(520f)
        val dateEllipsized = TextUtils.ellipsize(data.dateText, datePaint, 520f, TextUtils.TruncateAt.END).toString()
        val rowTotalW = sealW + gapBetween + dateW
        val rowStartX = (540f - rowTotalW / 2f).coerceAtLeast(bounds.left + 44f)
        val sealTop = y
        val sealBottom = sealTop + 56f
        canvas.drawRoundRect(rowStartX, sealTop, rowStartX + sealW, sealBottom, 6f, 6f, borderPaint)
        canvas.drawText(category, rowStartX + sealPadX, sealTop + 39f, categoryPaint)
        canvas.drawText(dateEllipsized, rowStartX + sealW + gapBetween, sealTop + 40f, datePaint)
        y = sealBottom + 12f

        data.lunarText?.let { lunar ->
            val lunarPaint = TextPaint(datePaint).apply {
                textSize = 31f
                textAlign = Paint.Align.CENTER
            }
            val lunarLayout = buildStaticLayout(lunar, lunarPaint, 790, maxLines = 1)
            drawStaticLayout(canvas, lunarLayout, 540f, y)
            y += lunarLayout.height + 10f
        }

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(ink, 42)
            strokeWidth = 2f
        }
        val topDividerY = y + 10f
        canvas.drawLine(240f, topDividerY, 840f, topDividerY, dividerPaint)

        drawEditorialCoreBlock(
            canvas = canvas,
            data = data,
            topAnchorY = topDividerY,
            contentCeiling = bounds.bottom - 130f,
            ink = ink,
            mutedInk = mutedInk,
            typeface = typeface,
            dividerPaint = dividerPaint,
            maxNumeralSize = 112f,
            maxTitleSize = if (data.title.length > 12) 52f else 66f,
            titleMaxLines = 2
        )

        drawColophonFooter(
            canvas = canvas,
            brandText = data.brandText,
            centerY = bounds.bottom - 72f,
            ink = ink,
            mutedInk = mutedInk,
            accent = celadon,
            typeface = typeface
        )
    }

    private fun drawStoryBody(
        canvas: Canvas,
        data: EventShareCardData,
        bounds: RectF,
        ink: Int,
        mutedInk: Int,
        accent: Int,
        celadon: Int,
        typeface: Typeface,
        borderPaint: Paint
    ) {
        val categoryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 46f
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        val category = TextUtils.ellipsize(data.categoryLabel, categoryPaint, 730f, TextUtils.TruncateAt.END).toString()
        val sealHalfWidth = categoryPaint.measureText(category) / 2f + 26f
        canvas.drawRoundRect(540f - sealHalfWidth, 180f, 540f + sealHalfWidth, 264f, 8f, 8f, borderPaint)
        canvas.drawText(category, 540f, 236f, categoryPaint)

        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 44f
            this.typeface = typeface
        }
        val dateLayout = buildStaticLayout(data.dateText, datePaint, 790, maxLines = 1)
        val dateTop = 304f
        drawStaticLayout(canvas, dateLayout, 540f, dateTop)
        var y = dateTop + dateLayout.height

        data.lunarText?.let { lunar ->
            val lunarPaint = TextPaint(datePaint).apply { textSize = 38f }
            val lunarLayout = buildStaticLayout(lunar, lunarPaint, 790, maxLines = 1)
            val lunarTop = y + 12f
            drawStaticLayout(canvas, lunarLayout, 540f, lunarTop)
            y = lunarTop + lunarLayout.height
        }

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(ink, 42)
            strokeWidth = 2f
        }
        val topDividerY = maxOf(468f, y + 40f)
        canvas.drawLine(240f, topDividerY, 840f, topDividerY, dividerPaint)

        drawEditorialCoreBlock(
            canvas = canvas,
            data = data,
            topAnchorY = topDividerY,
            contentCeiling = bounds.bottom - 180f,
            ink = ink,
            mutedInk = mutedInk,
            typeface = typeface,
            dividerPaint = dividerPaint,
            maxNumeralSize = 148f,
            preferTitleTop = topDividerY + 86f,
            preferMidDividerY = topDividerY + 420f
        )

        drawColophonFooter(
            canvas = canvas,
            brandText = data.brandText,
            centerY = bounds.bottom - 94f,
            ink = ink,
            mutedInk = mutedInk,
            accent = celadon,
            typeface = typeface
        )
    }

    private fun drawEditorialCoreBlock(
        canvas: Canvas,
        data: EventShareCardData,
        topAnchorY: Float,
        contentCeiling: Float,
        ink: Int,
        mutedInk: Int,
        typeface: Typeface,
        dividerPaint: Paint,
        maxNumeralSize: Float,
        maxTitleSize: Float = if (data.title.length > 12) 62f else 82f,
        titleMaxLines: Int = 3,
        preferTitleTop: Float? = null,
        preferMidDividerY: Float? = null
    ) {
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(ink, 235)
            textSize = maxTitleSize
            this.typeface = typeface
        }
        val titleLayout = buildStaticLayout(data.title, titlePaint, 800, maxLines = titleMaxLines)

        val numberTypeface = data.numberTypeface ?: typeface
        val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            fontFeatureSettings = "tnum"
            this.typeface = numberTypeface
        }
        val unitPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            this.typeface = typeface
        }
        val hasUnit = data.timeUnit.isNotBlank()
        val unitGap = 14f
        val maxTimeTextSize = if (data.timeText.length > 8) minOf(maxNumeralSize, 96f) else maxNumeralSize
        timePaint.textSize = solveSingleLineFontSizeSp(maxTimeTextSize, 40f) { candidatePx ->
            timePaint.textSize = candidatePx
            val numW = timePaint.measureText(data.timeText)
            val unitW = if (hasUnit) {
                unitPaint.textSize = (candidatePx * 0.34f).coerceIn(26f, 44f)
                unitGap + unitPaint.measureText(data.timeUnit)
            } else {
                0f
            }
            numW + unitW <= 820f
        }
        if (hasUnit) {
            unitPaint.textSize = (timePaint.textSize * 0.34f).coerceIn(26f, 44f)
        }
        val timeFontMetrics = timePaint.fontMetrics
        val timeHeight = (timeFontMetrics.descent - timeFontMetrics.ascent).coerceAtLeast(1f)

        val timeLabelLayout = data.timeLabel.takeIf { it.isNotBlank() }?.let { label ->
            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedInk
                textSize = 42f
                this.typeface = typeface
            }
            buildStaticLayout(label, labelPaint, 820, maxLines = 1)
        }
        val noteLayout = data.note?.takeIf { it.isNotBlank() }?.let { note ->
            val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedInk
                textSize = 34f
                this.typeface = typeface
            }
            buildStaticLayout(note, notePaint, 760, maxLines = 2)
        }

        val fixedTextHeight = titleLayout.height +
            timeHeight +
            (timeLabelLayout?.height ?: 0) +
            (noteLayout?.height ?: 0)
        val availableHeight = (contentCeiling - topAnchorY).coerceAtLeast(fixedTextHeight + 48f)
        val defaultGaps = 56f + 52f + 36f +
            (if (timeLabelLayout != null) 18f else 0f) +
            (if (noteLayout != null) 30f else 0f)
        val maxGapBudget = (availableHeight - fixedTextHeight).coerceAtLeast(36f)
        val gapScale = (maxGapBudget / defaultGaps).coerceIn(0.40f, 1.40f)

        val titleTop = if (preferTitleTop != null && titleLayout.lineCount <= 2) {
            maxOf(topAnchorY + 42f * gapScale, preferTitleTop)
                .coerceAtMost(contentCeiling - fixedTextHeight - 48f * gapScale)
        } else {
            topAnchorY + 34f * gapScale
        }
        drawStaticLayout(canvas, titleLayout, 540f, titleTop)

        val maxMidDivider = contentCeiling - (timeHeight + (timeLabelLayout?.height ?: 0) + (noteLayout?.height ?: 0) + 52f)
        val naturalMidDivider = titleTop + titleLayout.height + 40f * gapScale
        val midDividerY = if (preferMidDividerY != null) {
            maxOf(preferMidDividerY, naturalMidDivider)
        } else {
            naturalMidDivider
        }.coerceAtMost(maxMidDivider.coerceAtLeast(naturalMidDivider))
        canvas.drawLine(280f, midDividerY, 800f, midDividerY, dividerPaint)

        val timeTop = midDividerY + 32f * gapScale
        val baselineY = timeTop - timeFontMetrics.ascent
        if (hasUnit) {
            timePaint.textAlign = Paint.Align.LEFT
            unitPaint.textAlign = Paint.Align.LEFT
            val numW = timePaint.measureText(data.timeText)
            val unitW = unitPaint.measureText(data.timeUnit)
            val startX = 540f - (numW + unitGap + unitW) / 2f
            canvas.drawText(data.timeText, startX, baselineY, timePaint)
            canvas.drawText(data.timeUnit, startX + numW + unitGap, baselineY, unitPaint)
        } else {
            timePaint.textAlign = Paint.Align.CENTER
            canvas.drawText(data.timeText, 540f, baselineY, timePaint)
        }

        var lowerY = timeTop + timeHeight
        timeLabelLayout?.let { labelLayout ->
            val labelTop = lowerY + 16f * gapScale
            drawStaticLayout(canvas, labelLayout, 540f, labelTop)
            lowerY = labelTop + labelLayout.height
        }

        noteLayout?.let { nLayout ->
            val noteTop = (lowerY + 28f * gapScale).coerceAtMost(contentCeiling - nLayout.height)
            drawStaticLayout(canvas, nLayout, 540f, noteTop)
        }
    }

    private fun drawColophonFooter(
        canvas: Canvas,
        brandText: String,
        centerY: Float,
        ink: Int,
        mutedInk: Int,
        accent: Int,
        typeface: Typeface
    ) {
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 36f
            this.typeface = typeface
            textAlign = Paint.Align.LEFT
        }
        val textW = brandPaint.measureText(brandText)
        val logoSize = 34f
        val gap = 14f
        val totalW = logoSize + gap + textW
        val startX = 540f - totalW / 2f

        // Draw v2.0 2-path Glimmer logo mark alongside the brand colophon.
        val scale = logoSize / LOGO_BOUNDS.width().coerceAtLeast(1f)
        val logoMatrix = Matrix().apply {
            postTranslate(-LOGO_BOUNDS.left, -LOGO_BOUNDS.top)
            postScale(scale, scale)
            postTranslate(startX, centerY - logoSize / 2f)
        }
        val primaryMarkPath = Path(LOGO_PRIMARY_PATH).apply { transform(logoMatrix) }
        val accentMarkPath = Path(LOGO_ACCENT_PATH).apply { transform(logoMatrix) }

        canvas.drawPath(
            primaryMarkPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(ink, 210)
                style = Paint.Style.FILL
            }
        )
        canvas.drawPath(
            accentMarkPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                style = Paint.Style.FILL
            }
        )

        val fm = brandPaint.fontMetrics
        val baseline = centerY - (fm.ascent + fm.descent) / 2f
        canvas.drawText(brandText, startX + logoSize + gap, baseline, brandPaint)
    }

    private data class Palette(
        val surround: Int,
        val paper: Int,
        val ink: Int,
        val mutedInk: Int,
        val seal: Int,
        val celadon: Int
    ) {
        constructor(
            surround: Long,
            paper: Long,
            ink: Long,
            mutedInk: Long,
            seal: Long,
            celadon: Long
        ) : this(surround.toInt(), paper.toInt(), ink.toInt(), mutedInk.toInt(), seal.toInt(), celadon.toInt())
    }

    private fun drawPaperTexture(canvas: Canvas, ink: Int, bounds: RectF) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(PAPER_GRAIN_TILE, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            colorFilter = PorterDuffColorFilter(ink, PorterDuff.Mode.SRC_IN)
            alpha = 11
        }
        canvas.drawRoundRect(bounds, 20f, 20f, paint)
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
        private const val GRAIN_TILE_SIZE = 128

        private val PAPER_GRAIN_TILE: Bitmap by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            val pixels = IntArray(GRAIN_TILE_SIZE * GRAIN_TILE_SIZE)
            val alphas = FloatArray(GRAIN_TILE_SIZE * GRAIN_TILE_SIZE)

            fun hash2d(x: Int, y: Int): Float {
                val wx = ((x % GRAIN_TILE_SIZE) + GRAIN_TILE_SIZE) % GRAIN_TILE_SIZE
                val wy = ((y % GRAIN_TILE_SIZE) + GRAIN_TILE_SIZE) % GRAIN_TILE_SIZE
                var h = wx * 374761393 + wy * 668265263 + 0x506E67
                h = (h xor (h ushr 13)) * 1274126177
                h = h xor (h ushr 16)
                return (h and 0xFFFF) / 65535f
            }

            for (y in 0 until GRAIN_TILE_SIZE) {
                // Gentle laid-paper horizontal rib cadence.
                val laidWave = 0.08f * (0.5f + 0.5f * sin(y * (Math.PI * 2.0 / 8.0)).toFloat())
                for (x in 0 until GRAIN_TILE_SIZE) {
                    val fine = hash2d(x, y)
                    val coarse = (
                        hash2d(x shr 1, y shr 1) +
                            hash2d((x shr 1) + 1, y shr 1) +
                            hash2d(x shr 1, (y shr 1) + 1)
                        ) / 3f
                    alphas[y * GRAIN_TILE_SIZE + x] = (fine * 0.16f + coarse * 0.14f + laidWave).coerceIn(0f, 1f)
                }
            }

            var rng = 0x534F4E47L
            fun nextFloat(): Float {
                rng = rng * 6364136223846793005L + 1442695040888963407L
                return ((rng ushr 40) and 0xFFFFFFL).toFloat() / 0x1000000L.toFloat()
            }

            repeat(36) {
                val startX = nextFloat() * GRAIN_TILE_SIZE
                val startY = nextFloat() * GRAIN_TILE_SIZE
                val angle = (nextFloat() - 0.5f) * 0.45f
                val length = 4f + nextFloat() * 6f
                val strength = 0.28f + nextFloat() * 0.22f
                val steps = (length * 2f).roundToInt().coerceAtLeast(4)
                for (s in 0..steps) {
                    val t = s.toFloat() / steps.toFloat()
                    val px = (((startX + cos(angle.toDouble()) * length * t).roundToInt() % GRAIN_TILE_SIZE) + GRAIN_TILE_SIZE) % GRAIN_TILE_SIZE
                    val py = (((startY + sin(angle.toDouble()) * length * t).roundToInt() % GRAIN_TILE_SIZE) + GRAIN_TILE_SIZE) % GRAIN_TILE_SIZE
                    val idx = py * GRAIN_TILE_SIZE + px
                    alphas[idx] = maxOf(alphas[idx], strength)
                }
            }

            for (i in alphas.indices) {
                val a = (alphas[i] * 255f).roundToInt().coerceIn(0, 255)
                pixels[i] = (a shl 24) or 0x00FFFFFF
            }
            createBitmap(GRAIN_TILE_SIZE, GRAIN_TILE_SIZE).apply {
                setPixels(pixels, 0, GRAIN_TILE_SIZE, 0, 0, GRAIN_TILE_SIZE, GRAIN_TILE_SIZE)
            }
        }

        // Exact v2.0 2-path Glimmer logo mark from ic_launcher_foreground.xml.
        private val LOGO_PRIMARY_PATH: Path by lazy {
            Path().apply {
                moveTo(824.66f, 290.57f)
                cubicTo(962.65f, 383.65f, 1020.46f, 558.11f, 965.36f, 715.17f)
                cubicTo(910.26f, 872.23f, 756.12f, 972.33f, 590.22f, 958.79f)
                cubicTo(424.33f, 945.24f, 288.46f, 821.47f, 259.56f, 657.56f)
                cubicTo(326.42f, 755.43f, 439.77f, 810.98f, 558.08f, 803.86f)
                cubicTo(676.40f, 796.73f, 782.27f, 727.98f, 836.90f, 622.79f)
                cubicTo(891.53f, 517.61f, 886.88f, 391.46f, 824.66f, 290.57f)
                close()
            }
        }

        private val LOGO_ACCENT_PATH: Path by lazy {
            Path().apply {
                moveTo(670.00f, 352.00f)
                cubicTo(638.00f, 460.00f, 514.00f, 620.00f, 354.00f, 620.00f)
                cubicTo(322.00f, 620.00f, 302.00f, 610.00f, 302.00f, 594.00f)
                cubicTo(302.00f, 570.00f, 328.00f, 542.00f, 362.00f, 542.00f)
                cubicTo(490.00f, 542.00f, 602.00f, 460.00f, 670.00f, 352.00f)
                close()
            }
        }

        private val LOGO_BOUNDS: RectF by lazy {
            val r1 = RectF()
            val r2 = RectF()
            LOGO_PRIMARY_PATH.computeBounds(r1, true)
            LOGO_ACCENT_PATH.computeBounds(r2, true)
            r1.union(r2)
            r1
        }
    }

    /** 配图按居中裁切铺满指定区域。 */
    private fun drawCardImage(
        canvas: Canvas,
        image: Bitmap,
        bounds: RectF,
        opacity: Int,
        cornerRadius: Float = 20f
    ) {
        val scale = maxOf(bounds.width() / image.width, bounds.height() / image.height)
        val drawWidth = image.width * scale
        val drawHeight = image.height * scale
        val left = bounds.centerX() - drawWidth / 2f
        val top = bounds.centerY() - drawHeight / 2f
        val clip = Path().apply {
            addRoundRect(bounds, cornerRadius, cornerRadius, Path.Direction.CW)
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
