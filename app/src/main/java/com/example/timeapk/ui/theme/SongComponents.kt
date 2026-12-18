package com.example.timeapk.ui.theme

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private object SongPaperGrainCache {
    private const val TILE_SIZE = 128

    val bitmap: ImageBitmap by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        buildCottonPaperTile()
    }

    private fun buildCottonPaperTile(): ImageBitmap {
        val pixels = IntArray(TILE_SIZE * TILE_SIZE)
        val alphas = FloatArray(TILE_SIZE * TILE_SIZE)

        fun hash2d(x: Int, y: Int): Float {
            val wx = ((x % TILE_SIZE) + TILE_SIZE) % TILE_SIZE
            val wy = ((y % TILE_SIZE) + TILE_SIZE) % TILE_SIZE
            var h = wx * 374761393 + wy * 668265263 + 0x506E67
            h = (h xor (h ushr 13)) * 1274126177
            h = h xor (h ushr 16)
            return (h and 0xFFFF) / 65535f
        }

        for (y in 0 until TILE_SIZE) {
            for (x in 0 until TILE_SIZE) {
                val fine = hash2d(x, y)
                val coarse = (
                    hash2d(x shr 1, y shr 1) +
                        hash2d((x shr 1) + 1, y shr 1) +
                        hash2d(x shr 1, (y shr 1) + 1)
                    ) / 3f
                alphas[y * TILE_SIZE + x] = (fine * 0.24f + coarse * 0.16f).coerceIn(0f, 1f)
            }
        }

        // Deterministic short wrap-around cotton fibers.
        var rng = 0x534F4E47L
        fun nextFloat(): Float {
            rng = (rng * 6364136223846793005L + 1442695040888963407L)
            return ((rng ushr 40) and 0xFFFFFFL).toFloat() / 0x1000000L.toFloat()
        }

        repeat(42) {
            val startX = nextFloat() * TILE_SIZE
            val startY = nextFloat() * TILE_SIZE
            val angle = nextFloat() * (Math.PI * 2.0)
            val length = 3f + nextFloat() * 4.5f
            val fiberStrength = 0.45f + nextFloat() * 0.35f
            val steps = (length * 2f).roundToInt().coerceAtLeast(4)
            for (s in 0..steps) {
                val t = s.toFloat() / steps.toFloat()
                val px = (((startX + cos(angle) * length * t).roundToInt() % TILE_SIZE) + TILE_SIZE) % TILE_SIZE
                val py = (((startY + sin(angle) * length * t).roundToInt() % TILE_SIZE) + TILE_SIZE) % TILE_SIZE
                val taper = 1f - kotlin.math.abs(t * 2f - 1f) * 0.45f
                val idx = py * TILE_SIZE + px
                alphas[idx] = maxOf(alphas[idx], (fiberStrength * taper).coerceIn(0f, 1f))
            }
        }

        for (i in alphas.indices) {
            val a = (alphas[i] * 255f).roundToInt().coerceIn(0, 255)
            pixels[i] = (a shl 24) or 0x00FFFFFF
        }

        val imageBitmap = ImageBitmap(TILE_SIZE, TILE_SIZE, ImageBitmapConfig.Argb8888)
        imageBitmap.asAndroidBitmap().setPixels(pixels, 0, TILE_SIZE, 0, 0, TILE_SIZE, TILE_SIZE)
        return imageBitmap
    }
}

@Composable
fun SongPaperSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong),
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val textureAlpha = if (backgroundColor.luminance() < 0.5f) {
        SongDesignTokens.PaperTextureAlphaDark
    } else {
        SongDesignTokens.PaperTextureAlpha
    }
    Surface(
        modifier = modifier,
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(SongDesignTokens.BorderWidth.dp, borderColor),
        shadowElevation = shadowElevation
    ) {
        Box {
            SongPaperTextureOverlay(
                modifier = Modifier.matchParentSize(),
                paperTextureAlpha = textureAlpha
            )
            content()
        }
    }
}

@Composable
fun SongPaperTextureOverlay(
    modifier: Modifier = Modifier,
    paperTextureAlpha: Float = SongDesignTokens.PaperTextureAlpha,
    lineColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = paperTextureAlpha)
) {
    Box(
        modifier = modifier.drawWithCache {
            val resolvedAlpha = paperTextureAlpha.coerceIn(0f, 0.06f)
            val tintColor = lineColor.copy(alpha = 1f)
            val shaderBrush = ShaderBrush(
                ImageShader(
                    image = SongPaperGrainCache.bitmap,
                    tileModeX = TileMode.Repeated,
                    tileModeY = TileMode.Repeated
                )
            )
            val colorFilter = ColorFilter.tint(tintColor)
            onDrawBehind {
                drawRect(
                    brush = shaderBrush,
                    alpha = resolvedAlpha,
                    colorFilter = colorFilter
                )
            }
        }
    )
}

