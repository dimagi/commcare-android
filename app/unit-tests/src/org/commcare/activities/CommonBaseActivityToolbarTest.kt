package org.commcare.activities

import android.os.Bundle
import android.view.View
import androidx.appcompat.widget.Toolbar
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.dalvik.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class CommonBaseActivityToolbarTest {
    @Test
    fun `the toolbar becomes the action bar under a theme without one`() {
        val activity = Robolectric.buildActivity(NoActionBarThemeActivity::class.java).setup().get()

        val actionBar = activity.supportActionBar
        assertNotNull(actionBar)
        assertTrue(actionBar!!.displayOptions and androidx.appcompat.app.ActionBar.DISPLAY_HOME_AS_UP != 0)
        assertEquals(View.VISIBLE, activity.toolbar().visibility)
    }

    @Test
    fun `the toolbar is hidden when the theme already gives the window an action bar`() {
        val activity = Robolectric.buildActivity(WindowActionBarThemeActivity::class.java).setup().get()

        assertEquals(View.GONE, activity.toolbar().visibility)
    }

    abstract class ToolbarTestActivity(
        private val themeId: Int,
    ) : CommonBaseActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(themeId)
            super.onCreate(savedInstanceState)
            setContentView(Toolbar(this).apply { id = R.id.toolbar })
        }

        fun toolbar(): Toolbar = findViewById(R.id.toolbar)
    }

    class NoActionBarThemeActivity : ToolbarTestActivity(R.style.CommonTheme_NoActionBar)

    class WindowActionBarThemeActivity : ToolbarTestActivity(R.style.CommonTheme)
}
