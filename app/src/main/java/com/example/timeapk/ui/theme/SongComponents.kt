package com.example.timeapk.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SongPaperSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = SongDesignTokens.BorderAlphaStrong),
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
        shadowElevation = 0.dp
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
    paperTextureAlpha: Float = 0.016f,
    lineColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = paperTextureAlpha)
) {
    Box(
        modifier = modifier.drawWithCache {
            val fiberAlpha = paperTextureAlpha.coerceIn(0f, 0.05f)
            val horizontalStep = 20.dp.toPx()
            val horizontalStroke = 0.36.dp.toPx()
            val horizontalColor = lineColor.copy(alpha = fiberAlpha * 0.72f)
            val verticalStep = 34.dp.toPx()
            val verticalStroke = 0.28.dp.toPx()
            val verticalColor = lineColor.copy(alpha = fiberAlpha * 0.46f)
            val shortFiberColor = lineColor.copy(alpha = fiberAlpha * 0.82f)
            val shortFiberStroke = 0.34.dp.toPx()
            val crackColor = lineColor.copy(alpha = fiberAlpha * 0.58f)
            val crackStroke = Stroke(width = 0.42.dp.toPx())
            val crackPaths = if (size.width > 96.dp.toPx() && size.height > 96.dp.toPx()) {
                List(3) { index ->
                    val baseX = size.width * (0.22f + index * 0.24f)
                    val baseY = size.height * (0.18f + (index % 2) * 0.33f)
                    Path().apply {
                        moveTo(baseX, baseY)
                        lineTo(baseX + 12.dp.toPx(), baseY + 9.dp.toPx())
                        lineTo(baseX + 7.dp.toPx(), baseY + 24.dp.toPx())
                        lineTo(baseX + 21.dp.toPx(), baseY + 36.dp.toPx())
                    }
                }
            } else {
                emptyList()
            }
            onDrawBehind {
                var y = horizontalStep * 0.42f
                var row = 0
                while (y < size.height) {
                    val drift = ((row % 5) - 2) * 1.3.dp.toPx()
                    drawLine(
                        color = horizontalColor,
                        start = Offset(0f, y + drift),
                        end = Offset(size.width, y - drift * 0.45f),
                        strokeWidth = horizontalStroke
                    )
                    y += horizontalStep
                    row += 1
                }
                var x = verticalStep * 0.35f
                var column = 0
                while (x < size.width) {
                    val drift = ((column % 4) - 1.5f) * 1.1.dp.toPx()
                    drawLine(
                        color = verticalColor,
                        start = Offset(x + drift, 0f),
                        end = Offset(x - drift * 0.35f, size.height),
                        strokeWidth = verticalStroke
                    )
                    x += verticalStep
                    column += 1
                }
                val fiberCount = (size.width / 120.dp.toPx()).toInt().coerceAtLeast(4) +
                    (size.height / 180.dp.toPx()).toInt().coerceAtLeast(3)
                repeat(fiberCount.coerceAtMost(28)) { index ->
                    val px = ((index * 37) % 100) / 100f * size.width
                    val py = ((index * 53 + 17) % 100) / 100f * size.height
                    val length = (8 + (index % 5) * 3).dp.toPx()
                    val slope = ((index % 7) - 3) * 0.9.dp.toPx()
                    drawLine(
                        color = shortFiberColor,
                        start = Offset(px, py),
                        end = Offset((px + length).coerceAtMost(size.width), (py + slope).coerceIn(0f, size.height)),
                        strokeWidth = shortFiberStroke
                    )
                }
                crackPaths.forEach { path ->
                    drawPath(path, color = crackColor, style = crackStroke)
                }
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
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            options.forEach { (value, _) ->
                val isSelected = selected == value
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.74f)
                            } else {
                                dividerColor
                            }
                        )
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
        "#5B8E79", "#5F856B" -> com.example.timeapk.R.string.song_color_pine_green
        "#83ACA2" -> com.example.timeapk.R.string.song_color_ru_celadon
        "#AC8F62" -> com.example.timeapk.R.string.song_color_ocher
        "#9A7A3D" -> com.example.timeapk.R.string.song_color_old_gold
        "#7A6A9A", "#785B64", "#B5677D" -> com.example.timeapk.R.string.song_color_lotus_mauve
        "#242E2A", "#59635D", "#1B2220", "#242E29", "#1F1F1F", "#4A4933", "#6A6256" ->
            com.example.timeapk.R.string.song_color_ink
        "#F6F3EB", "#FFFCF5", "#F1EEE6", "#ECEAE2", "#F5F3ED", "#FFFBF5", "#EDE8DD" ->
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

    Column(
        modifier = modifier
            .heightIn(min = SongDesignTokens.CalendarCellMinHeight.dp)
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
        Box(modifier = Modifier.height(2.dp), contentAlignment = Alignment.Center) {
            if (selected) {
                InkRuleLine(Modifier.width(14.dp), color = colors.onBackground.copy(alpha = 0.7f))
            }
        }
        if (!lunarText.isNullOrBlank()) {
            Text(
                text = lunarText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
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
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
