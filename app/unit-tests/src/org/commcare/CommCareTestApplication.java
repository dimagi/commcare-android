package org.commcare;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Environment;
import android.os.StrictMode;
import android.util.Log;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.lifecycle.ProcessLifecycleOwner;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitor;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.work.Configuration;
import androidx.work.WorkManager;
import androidx.work.testing.SynchronousExecutor;
import androidx.work.testing.WorkManagerTestInitHelper;

import com.google.android.gms.common.GoogleApiAvailabilityLight;
import com.google.common.collect.Multimap;
import com.google.firebase.analytics.FirebaseAnalytics;

import org.commcare.android.database.app.models.UserKeyRecord;
import org.commcare.android.mocks.ModernHttpRequesterMock;
import org.commcare.android.util.TestUtils;
import org.commcare.connect.database.ConnectDatabaseHelper;
import org.commcare.core.encryption.CryptUtil;
import org.commcare.core.interfaces.HttpResponseProcessor;
import org.commcare.core.network.AuthInfo;
import org.commcare.core.network.HTTPMethod;
import org.commcare.core.network.ModernHttpRequester;
import org.commcare.dalvik.BuildConfig;
import org.commcare.heartbeat.HeartbeatRequester;
import org.commcare.heartbeat.TestHeartbeatRequester;
import org.commcare.models.AndroidPrototypeFactory;
import org.commcare.models.database.AndroidPrototypeFactorySetup;
import org.commcare.models.database.HybridFileBackedSqlStorage;
import org.commcare.models.database.HybridFileBackedSqlStorageMock;
import org.commcare.models.database.IDatabase;
import org.commcare.models.database.UnencryptedDatabaseAdapter;
import org.commcare.models.database.app.DatabaseAppOpenHelperMock;
import org.commcare.models.database.connect.DatabaseConnectOpenHelperMock;
import org.commcare.models.database.global.DatabaseGlobalOpenHelperMock;
import org.commcare.models.database.user.DatabaseUserOpenHelperMock;
import org.commcare.models.encryption.ByteEncrypter;
import org.commcare.network.DataPullRequester;
import org.commcare.network.LocalReferencePullResponseFactory;
import org.commcare.personalid.notifications.PushNotificationApiHelper;
import org.commcare.services.CommCareSessionService;
import org.commcare.utils.AndroidCacheDirSetup;
import org.javarosa.core.model.User;
import org.javarosa.core.reference.ReferenceHandler;
import org.javarosa.core.reference.ReferenceManager;
import org.javarosa.core.reference.ResourceReferenceFactory;
import org.javarosa.core.services.storage.Persistable;
import org.javarosa.core.util.externalizable.PrototypeFactory;
import org.junit.Assert;
import org.robolectric.Robolectric;
import org.robolectric.TestLifecycleApplication;
import org.robolectric.android.controller.ServiceController;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;

import static junit.framework.Assert.fail;

import static org.mockito.Mockito.mock;
import static org.robolectric.shadows.ShadowEnvironment.setExternalStorageState;

/**
 * @author Phillip Mates (pmates@dimagi.com).
 */
public class CommCareTestApplication extends CommCareApplication implements TestLifecycleApplication {
    private static final String TAG = CommCareTestApplication.class.getSimpleName();
    private static final long PENDING_RETRIEVAL_TIMEOUT_MS = 1000;
    private static PrototypeFactory testPrototypeFactory;
    private static final ArrayList<String> factoryClassNames = new ArrayList<>();
    private final FirebaseAnalytics analytics = mock(FirebaseAnalytics.class);
    private String cachedUserPassword;

    private final ArrayList<Throwable> asyncExceptions = new ArrayList<>();

    @Override
    public void onCreate() {
        // set if before calling super to initialte the dataChangeLogger correctly
        setExternalStorageState(Environment.MEDIA_MOUNTED);

        // initialize work manager before super.onCreate() to avoid IllegalStateException when WorkManager is used in onCreate() of CommCareApplication
        initWorkManager();

        primePlayServicesManifestCache();

        super.onCreate();

        // allow "jr://resource" references
        ReferenceManager.instance().addReferenceFactory(new ResourceReferenceFactory());
        Thread.setDefaultUncaughtExceptionHandler((thread, ex) -> {
            asyncExceptions.add(ex);
            Assert.fail(ex.getMessage());
        });
    }

    /**
     * Play Services reads the manifest's gms version once per JVM and keeps it, even when that
     * read fails. Reading it here, against this live application, stops a later background call
     * holding a finished test's stale context from caching 0 for every test after it.
     */
    private void primePlayServicesManifestCache() {
        GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(this);
    }

    /**
     * The real instance starts Firebase's Measurement Worker, which can deadlock with the main
     * thread in tests using LooperMode.LEGACY and hang the run.
     */
    @Override
    public FirebaseAnalytics getAnalyticsInstance() {
        return analytics;
    }

    protected void attachISRGCert() {
        //overrule this custom loader due to issues with bootstrapping the library
    }

