package com.example.timeapk.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

enum class SongLineIconKind {
    Search,
    More,
    Filter,
    Settings,
    Add,
    Check,
    Back,
    Forward,
    ChevronLeft,
    ChevronRight,
    ChevronUp,
    ChevronDown,
    Pin,
    Edit,
    Share,
    Delete,
    Reminder,
    ReminderOff,
    Palette,
    Close,
    Seal,
    Scroll,
    Cloud,
    Info,
    Fan,
    Ruyi,
    Plum,
    Book,
    Bookmark,
    Grid
}

enum class SongSettingMarkKind {
    Appearance,
    Widget,
    Display,
    Categories,
    Reminders,
    Milestone,
    Data,
    About
}

@Composable
fun SongLineIcon(
    kind: SongLineIconKind,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = 20.dp,
    strokeWidth: Dp = 1.5.dp
) {
    val semanticModifier = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics { this.contentDescription = contentDescription }
    }
    Box(modifier = semanticModifier.size(size)) {
        Canvas(modifier = Modifier.size(size)) {
            drawSongLineIcon(kind = kind, tint = tint, strokeWidth = strokeWidth.toPx())
        }
    }
}

@Composable
fun SongSettingMark(
    kind: SongSettingMarkKind,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 20.dp
) {
    val iconKind = when (kind) {
        SongSettingMarkKind.Appearance -> SongLineIconKind.Palette
        SongSettingMarkKind.Widget -> SongLineIconKind.Grid
        SongSettingMarkKind.Display -> SongLineIconKind.Scroll
        SongSettingMarkKind.Categories -> SongLineIconKind.Bookmark
        SongSettingMarkKind.Reminders -> SongLineIconKind.Reminder
        SongSettingMarkKind.Milestone -> SongLineIconKind.Plum
        SongSettingMarkKind.Data -> SongLineIconKind.Book
        SongSettingMarkKind.About -> SongLineIconKind.Seal
    }
    SongLineIcon(
        kind = iconKind,
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
        size = size,
        strokeWidth = 1.5.dp
    )
}

