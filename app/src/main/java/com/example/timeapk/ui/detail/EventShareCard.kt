package com.example.timeapk.ui.detail

import android.graphics.Bitmap
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import com.example.timeapk.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SharePaper {
    Xuan, Ink, Celadon
}

enum class ShareLayout {
    Classic, FramedPhoto, Story
}

data class EventShareCardData(
    val title: String,
    val categoryLabel: String,
    val dateText: String,
    val timeText: String,
    val timeLabel: String,
    val accentColor: Color,
    val brandText: String,
    /** 事件配图，淡淡铺在纸笺底层；null 表示无配图。 */
    val backgroundImage: Bitmap? = null,
    val paper: SharePaper = SharePaper.Xuan,
    val typeface: Typeface? = null,
    val numberTypeface: Typeface? = null,
    val lunarText: String? = null,
    val note: String? = null,
    val layout: ShareLayout = ShareLayout.Classic,
    val timeUnit: String = ""
)

fun buildEventShareCardData(
    title: String,
    categoryLabel: String,
    dateText: String,
    timeText: String,
    timeLabel: String,
    accentColor: Color,
    brandText: String,
    backgroundImage: Bitmap? = null
): EventShareCardData {
    return EventShareCardData(
        title = title,
        categoryLabel = categoryLabel,
        dateText = dateText,
        timeText = timeText,
        timeLabel = timeLabel,
        accentColor = accentColor,
        brandText = brandText,
        backgroundImage = backgroundImage
    )
}

@Composable
fun EventShareCard(
    data: EventShareCardData,
    modifier: Modifier = Modifier
) {
    var rendered by remember(data) { mutableStateOf<Result<Bitmap>?>(null) }
    LaunchedEffect(data) {
        rendered = withContext(Dispatchers.Default) {
            try {
                Result.success(EventShareImageRenderer().renderPreview(data))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            } catch (oom: OutOfMemoryError) {
                Result.failure(oom)
            }
        }
    }
    // Do not recycle the preview on dispose: RenderThread may still draw the last
    // frame that references it ("trying to use a recycled bitmap"). GC frees it.
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val bitmap = rendered?.getOrNull()
        if (bitmap != null) {
            val formattedTime = if (data.timeUnit.isNotBlank()) {
                "${data.timeText}${data.timeUnit}"
            } else {
                data.timeText
            }
            Image(
                bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                contentDescription = listOf(data.categoryLabel, data.title, data.dateText, formattedTime, data.timeLabel)
                    .filter(String::isNotBlank).joinToString(", "),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            Text(stringResource(if (rendered == null) R.string.share_image_preparing else R.string.share_image_failed))
        }
    }
}