    @Override
    protected void turnOnStrictMode() {
        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                .detectLeakedSqlLiteObjects()
                .detectLeakedClosableObjects()
                .penaltyLog()
                .build());
    }


    public void initWorkManager() {
        Context context = ApplicationProvider.getApplicationContext();
        try {
            // first try to get instance to see if it's already initialised
            WorkManager.getInstance(context);
        } catch (IllegalStateException e) {
            Configuration config = new Configuration.Builder()
                    .setMinimumLoggingLevel(Log.DEBUG)
                    .setExecutor(new SynchronousExecutor())
                    .build();
            WorkManagerTestInitHelper.initializeTestWorkManager(context, config);
        }
    }

    @Override
    public <T extends Persistable> HybridFileBackedSqlStorage<T> getFileBackedAppStorage(String name, Class<T> c) {
        return getCurrentApp().getFileBackedStorage(name, c);
    }

    @Override
    public <T extends Persistable> HybridFileBackedSqlStorage<T> getFileBackedUserStorage(String storage, Class<T> c) {
        return new HybridFileBackedSqlStorageMock<>(storage, c, buildUserDbHandle(), getUserKeyRecordId());
    }

    @Override
    public CommCareApp getCurrentApp() {
        CommCareApp superApp = super.getCurrentApp();
        if (superApp == null) {
            return null;
        } else {
            return new CommCareTestApp(superApp);
        }
    }

    @Override
    public PrototypeFactory getPrototypeFactory(Context c) {
        TestUtils.disableSqlOptimizations();

        if (testPrototypeFactory != null) {
            return testPrototypeFactory;
        }

        // Sort of hack-y way to get the classfile dirs
        initFactoryClassList();

        try {
            testPrototypeFactory = new AndroidPrototypeFactory(new HashSet<>(factoryClassNames));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        return testPrototypeFactory;
    }

    /**
     * Get externalizable classes from *.class files in build dirs. Used to
     * build PrototypeFactory that mirrors a prod environment
     */
    private static void initFactoryClassList() {
        if (factoryClassNames.isEmpty()) {
            String[] baseODK = new String[]{BuildConfig.BUILD_DIR
                    + "/intermediates/javac/commcareDebug/compileCommcareDebugJavaWithJavac/classes/"
                    , BuildConfig.BUILD_DIR + "/intermediates/javac/commcareDebug/classes/"
                    , BuildConfig.BUILD_DIR + "/tmp/kotlin-classes/commcareDebug/"
                    , BuildConfig.BUILD_DIR + "/intermediates/built_in_kotlinc/commcareDebug/compileCommcareDebugKotlin/classes/"};
            String baseCC = BuildConfig.CORE_BUILD_DIR + "/classes/java/main/";


            for(String variant : baseODK) {
                addExternalizableClassesFromDir(variant.replace("/", File.separator), factoryClassNames);
            }
            addExternalizableClassesFromDir(baseCC.replace("/", File.separator), factoryClassNames);
        }
    }

    private static void addExternalizableClassesFromDir(String baseClassPath,
                                                        List<String> externClasses) {
        try {
            File f = new File(baseClassPath);
            ArrayList<File> files = new ArrayList<>();
            getFilesInDir(f, files);
            for (File file : files) {
                String className = file.getAbsolutePath()
                        .replace(baseClassPath, "")
                        .replace(File.separator, ".")
                        .replace(".class", "")
                        .replace(".class", "");
                AndroidPrototypeFactorySetup.loadClass(className, externClasses);
            }
        } catch (Exception e) {
            Log.w(TAG, e.getMessage());
        }
    }

    @Override
    protected void reportMessageCardSupport() {
        // No WebView to probe under Robolectric; ConnectMessageCardSupportReportTest covers the rules
    }

    @Override
    protected void loadSqliteLibs() {
        // do nothing
    }

    /**
     * @return Names of externalizable classes loaded from *.class files in the build dir
     */
    public static List<String> getTestPrototypeFactoryClasses() {
        initFactoryClassList();

        return factoryClassNames;
    }

    private static void getFilesInDir(File currentFile, ArrayList<File> acc) {
        for (File f : currentFile.listFiles()) {
            if (f.isFile()) {
                acc.add(f);
            } else {
                getFilesInDir(f, acc);
            }
        }
    }

    @Override
    public void startUserSession(byte[] symetricKey, UserKeyRecord record, boolean restoreSession) {
        // manually create/setup session service because robolectric doesn't
        // really support services
        CommCareSessionService ccService = startRoboCommCareService();
        ccService.prepareStorage(symetricKey, record);
        User user = getUserFromDb(ccService, record);
        if (user == null && cachedUserPassword != null) {
            Log.d(TAG, "No user instance found, creating one");
            user = new User(record.getUsername(), cachedUserPassword, "some_unique_id");
            CommCareApplication.instance().getRawStorage("USER", User.class, ccService.getUserDbHandle()).write(user);
        }
        if (user != null) {
            user.setCachedPwd(cachedUserPassword);
            user.setWrappedKey(ByteEncrypter.wrapByteArrayWithString(CryptUtil.generateSemiRandomKey().getEncoded(), cachedUserPassword));
        }
        ccService.startSession(user, record);
        CommCareApplication.instance().setTestingService(ccService);
    }

    private static CommCareSessionService startRoboCommCareService() {
        Intent startIntent =
                new Intent(ApplicationProvider.getApplicationContext(), CommCareSessionService.class);
        ServiceController<CommCareSessionService> serviceController =
                Robolectric.buildService(CommCareSessionService.class, startIntent);
        serviceController
                .create()
                .startCommand(0, 1);
        return serviceController.get();
    }

    private static User getUserFromDb(CommCareSessionService ccService, UserKeyRecord keyRecord) {
        for (User u : CommCareApplication.instance().getRawStorage("USER", User.class, ccService.getUserDbHandle())) {
            if (keyRecord.getUsername().equals(u.getUsername())) {
                return u;
            }
        }
        return null;
    }

    public void setCachedUserPassword(String password) {
        cachedUserPassword = password;
    }

    @Override
    public DataPullRequester getDataPullRequester() {
        return LocalReferencePullResponseFactory.INSTANCE;
    }

    @Override
    public HeartbeatRequester getHeartbeatRequester() {
        return new TestHeartbeatRequester();
    }

    @Override
    public void afterTest(Method method) {
        destroyOpenActivities();
        PushNotificationApiHelper.INSTANCE.cancelPendingRetrievals(PENDING_RETRIEVAL_TIMEOUT_MS);
        CommCareApp app = getCurrentApp();
        if(app != null) {
            app.teardownSandbox();
        }

        ConnectDatabaseHelper.teardown();
        releaseFromSingletons();

        if (!asyncExceptions.isEmpty()) {
            for (Throwable throwable : asyncExceptions) {
                throwable.printStackTrace();
                fail("Test failed due to " + asyncExceptions.size() +
                        " threads crashing off the main thread. See error log for more details");
            }
        }
    }

    /**
     * Destroys the activities a test left open, so they unregister from the process-wide
     * singletons that would otherwise keep them in the heap until the JVM exits.
     */
    private void destroyOpenActivities() {
        ActivityLifecycleMonitor monitor = ActivityLifecycleMonitorRegistry.getInstance();
        for (Stage stage : EnumSet.complementOf(EnumSet.of(Stage.DESTROYED))) {
            for (Activity activity : monitor.getActivitiesInStage(stage)) {
                try {
                    destroyActivity(activity);
                } catch (Throwable e) {
                    Log.w(TAG, "Couldn't destroy " + activity + " in stage " + stage, e);
                }
            }
        }
    }

    private static void destroyActivity(Activity activity) {
        activity.finish();
        try {
            InstrumentationRegistry.getInstrumentation().callActivityOnDestroy(activity);
        } finally {
            View decorView = activity.getWindow().getDecorView();
            if (decorView.isAttachedToWindow()) {
                activity.getWindowManager().removeViewImmediate(decorView);
            }
        }
    }

    /**
     * Drops this application from the singletons it joins at startup and never leaves.
     */
    private void releaseFromSingletons() {
        ReferenceHandler.clearInstance();
        ProcessLifecycleOwner.get().getLifecycle().removeObserver(this);
    }

    @Override
    protected void cancelWorkManagerTasks() {
        // do nothing
    }

    @Override
    public void beforeTest(Method method) {

    }

    @Override
    public void prepareTest(Object test) {

    }

    @Override
    public ModernHttpRequester buildHttpRequester(Context context, String url, Multimap<String, String> params,
                                                  HashMap headers, RequestBody requestBody, List<MultipartBody.Part> parts,
                                                  HTTPMethod method, AuthInfo authInfo, HttpResponseProcessor responseProcessor, boolean b) {
        return new ModernHttpRequesterMock(new AndroidCacheDirSetup(context),
                url,
                params,
                headers,
                requestBody,
                parts,
                null,
                method,
                responseProcessor);
    }

    @NonNull
    @Override
    public String getPhoneId() {
        return "000000000000000";
    }

    public void setSkipWorkManager() {
    }

    @Override
    public IDatabase getConnectDbOpenHelper() {
        return new UnencryptedDatabaseAdapter(new DatabaseConnectOpenHelperMock(this));
    }

    @Override
    public IDatabase getGlobalDbOpenHelper() {
        return new UnencryptedDatabaseAdapter(new DatabaseGlobalOpenHelperMock(this));
    }

    @Override
    public IDatabase getUserDbOpenHelper(String userKeyRecordId, String key) {
        return new UnencryptedDatabaseAdapter(new DatabaseUserOpenHelperMock(this, userKeyRecordId));
    }

    @Override
    public IDatabase getUserDbOpenHelperFromFile(String path, String password) {
        return new UnencryptedDatabaseAdapter(path);
    }

    @Override
    public IDatabase getAppDbOpenHelper(String appId) {
        return new UnencryptedDatabaseAdapter(new DatabaseAppOpenHelperMock(this, appId));
    }
}