@Composable
fun SongSealLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .border(BorderStroke(1.dp, color.copy(alpha = 0.72f)), RoundedCornerShape(2.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

enum class SongSealStyle {
    Intaglio,
    Relief
}

internal fun songSealInk(paperColor: Color): Color {
    val ink = if (paperColor.luminance() > 0.5f) SongPalette.Seal else SongPalette.SealOnDark
    return ColorContrastGuardrail.ensureReadableText(ink, paperColor)
}

@Composable
internal fun SongSeal(
    text: String,
    modifier: Modifier = Modifier,
    style: SongSealStyle = SongSealStyle.Relief,
    stampAnimation: Boolean = false,
    paperColor: Color = MaterialTheme.colorScheme.surface,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
) {
    val intaglio = style == SongSealStyle.Intaglio
    val sealColor = if (intaglio) SongPalette.Seal else songSealInk(paperColor)
    val contentColor = if (intaglio) {
        ColorContrastGuardrail.ensureReadableText(Color.White, sealColor)
    } else {
        sealColor
    }
    val shape = RoundedCornerShape(SongDesignTokens.RadiusXs.dp)
    Box(
        modifier = modifier
            .stampMotion(stampAnimation)
            .background(if (intaglio) sealColor else Color.Transparent, shape)
            .border(SongDesignTokens.SealLineWidth.dp, sealColor, shape)
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, style = textStyle, color = contentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Modifier.stampMotion(enabled: Boolean): Modifier {
    val startScale = AnimationSpecs.responsiveScale(1.08f)
    if (!enabled || startScale == 1f) return this

    var stamped by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { stamped = true }
    val distance by animateFloatAsState(
        targetValue = if (stamped) 0f else 1f,
        animationSpec = AnimationSpecs.microTween(),
        label = "songSealStamp"
    )
    return graphicsLayer {
        val scale = 1f + (startScale - 1f) * distance
        scaleX = scale
        scaleY = scale
        rotationZ = -1.5f * distance
    }
}

@Composable
fun <T> SongModeTabRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val dividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    Box(modifier = modifier.height(48.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { (value, label) ->
                val isSelected = selected == value
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelected(value) }
                        )
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(dividerColor)
        )
        if (options.isNotEmpty()) {
            BoxWithConstraints(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
            ) {
                val slotWidth = maxWidth / options.size
                val indicatorOffset by animateDpAsState(
                    targetValue = slotWidth * selectedIndex,
                    animationSpec = AnimationSpecs.smallTweenDp(),
                    label = "songModeTabIndicator"
                )
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .height(2.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                )
            }
        }
    }
}

@Composable
fun SongFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    selectionRole: Role? = Role.RadioButton,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(SongDesignTokens.StandardRadius.dp)
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.56f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong)
    }
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 32.dp)
            .then(
                if (selectionRole != null) {
                    Modifier.selectable(
                        selected = selected,
                        enabled = enabled,
                        role = selectionRole,
                        onClick = onClick
                    )
                } else {
                    Modifier.clickable(
                        role = Role.Button,
                        enabled = enabled,
                        onClick = onClick
                    )
                }
            ),
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
        },
        border = BorderStroke(SongDesignTokens.BorderWidth.dp, borderColor),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (!enabled && !selected) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                } else if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SongColorSwatch(
    color: Color,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    showBorder: Boolean = true,
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null,
    size: Dp = 36.dp
) {
    val shape = RoundedCornerShape(SongDesignTokens.StandardRadius.dp)
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.62f)
        showBorder -> MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong)
        else -> Color.Transparent
    }
    val interactiveModifier = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(interactiveModifier)
            .size(size)
            .semantics {
                if (contentDescription != null) this.contentDescription = contentDescription
                if (onClick != null) this.selected = selected
            }
            .background(color, shape)
            .border(
                BorderStroke(
                    width = if (selected) 1.dp else SongDesignTokens.BorderWidth.dp,
                    color = borderColor
                ),
                shape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            SongLineIcon(
                kind = SongLineIconKind.Seal,
                contentDescription = null,
                size = 16.dp,
                tint = if (color.luminance() > 0.5f) {
                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.68f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
                }
            )
        }
    }
}

@Composable
fun songColorNameForHex(hex: String): String {
    val key = hex.trim().uppercase()
    val resId = when (key) {
        "#A3462A", "#AF4E31", "#E29881" -> com.example.timeapk.R.string.song_color_cinnabar
        "#7D321B", "#86351C" -> com.example.timeapk.R.string.song_color_tea_brown
        "#3E6675", "#9ABFC5", "#457080", "#4F5D73", "#3A4550" -> com.example.timeapk.R.string.song_color_indigo
        "#3B6B58", "#8FC4AE", "#5B8E79", "#5F856B" -> com.example.timeapk.R.string.song_color_pine_green
        "#83ACA2", "#8BB3B8" -> com.example.timeapk.R.string.song_color_ru_celadon
        "#AC8F62" -> com.example.timeapk.R.string.song_color_ocher
        "#9A7A3D" -> com.example.timeapk.R.string.song_color_old_gold
        "#7A6A9A", "#785B64", "#B5677D" -> com.example.timeapk.R.string.song_color_lotus_mauve
        "#242E2A", "#59635D", "#1B2220", "#242E29", "#1F1F1F", "#4A4933", "#6A6256" ->
            com.example.timeapk.R.string.song_color_ink
        "#F6F3EB", "#FFFCF5", "#F1EEE6", "#ECEAE2", "#F5F3ED", "#FFFBF5", "#EDE8DD",
        "#EEF3F0", "#F8FBF9", "#F2F4EE", "#FBFBF7" ->
            com.example.timeapk.R.string.share_paper_xuan
        else -> null
    }
    return if (resId != null) androidx.compose.ui.res.stringResource(resId) else hex
}

