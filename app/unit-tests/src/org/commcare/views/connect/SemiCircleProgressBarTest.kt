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
        val bar = layOut(createBar(current = 25, max = 40))

        assertTextInsideArc(bar)
    }

    @Test
    fun `large numbers at the default font size stay inside the arc`() {
        val bar = layOut(createBar(current = 9834, max = 12500))

        assertTextInsideArc(bar)
    }

    @Test
    fun `text moves below the arc when it would reach it`() {
        RuntimeEnvironment.setFontScale(2.0f)
        val bar = layOut(createBar(current = 9834, max = 12500))

        assertTextBelowArc(bar)
        assertEquals("text below the arc should span the whole view", bar.width, findTextContainer(bar).width)
    }

    @Test
    fun `text below an inset arc spans the full width`() {
        RuntimeEnvironment.setFontScale(2.0f)
        val bar = layOut(createProgressCardBar(current = 9834, max = 12500))
        val inset = bar.resources.getDimensionPixelSize(R.dimen.connect_progress_card_semi_circle_inset)

        assertEquals("arcInset should narrow the arc", bar.width - 2 * inset, findArc(bar).width)
        assertTextBelowArc(bar)
        assertEquals("text below the arc should span the whole view", bar.width, findTextContainer(bar).width)
    }

    @Test
    fun `text moves back inside the arc when it fits again`() {
        RuntimeEnvironment.setFontScale(2.0f)
        val bar = layOut(createBar(current = 9834, max = 12500))
        assertTextBelowArc(bar)

        bar.max = 40
        bar.current = 25
        bar.descriptionText = null
        layOut(bar)

        assertTextInsideArc(bar)
    }

    private fun createBar(
        current: Int,
        max: Int,
    ): SemiCircleProgressBar = SemiCircleProgressBar(themedContext()).apply { setValues(current, max) }

    private fun createProgressCardBar(
        current: Int,
        max: Int,
    ): SemiCircleProgressBar =
        ConnectProgressCard(themedContext())
            .findViewById<SemiCircleProgressBar>(R.id.progress_card_semi_circle)
            .apply { setValues(current, max) }

    private fun themedContext() = ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.ConnectTheme)

    private fun SemiCircleProgressBar.setValues(
        current: Int,
        max: Int,
    ) {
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

    private fun assertTextInsideArc(bar: View) {
        assertEquals(
            "text should sit on the arc's flat edge, inside the arc",
            findArc(bar).bottom,
            findTextContainer(bar).bottom,
        )
    }

    private fun assertTextBelowArc(bar: View) {
        assertTrue(
            "text (top ${findTextContainer(bar).top}) should start below the arc (bottom ${findArc(bar).bottom})",
            findTextContainer(bar).top >= findArc(bar).bottom,
        )
        assertTrue("the view should grow to hold the text below the arc", bar.height >= findTextContainer(bar).bottom)
    }

    private fun findArc(bar: View) = bar.findViewById<View>(R.id.semi_circle_arc)

    private fun findTextContainer(bar: View) = bar.findViewById<View>(R.id.semi_circle_text_container)

    private companion object {
        const val BAR_WIDTH_DP = 264
    }
}
