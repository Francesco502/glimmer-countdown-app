package com.example.timeapk.widget

import android.content.res.Configuration
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.timeapk.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class SingleEventWidgetTodayLayoutTest {
    @Test
    fun birthdayTodayAndLongNumbersFitSmallWidgetWithLargestConfiguredAndSystemFonts() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            listOf(Locale.SIMPLIFIED_CHINESE, Locale.ENGLISH).forEach { locale ->
                listOf(1f, 1.6f).forEach { systemFontScale ->
                    val base = instrumentation.targetContext
                    val context = base.createConfigurationContext(Configuration(base.resources.configuration).apply {
                        setLocale(locale)
                        fontScale = systemFontScale
                    })
                    val todayText = context.getString(R.string.widget_birthday_today)
                    val cases = listOf(
                        SingleEventWidgetText(7, "Birthday", "", todayText, "", "2026-10-20", true),
                        SingleEventWidgetText(8, "Long countdown", "还有", "12,345", if (locale == Locale.ENGLISH) "days" else "天", "2060-10-20", false)
                    )
                    cases.forEach { text ->
                        val root = SingleEventWidgetProvider.buildViews(
                            context = context,
                            appWidgetId = text.eventId,
                            text = text,
                            config = WidgetConfig(fontScale = 1.6f),
                            theme = WidgetThemeResolver.resolve(context),
                            widthDp = 110,
                            heightDp = 110
                        ).apply(context, FrameLayout(context))
                        val size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 110f, context.resources.displayMetrics).roundToInt()
                        val exact = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
                        root.measure(exact, exact)
                        root.layout(0, 0, size, size)
                        val heroImage = root.findViewById<ImageView>(R.id.single_hero_image)
                        val parent = heroImage.parent as View
                        val availableWidth = parent.width - parent.paddingLeft - parent.paddingRight

                        assertEquals(View.VISIBLE, heroImage.visibility)
                        assertEquals(View.GONE, root.findViewById<View>(R.id.single_text_hero_row).visibility)
                        assertNotNull(heroImage.drawable)
                        assertTrue(
                            "$locale (${text.number}) at system scale $systemFontScale overflows widget width",
                            heroImage.measuredWidth <= availableWidth + 1
                        )
                    }
                }
            }
        }
    }
}