private fun DrawScope.drawSongLineIcon(
    kind: SongLineIconKind,
    tint: Color,
    strokeWidth: Float
) {
    val unit = size.minDimension / 24f
    val stroke = Stroke(
        width = strokeWidth,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round
    )
    fun p(x: Float, y: Float) = Offset(x * unit, y * unit)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        drawLine(tint, p(x1, y1), p(x2, y2), strokeWidth, StrokeCap.Round)
    }
    fun circle(x: Float, y: Float, radius: Float) {
        drawCircle(tint, radius * unit, p(x, y), style = stroke)
    }
    fun dot(x: Float, y: Float, radius: Float = 1.0f) {
        drawCircle(tint, radius * unit, p(x, y), style = Fill)
    }
    fun roundRect(x: Float, y: Float, w: Float, h: Float, r: Float) {
        drawRoundRect(
            color = tint,
            topLeft = p(x, y),
            size = Size(w * unit, h * unit),
            cornerRadius = CornerRadius(r * unit, r * unit),
            style = stroke
        )
    }
    fun path(block: Path.() -> Unit) {
        drawPath(Path().apply(block), tint, style = stroke)
    }

    when (kind) {
        SongLineIconKind.Search -> {
            circle(10.5f, 10.5f, 5.8f)
            line(14.7f, 14.7f, 19.5f, 19.5f)
        }
        SongLineIconKind.More -> {
            dot(12f, 6f, 1.2f)
            dot(12f, 12f, 1.2f)
            dot(12f, 18f, 1.2f)
        }
        SongLineIconKind.Filter -> {
            path {
                moveTo(4.5f * unit, 6f * unit)
                lineTo(19.5f * unit, 6f * unit)
                lineTo(13.8f * unit, 12.6f * unit)
                lineTo(13.8f * unit, 18.2f * unit)
                lineTo(10.2f * unit, 19.5f * unit)
                lineTo(10.2f * unit, 12.6f * unit)
                close()
            }
        }
        SongLineIconKind.Settings -> {
            circle(12f, 12f, 5.2f)
            circle(12f, 12f, 2.3f)
            for (i in 0 until 6) {
                val angle = Math.toRadians((i * 60 - 90).toDouble())
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                line(12f + 5.2f * cosA, 12f + 5.2f * sinA, 12f + 8.0f * cosA, 12f + 8.0f * sinA)
            }
        }
        SongLineIconKind.Add -> {
            line(12f, 5f, 12f, 19f)
            line(5f, 12f, 19f, 12f)
        }
        SongLineIconKind.Check -> {
            path {
                moveTo(5.2f * unit, 12.4f * unit)
                lineTo(9.8f * unit, 17f * unit)
                lineTo(18.8f * unit, 7.2f * unit)
            }
        }
        SongLineIconKind.Back -> {
            line(19f, 12f, 5.5f, 12f)
            path {
                moveTo(11f * unit, 6.5f * unit)
                lineTo(5.5f * unit, 12f * unit)
                lineTo(11f * unit, 17.5f * unit)
            }
        }
        SongLineIconKind.Forward -> {
            line(5f, 12f, 18.5f, 12f)
            path {
                moveTo(13f * unit, 6.5f * unit)
                lineTo(18.5f * unit, 12f * unit)
                lineTo(13f * unit, 17.5f * unit)
            }
        }
        SongLineIconKind.ChevronLeft -> {
            path {
                moveTo(14.5f * unit, 6f * unit)
                lineTo(8.5f * unit, 12f * unit)
                lineTo(14.5f * unit, 18f * unit)
            }
        }
        SongLineIconKind.ChevronRight -> {
            path {
                moveTo(9.5f * unit, 6f * unit)
                lineTo(15.5f * unit, 12f * unit)
                lineTo(9.5f * unit, 18f * unit)
            }
        }
        SongLineIconKind.ChevronUp -> {
            path {
                moveTo(6f * unit, 14.5f * unit)
                lineTo(12f * unit, 8.5f * unit)
                lineTo(18f * unit, 14.5f * unit)
            }
        }
        SongLineIconKind.ChevronDown -> {
            path {
                moveTo(6f * unit, 9.5f * unit)
                lineTo(12f * unit, 15.5f * unit)
                lineTo(18f * unit, 9.5f * unit)
            }
        }
        SongLineIconKind.Pin -> {
            path {
                moveTo(8.5f * unit, 5f * unit)
                lineTo(15.5f * unit, 5f * unit)
                lineTo(14.2f * unit, 10.8f * unit)
                lineTo(17f * unit, 13.8f * unit)
                lineTo(7f * unit, 13.8f * unit)
                lineTo(9.8f * unit, 10.8f * unit)
                close()
            }
            line(12f, 13.8f, 12f, 19.5f)
        }
        SongLineIconKind.Edit -> {
            path {
                moveTo(16.2f * unit, 4.8f * unit)
                lineTo(19.2f * unit, 7.8f * unit)
                lineTo(9.2f * unit, 17.8f * unit)
                lineTo(5.2f * unit, 18.8f * unit)
                lineTo(6.2f * unit, 14.8f * unit)
                close()
            }
            line(13.8f, 7.2f, 16.8f, 10.2f)
        }
        SongLineIconKind.Share -> {
            circle(7.2f, 12f, 2.2f)
            circle(16.8f, 6.5f, 2.2f)
            circle(16.8f, 17.5f, 2.2f)
            line(9.1f, 10.9f, 14.9f, 7.6f)
            line(9.1f, 13.1f, 14.9f, 16.4f)
        }
        SongLineIconKind.Delete -> {
            line(5.5f, 7f, 18.5f, 7f)
            path {
                moveTo(9.5f * unit, 7f * unit)
                lineTo(9.5f * unit, 4.8f * unit)
                lineTo(14.5f * unit, 4.8f * unit)
                lineTo(14.5f * unit, 7f * unit)
            }
            path {
                moveTo(7.2f * unit, 7f * unit)
                lineTo(8.2f * unit, 19f * unit)
                lineTo(15.8f * unit, 19f * unit)
                lineTo(16.8f * unit, 7f * unit)
            }
            line(10.5f, 10.2f, 10.8f, 15.8f)
            line(13.5f, 10.2f, 13.2f, 15.8f)
        }
        SongLineIconKind.Reminder -> {
            path {
                moveTo(7f * unit, 14f * unit)
                cubicTo(7f * unit, 8.8f * unit, 9.2f * unit, 5.8f * unit, 12f * unit, 5.8f * unit)
                cubicTo(14.8f * unit, 5.8f * unit, 17f * unit, 8.8f * unit, 17f * unit, 14f * unit)
                lineTo(18.5f * unit, 16.5f * unit)
                lineTo(5.5f * unit, 16.5f * unit)
                close()
            }
            line(12f, 4.2f, 12f, 5.8f)
            line(10.2f, 18.8f, 13.8f, 18.8f)
        }
        SongLineIconKind.ReminderOff -> {
            drawSongLineIcon(SongLineIconKind.Reminder, tint, strokeWidth)
            line(5f, 5f, 19f, 19f)
        }
        SongLineIconKind.Palette -> {
            path {
                moveTo(12f * unit, 4.8f * unit)
                cubicTo(7.4f * unit, 4.8f * unit, 4.6f * unit, 8.1f * unit, 4.6f * unit, 12.2f * unit)
                cubicTo(4.6f * unit, 16.8f * unit, 8.1f * unit, 19.2f * unit, 12.6f * unit, 18.6f * unit)
                cubicTo(14.1f * unit, 18.4f * unit, 13.8f * unit, 16.1f * unit, 15.6f * unit, 15.9f * unit)
                cubicTo(18f * unit, 15.7f * unit, 19.4f * unit, 14.2f * unit, 19.4f * unit, 11.8f * unit)
                cubicTo(19.4f * unit, 7.8f * unit, 16.2f * unit, 4.8f * unit, 12f * unit, 4.8f * unit)
                close()
            }
            dot(9.0f, 10.2f, 0.9f)
            dot(12.2f, 8.4f, 0.9f)
            dot(15.2f, 10.6f, 0.9f)
        }
        SongLineIconKind.Close -> {
            line(6.5f, 6.5f, 17.5f, 17.5f)
            line(17.5f, 6.5f, 6.5f, 17.5f)
        }
        SongLineIconKind.Seal -> {
            roundRect(5.5f, 5.5f, 13f, 13f, 2.5f)
            line(9f, 10f, 15f, 10f)
            line(9f, 14f, 15f, 14f)
        }
        SongLineIconKind.Scroll -> {
            roundRect(5.5f, 5f, 13f, 14f, 2f)
            line(8.5f, 8.8f, 15.5f, 8.8f)
            line(8.5f, 12f, 15.5f, 12f)
            line(8.5f, 15.2f, 13f, 15.2f)
        }
        SongLineIconKind.Cloud -> {
            path {
                moveTo(6.2f * unit, 14.6f * unit)
                cubicTo(6.4f * unit, 11.6f * unit, 8.6f * unit, 10.2f * unit, 10.8f * unit, 11f * unit)
                cubicTo(11.8f * unit, 8.2f * unit, 15.4f * unit, 7.8f * unit, 17.2f * unit, 10.4f * unit)
                cubicTo(19.4f * unit, 10.9f * unit, 20.4f * unit, 12.8f * unit, 19.8f * unit, 15f * unit)
                cubicTo(19.3f * unit, 16.6f * unit, 17.8f * unit, 17.5f * unit, 15.8f * unit, 17.5f * unit)
                lineTo(8.4f * unit, 17.5f * unit)
                cubicTo(6.5f * unit, 17.5f * unit, 5.8f * unit, 16.3f * unit, 6.2f * unit, 14.6f * unit)
                close()
            }
        }
        SongLineIconKind.Info -> {
            circle(12f, 12f, 7.5f)
            line(12f, 11f, 12f, 16f)
            dot(12f, 8.2f, 0.9f)
        }
        SongLineIconKind.Fan -> {
            path {
                moveTo(6f * unit, 13.5f * unit)
                cubicTo(7f * unit, 7.4f * unit, 11.8f * unit, 4.8f * unit, 18f * unit, 7.4f * unit)
                cubicTo(17.2f * unit, 13f * unit, 12.8f * unit, 16.8f * unit, 6f * unit, 13.5f * unit)
                close()
            }
            line(11.6f, 15.8f, 10f, 19.5f)
            line(8.6f, 12.5f, 16.6f, 8.4f)
            line(10.8f, 13.9f, 14.8f, 7f)
        }
        SongLineIconKind.Ruyi -> {
            path {
                moveTo(6.2f * unit, 12.8f * unit)
                cubicTo(7.4f * unit, 9.4f * unit, 10.8f * unit, 10.1f * unit, 12f * unit, 12.1f * unit)
                cubicTo(13.2f * unit, 10.1f * unit, 16.6f * unit, 9.4f * unit, 17.8f * unit, 12.8f * unit)
                cubicTo(16.6f * unit, 15.8f * unit, 13.8f * unit, 15.8f * unit, 12f * unit, 13.8f * unit)
                cubicTo(10.2f * unit, 15.8f * unit, 7.4f * unit, 15.8f * unit, 6.2f * unit, 12.8f * unit)
                close()
            }
            line(12f, 13.8f, 12f, 19f)
            line(9.6f, 19f, 14.4f, 19f)
        }
        SongLineIconKind.Plum -> {
            circle(12f, 12f, 1.1f)
            for (i in 0 until 5) {
                val angle = Math.toRadians((i * 72 - 90).toDouble())
                circle(12f + 4.3f * cos(angle).toFloat(), 12f + 4.3f * sin(angle).toFloat(), 2.1f)
            }
        }
        SongLineIconKind.Bookmark -> {
            path {
                moveTo(7f * unit, 5f * unit)
                lineTo(17f * unit, 5f * unit)
                lineTo(17f * unit, 19f * unit)
                lineTo(12f * unit, 15.5f * unit)
                lineTo(7f * unit, 19f * unit)
                close()
            }
            line(10f, 8.8f, 14f, 8.8f)
        }
        SongLineIconKind.Book -> {
            path {
                moveTo(5.8f * unit, 6.6f * unit)
                cubicTo(8.1f * unit, 5.6f * unit, 10.3f * unit, 5.8f * unit, 12f * unit, 7.2f * unit)
                cubicTo(13.7f * unit, 5.8f * unit, 15.9f * unit, 5.6f * unit, 18.2f * unit, 6.6f * unit)
                lineTo(18.2f * unit, 18f * unit)
                cubicTo(15.9f * unit, 17f * unit, 13.7f * unit, 17f * unit, 12f * unit, 18.4f * unit)
                cubicTo(10.3f * unit, 17f * unit, 8.1f * unit, 17f * unit, 5.8f * unit, 18f * unit)
                close()
            }
            line(12f, 7.2f, 12f, 18.4f)
        }
        SongLineIconKind.Grid -> {
            roundRect(5.2f, 5.2f, 5.6f, 5.6f, 1.5f)
            roundRect(13.2f, 5.2f, 5.6f, 5.6f, 1.5f)
            roundRect(5.2f, 13.2f, 5.6f, 5.6f, 1.5f)
            roundRect(13.2f, 13.2f, 5.6f, 5.6f, 1.5f)
        }
    }
}
