package org.commcare.android.tests.activities;

import android.content.Intent;
import android.view.Menu;
import android.widget.ListView;

import org.commcare.CommCareApplication;
import org.commcare.CommCareTestApplication;
import org.commcare.activities.FormEntryActivity;
import org.commcare.activities.FormRecordListActivity;
import org.commcare.activities.StandardHomeActivity;
import org.commcare.adapters.IncompleteFormListAdapter;
import org.commcare.android.database.user.models.FormRecord;
import org.commcare.android.javarosa.AndroidLogEntry;
import org.commcare.android.util.SavedFormLoader;
import org.commcare.android.util.TestAppInstaller;
import org.commcare.dalvik.R;
import org.commcare.home.HomeRequestCodes;
import org.commcare.logging.AndroidLogger;
import org.commcare.util.LogTypes;
import org.commcare.utils.RobolectricUtil;
import org.javarosa.core.services.Logger;
import org.javarosa.core.services.locale.Localization;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowListView;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;

import java.util.Date;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * @author Phillip Mates (pmates@dimagi.com)
 */
@Config(application = CommCareTestApplication.class)
@RunWith(AndroidJUnit4.class)
public class FormRecordListActivityTest {
    @Before
    public void setup() {
        TestAppInstaller.installAppAndLogin(
                "jr://resource/commcare-apps/form_nav_tests/profile.ccpr",
                "test", "123");
        SavedFormLoader.loadFormsFromPayload("/commcare-apps/form_nav_tests/form_instances_restore.xml",
                FormRecord.STATUS_SAVED);
    }

    /**
     * Opens up the saved form list activity, checks that 2 forms are listed,
     * and opens the first one
     */
    @Test
    public void openSavedFormViewTest() {
        openASavedForm(2, 0);
    }

    @Test
    public void fetchFormsFromFile_doesNotSubmitQuarantineReport() {
        CommCareApplication.instance().getCurrentApp().getAppPreferences().edit()
                .putString("cc-local-form-payload-file-path", "/no/such/payload.xml")
                .commit();
        FormRecordListActivity savedFormsActivity =
                Robolectric.buildActivity(FormRecordListActivity.class).setup().get();
        ShadowLooper.idleMainLooper();

        List<String> loggedTypes = recordLoggedTypes();
        selectOptionsMenuItem(savedFormsActivity, Localization.get("app.workflow.forms.fetch.file"));

        assertTrue(ShadowToast.showedToast(Localization.get("payload.file.not.exist")));
        assertFalse(loggedTypes.contains(LogTypes.TYPE_ERROR_STORAGE));
    }

    private static List<String> recordLoggedTypes() {
        List<String> loggedTypes = new CopyOnWriteArrayList<>();
        Logger.registerLogger(new AndroidLogger(
                CommCareApplication.instance().getUserStorage(AndroidLogEntry.STORAGE_KEY, AndroidLogEntry.class)) {
            @Override
            public void log(String type, String message, Date logDate) {
                loggedTypes.add(type);
                super.log(type, message, logDate);
            }
        });
        return loggedTypes;
    }

    private static void selectOptionsMenuItem(FormRecordListActivity activity, String title) {
        Menu menu = Shadows.shadowOf(activity).getOptionsMenu();
        for (int i = 0; i < menu.size(); i++) {
            if (title.contentEquals(menu.getItem(i).getTitle())) {
                activity.onOptionsItemSelected(menu.getItem(i));
                return;
            }
        }
        fail("No menu item titled " + title);
    }

    public static void openASavedForm(int expectedFormCount, int formIndexToSelect) {
        Intent savedFormsIntent =
                new Intent(ApplicationProvider.getApplicationContext(), FormRecordListActivity.class);
        ShadowActivity homeActivityShadow = prepSavedFormsActivity(savedFormsIntent);

        FormRecordListActivity savedFormsActivity =
                Robolectric.buildActivity(FormRecordListActivity.class, savedFormsIntent)
                        .create().start()
                        .resume().get();

        // wait for saved forms to load
        ShadowLooper.idleMainLooper();

        ShadowListView shadowEntityList = assertSavedFormEntries(expectedFormCount, savedFormsActivity);
        shadowEntityList.performItemClick(formIndexToSelect);

        launchFormEntryForSavedForm(homeActivityShadow, savedFormsIntent, savedFormsActivity);
    }

    private static ShadowActivity prepSavedFormsActivity(Intent savedFormsIntent) {
        StandardHomeActivity homeActivity =
                Robolectric.buildActivity(StandardHomeActivity.class).create().get();
        ShadowActivity homeActivityShadow = Shadows.shadowOf(homeActivity);
        homeActivity.startActivityForResult(savedFormsIntent,
                HomeRequestCodes.GET_INCOMPLETE_FORM);

        // Call this to remove activity from stack, so we can access future activities...
        homeActivityShadow.getNextStartedActivityForResult();

        return homeActivityShadow;
    }

    private static ShadowListView assertSavedFormEntries(int expectedFormCount,
                                                         FormRecordListActivity savedFormActivity) {
        ListView entityList =
                savedFormActivity.findViewById(R.id.screen_entity_select_list);
        IncompleteFormListAdapter adapter =
                (IncompleteFormListAdapter)entityList.getAdapter();
        adapter.setFormFilter(FormRecordListActivity.FormRecordFilter.Submitted);
        adapter.resetRecords();
        try {
            adapter.getLoader().get();
        } catch (ExecutionException | InterruptedException e) {
            throw new RuntimeException("Loading forms failed due to " + e.getMessage(), e);
        }
        ShadowLooper.idleMainLooper();
        assertEquals(expectedFormCount, adapter.getCount());
        return Shadows.shadowOf(entityList);
    }

    private static void launchFormEntryForSavedForm(ShadowActivity homeActivityShadow,
                                                    Intent savedFormsIntent,
                                                    FormRecordListActivity savedFormsActivity) {

        ShadowActivity formRecordShadow = Shadows.shadowOf(savedFormsActivity);
        homeActivityShadow.receiveResult(savedFormsIntent,
                formRecordShadow.getResultCode(),
                formRecordShadow.getResultIntent());
        ShadowActivity.IntentForResult formEntryIntent =
                homeActivityShadow.getNextStartedActivityForResult();
        FormEntryActivity formEntryActivity =
                Robolectric.buildActivity(FormEntryActivity.class, formEntryIntent.intent)
                        .create().start().resume().get();
        RobolectricUtil.flushBackgroundThread(formEntryActivity);
        assertNotNull(FormEntryActivity.mFormController);
    }
}
