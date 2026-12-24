package org.commcare.android.tests.formentry

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareApplication
import org.commcare.CommCareTestApplication
import org.commcare.activities.FormEntryActivity
import org.commcare.android.util.ActivityLaunchUtils
import org.commcare.android.util.TestAppInstaller
import org.commcare.preferences.MainConfigurablePreferences
import org.commcare.utils.RobolectricUtil
import org.commcare.views.QuestionsView
import org.commcare.views.widgets.IntegerWidget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.android.util.concurrent.PausedExecutorService
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowPausedAsyncTask

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class FormEntryAutoSaveRecreationTest {
    private val saveExecutor = PausedExecutorService()

    @Before
    fun setup() {
        TestAppInstaller.installAppAndLogin(
            "jr://resource/commcare-apps/form_nav_tests/profile.ccpr",
            "test",
            "123",
        )
        (CommCareTestApplication.instance() as CommCareTestApplication).initWorkManager()
        CommCareApplication
            .instance()
            .currentApp.appPreferences
            .edit()
            .putString(MainConfigurablePreferences.AUTO_SAVE_FORM_ON_PAUSE, "yes")
            .commit()
    }

    @After
    fun tearDown() {
        saveExecutor.shutdownNow()
        ShadowPausedAsyncTask.reset()
    }

    @Test
    fun `rotating the form does not start an auto-save`() {
        val controller = startFormEntry()
        (questionsViewOf(controller.get()).widgets[0] as IntegerWidget).setAnswer("2")

        ShadowPausedAsyncTask.overrideExecutor(saveExecutor)
        controller.recreate()

        // No save carried over, so the recreated activity rebuilds its view straight away
        val restored = questionsViewOf(controller.get()).widgets[0] as IntegerWidget
        assertEquals("2", restored.answer?.displayText)
    }

    @Test
    fun `leaving the form while a carried-over auto-save is running keeps the answers`() {
        val controller = startFormEntry()
        (questionsViewOf(controller.get()).widgets[0] as IntegerWidget).setAnswer("2")

        leaveAndReturnWhileTheAutoSaveIsHeld(controller)
        controller.recreate()
        // The recreated activity has no question view until the carried-over save finishes
        controller.pause().stop()
        controller.restart().start().resume()

        saveExecutor.runAll()
        ShadowLooper.idleMainLooper()
        val restored = questionsViewOf(controller.get()).widgets[0] as IntegerWidget
        assertEquals("2", restored.answer?.displayText)
    }

    // Leaving the form starts the auto-save; holding it lets a later rotation carry it over
    private fun leaveAndReturnWhileTheAutoSaveIsHeld(controller: ActivityController<FormEntryActivity>) {
        ShadowPausedAsyncTask.overrideExecutor(saveExecutor)
        controller.pause().stop()
        controller.restart().start().resume()
    }

    private fun startFormEntry(): ActivityController<FormEntryActivity> {
        val formEntryIntent =
            ActivityLaunchUtils.buildHomeActivityForFormEntryLaunch("m0-f0").nextStartedActivity
        val controller =
            Robolectric
                .buildActivity(FormEntryActivity::class.java, formEntryIntent)
                .create()
                .start()
                .resume()
        RobolectricUtil.flushBackgroundThread(controller.get())
        return controller
    }

    private fun questionsViewOf(activity: FormEntryActivity): QuestionsView {
        val view = activity.odkView
        assertNotNull(view)
        return view
    }
}
