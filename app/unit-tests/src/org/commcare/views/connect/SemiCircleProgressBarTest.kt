package org.commcare.views.connect

import android.view.ContextThemeWrapper
import android.view.View
import android.view.View.MeasureSpec
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.dalvik.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@Config(application = CommCareTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class SemiCircleProgressBarTest {
    @Test
    fun `text sits inside the arc at the default font size`() {
        val bar = layOut(newBar(current = 25, max = 40))

        assertEquals(arc(bar).bottom, textContainer(bar).bottom)
    }

    @Test
    fun `large numbers at the default font size stay inside the arc`() {
        val bar = layOut(newBar(current = 9834, max = 12500))

        assertEquals(arc(bar).bottom, textContainer(bar).bottom)
    }

    @Test
    fun `text moves below the arc when it would reach it`() {
        RuntimeEnvironment.setFontScale(2.0f)
        val bar = layOut(newBar(current = 9834, max = 12500))

        assertTrue(textContainer(bar).top >= arc(bar).bottom)
        assertTrue(bar.height >= textContainer(bar).bottom)
        assertEquals(bar.width, textContainer(bar).width)
    }

    @Test
    fun `text moves back inside the arc when it fits again`() {
        RuntimeEnvironment.setFontScale(2.0f)
        val bar = layOut(newBar(current = 9834, max = 12500))
        assertTrue(textContainer(bar).top >= arc(bar).bottom)

        bar.max = 40
        bar.current = 25
        bar.descriptionText = null
        layOut(bar)

        assertEquals(arc(bar).bottom, textContainer(bar).bottom)
    }

    private fun newBar(
        current: Int,
        max: Int,
    ) = SemiCircleProgressBar(
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.ConnectTheme),
    ).apply {
        this.max = max
        this.current = current
        descriptionText = "total visits completed"
    }

    private fun layOut(bar: SemiCircleProgressBar): SemiCircleProgressBar {
        val width = (BAR_WIDTH_DP * bar.resources.displayMetrics.density).toInt()
        bar.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        bar.layout(0, 0, bar.measuredWidth, bar.measuredHeight)
        return bar
    }

    private fun arc(bar: View) = bar.findViewById<View>(R.id.semi_circle_arc)

    private fun textContainer(bar: View) = bar.findViewById<View>(R.id.semi_circle_text_container)

    private companion object {
        const val BAR_WIDTH_DP = 264
    }
}
