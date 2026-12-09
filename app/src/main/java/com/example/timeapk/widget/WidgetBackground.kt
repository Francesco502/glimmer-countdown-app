package com.example.timeapk.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.example.timeapk.R

internal fun RemoteViews.setWidgetBackground(
    context: Context,
    style: WidgetRenderStyle,
    widthDp: Int = 220,
    heightDp: Int = 220
) {
    val isLiquidGlass = style.liquidGlassSpec != null
    val translucent = style.backgroundAlpha < 255
    val showImageLayer = if (isLiquidGlass) style.backgroundAlpha > 0 else translucent
    // Keep the launcher background at the root; only the image layer fades, never the text.
    setInt(
        android.R.id.background, "setBackgroundResource",
        if (translucent || isLiquidGlass) style.rootFrameResId else style.backgroundResId
    )
    setImageViewResource(R.id.widget_background_image, style.backgroundResId)
    setInt(R.id.widget_background_image, "setImageAlpha", style.backgroundAlpha)
    setViewVisibility(R.id.widget_background_image, if (showImageLayer) View.VISIBLE else View.GONE)

    val rimSpec = style.liquidGlassSpec
    if (rimSpec != null) {
        val rimBitmap = WidgetLiquidGlassRenderer.render(context, rimSpec, widthDp, heightDp)
        setImageViewBitmap(R.id.widget_glass_rim, rimBitmap)
        setViewVisibility(R.id.widget_glass_rim, View.VISIBLE)
    } else {
        setImageViewResource(R.id.widget_glass_rim, 0)
        setViewVisibility(R.id.widget_glass_rim, View.GONE)
    }
}