@Composable
fun SongHexColorField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    placeholder: String? = null,
    previewColor: Color? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { placeholderText -> { Text(placeholderText) } },
        prefix = { Text("#") },
        isError = isError,
        singleLine = true,
        trailingIcon = previewColor?.let { color ->
            {
                SongColorSwatch(
                    color = color,
                    size = 24.dp,
                    showBorder = true
                )
            }
        },
        shape = RoundedCornerShape(SongDesignTokens.StandardRadius.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = MaterialTheme.colorScheme.primary,
            unfocusedIndicatorColor = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong),
            disabledIndicatorColor = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaSoft)
        ),
        modifier = modifier
    )
}

@Composable
fun SongDivider(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaSoft)
) {
    HorizontalDivider(
        modifier = modifier,
        thickness = SongDesignTokens.BorderWidth.dp,
        color = color
    )
}

@Composable
internal fun InkRuleLine(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = SongDesignTokens.RuleAlpha),
    thickness: Dp = SongDesignTokens.RuleLineWidth.dp
) {
    // Keep the subpixel ink line drawable at mdpi.
    val pixel = with(LocalDensity.current) { 1.toDp() }
    Canvas(modifier.fillMaxWidth().height(maxOf(thickness, pixel))) {
        drawLine(color, Offset(0f, center.y), Offset(size.width, center.y), thickness.toPx())
    }
}

enum class SongLunarCellKind {
    Festival,
    SolarTerm,
    MonthStart,
    Day
}

@Composable
fun SongCalendarCell(
    dayText: String,
    eventIndicatorText: String?,
    selected: Boolean,
    today: Boolean,
    hasEvents: Boolean,
    modifier: Modifier = Modifier,
    lunarText: String? = null,
    lunarKind: SongLunarCellKind = SongLunarCellKind.Day,
    eventBarColors: List<Color> = emptyList(),
    onClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val paper = colors.background
    val dayStyle = MaterialTheme.typography.labelMedium.copy(lineHeight = 16.sp)
    val daySize = Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
    val celadon = if (paper.luminance() > 0.5f) SongPalette.Celadon else SongPalette.CeladonOnDark
    val selectedShape = RoundedCornerShape(SongDesignTokens.RadiusSm.dp)
    val selectedModifier = if (selected) {
        Modifier
            .background(colors.onBackground.copy(alpha = 0.09f), selectedShape)
            .border(
                BorderStroke(
                    SongDesignTokens.BorderWidth.dp,
                    colors.onBackground.copy(alpha = SongDesignTokens.BorderAlphaSoft)
                ),
                selectedShape
            )
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .heightIn(min = SongDesignTokens.CalendarCellMinHeight.dp)
            .then(selectedModifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {
                if (onClick != null) role = Role.Button
                this.selected = selected
            }
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (today) {
            SongSeal(
                text = dayText,
                modifier = daySize,
                stampAnimation = true,
                paperColor = paper,
                textStyle = dayStyle,
                contentPadding = PaddingValues(horizontal = 3.dp, vertical = 1.dp)
            )
        } else {
            Box(modifier = daySize, contentAlignment = Alignment.Center) {
                Text(dayText, style = dayStyle, color = colors.onBackground, maxLines = 1)
            }
        }
        if (!lunarText.isNullOrBlank()) {
            Text(
                text = lunarText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                color = when (lunarKind) {
                    SongLunarCellKind.Festival -> songSealInk(paper)
                    SongLunarCellKind.SolarTerm -> ColorContrastGuardrail.ensureReadableText(celadon, paper)
                    else -> colors.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (hasEvents) {
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(SongDesignTokens.CalendarBarSpacing.dp)
            ) {
                for (barColor in eventBarColors.ifEmpty { listOf(colors.onSurfaceVariant) }) {
                    Box(
                        modifier = Modifier
                            .width(SongDesignTokens.CalendarBarWidth.dp)
                            .height(SongDesignTokens.CalendarBarHeight.dp)
                            .background(barColor, RoundedCornerShape(1.dp))
                    )
                }
            }
            if (!eventIndicatorText.isNullOrBlank()) {
                Text(
                    text = eventIndicatorText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
