package com.example.timeapk.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.os.Binder
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.TypefaceSpan
import android.util.TypedValue
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.timeapk.R
import com.example.timeapk.ui.theme.DEFAULT_FONT_PRESET
import com.example.timeapk.ui.theme.FONT_PRESET_NOTO_SERIF_SC
import com.example.timeapk.ui.theme.FONT_PRESET_SONG_TITLE_SANS_BODY
import com.example.timeapk.ui.theme.FONT_PRESET_SYSTEM_SANS
import com.example.timeapk.ui.theme.FONT_PRESET_SYSTEM_SERIF
import com.example.timeapk.ui.theme.FONT_PRESET_ZCOOL_XIAOWEI
import com.example.timeapk.ui.theme.SongOpticalTypefaceResolver
import com.example.timeapk.ui.theme.sanitizeFontPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class CountdownWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return CountdownRemoteViewsFactory(applicationContext, intent)
    }
}

internal class CountdownRemoteViewsFactory(
    private val context: Context,
    intent: Intent
) : RemoteViewsService.RemoteViewsFactory {

    private val widgetSizeBucket: Int = intent.getIntExtra(
        WidgetSizeBucket.EXTRA_SIZE_BUCKET,
        WidgetSizeBucket.MEDIUM
    )
    private val appWidgetId: Int = intent.getIntExtra(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID
    )

    @Volatile
    private var snapshot: WidgetContentSnapshot? = null

    override fun onCreate() = Unit

    override fun onDestroy() {
        snapshot = null
    }

    override fun onDataSetChanged() {
        val identityToken = Binder.clearCallingIdentity()
        try {
            runBlocking(Dispatchers.IO) {
                // Android can synchronously call this while updateAppWidget holds the provider
                // refresh lock. Never acquire that lock here; publish the collection atomically.
                snapshot = WidgetContentResolver.load(
                    context = context,
                    appWidgetId = appWidgetId.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID },
                    sizeBucket = widgetSizeBucket
                )
            }
        } finally {
            Binder.restoreCallingIdentity(identityToken)
        }
    }

    override fun getCount(): Int = snapshot?.items?.size ?: 0

    override fun getViewAt(position: Int): RemoteViews? {
        val current = snapshot ?: return null
        val item = current.items.getOrNull(position) ?: return null
        return buildWidgetItemRemoteViews(
            context = context,
            item = item,
            textStyle = current.textStyle,
            renderStyle = current.renderStyle,
            widthDp = current.widthDp,
            fontPreset = current.fontPreset
        )
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 2

    override fun getItemId(position: Int): Long =
        snapshot?.items?.getOrNull(position)?.eventId?.toLong() ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}

internal fun buildWidgetItemRemoteViews(
    context: Context,
    item: WidgetRenderedItem,
    textStyle: WidgetTextStyle,
    renderStyle: WidgetRenderStyle,
    widthDp: Int = 110,
    fontPreset: Int = DEFAULT_FONT_PRESET
): RemoteViews {
    fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    val cleanFontPreset = sanitizeFontPreset(fontPreset)
    val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = SongOpticalTypefaceResolver.resolveNumberTypeface(context, cleanFontPreset, textStyle.valueSp)
    }
    val dotReservePx = dp(12)
    val available = (dp(widthDp) - 2 * context.resources.getDimensionPixelSize(R.dimen.widget_content_padding) -
        2 * dp(textStyle.paddingHorizontalDp) - dotReservePx).coerceAtLeast(1)
    val candidates = listOf(item.fullValue, item.compactValue, item.shortValue).distinct()
    val fitted = WidgetValueFormatter.fitMeasuredValueWithShrink(
        candidates = candidates,
        availableWidth = available.toFloat(),
        gap = dp(4).toFloat(),
        baseSp = textStyle.valueSp
    ) { candidate, sp ->
        valuePaint.typeface = SongOpticalTypefaceResolver.resolveNumberTypeface(context, cleanFontPreset, sp)
        valuePaint.textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            sp,
            context.resources.displayMetrics
        )
        valuePaint.measureText(candidate)
    }
    val layout = if (!fitted.stacked) renderStyle.itemLayoutResId else when (renderStyle.itemLayoutResId) {
        R.layout.widget_countdown_item_shadow_dark -> R.layout.widget_countdown_item_stacked_shadow_dark
        R.layout.widget_countdown_item_shadow_light -> R.layout.widget_countdown_item_stacked_shadow_light
        else -> R.layout.widget_countdown_item_stacked
    }
    val (titleFamily, valueFamily) = widgetItemFontFamilies(cleanFontPreset)
    val bottomPaddingPx = dp(textStyle.paddingVerticalDp + ((textStyle.dividerHeightDp - 6).coerceAtLeast(0) / 2))
    return RemoteViews(context.packageName, layout).apply {
        setInt(R.id.widget_item_dot, "setColorFilter", item.markerColor)
        setTextViewText(R.id.widget_item_title, applyFontFamilySpan(item.title, titleFamily))
        setTextViewText(R.id.widget_item_value, applyFontFamilySpan(fitted.text, valueFamily))
        setContentDescription(R.id.widget_item_root, item.contentDescription)
        setWidgetTextColors(
            context, renderStyle,
            primaryIds = intArrayOf(R.id.widget_item_title),
            accentIds = intArrayOf(R.id.widget_item_value)
        )
        setTextViewTextSize(R.id.widget_item_title, TypedValue.COMPLEX_UNIT_SP, textStyle.titleSp)
        setTextViewTextSize(R.id.widget_item_value, TypedValue.COMPLEX_UNIT_SP, fitted.valueSp)
        setViewPadding(
            R.id.widget_item_root,
            dp(textStyle.paddingHorizontalDp),
            dp(textStyle.paddingVerticalDp),
            dp(textStyle.paddingHorizontalDp),
            bottomPaddingPx
        )
        setOnClickFillInIntent(
            R.id.widget_item_root,
            Intent().apply { putExtra("open_event_id", item.eventId) }
        )
    }
}

private fun widgetItemFontFamilies(fontPreset: Int): Pair<String?, String?> = when (fontPreset) {
    FONT_PRESET_SONG_TITLE_SANS_BODY -> "sans-serif" to "serif"
    FONT_PRESET_NOTO_SERIF_SC,
    FONT_PRESET_ZCOOL_XIAOWEI,
    FONT_PRESET_SYSTEM_SERIF -> "serif" to "serif"
    FONT_PRESET_SYSTEM_SANS -> "sans-serif" to "sans-serif"
    else -> null to null
}

private fun applyFontFamilySpan(text: String, family: String?): CharSequence {
    if (family == null || text.isEmpty()) return text
    return SpannableString(text).apply {
        setSpan(TypefaceSpan(family), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}
