package org.commcare.personalid.signup

import androidx.annotation.CallSuper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.navigation.NavController
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.commcare.android.util.runTeardownSteps
import org.commcare.dalvik.R
import org.commcare.personalid.core.auth.BiometricsHelper
import org.commcare.personalid.core.model.PersonalIdSessionData
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.utils.MockAndroidKeyStoreProvider
import org.junit.After
import org.junit.Before
import org.mockito.Mock
import org.mockito.MockedStatic
import org.mockito.Mockito
import org.mockito.MockitoAnnotations

/**
 * Base test class for PersonalIdBiometricConfigFragment tests.
 * Contains common setup and teardown logic for fragment testing.
 */
abstract class BasePersonalIdBiometricConfigFragmentTest :
    BasePersonalIdConfigurationTest<TestablePersonalIdBiometricConfigFragment>() {
    protected lateinit var mocksCloseable: AutoCloseable
    protected lateinit var biometricsHelperMock: MockedStatic<BiometricsHelper>

    @Mock
    protected lateinit var mockBiometricManager: BiometricManager

    @Mock
    protected lateinit var mockPersonalIdSessionManager: PersonalIdSessionManager

    @Before
    @CallSuper
    override fun setUp() {
        super.setUp()
        mocksCloseable = MockitoAnnotations.openMocks(this)
        MockAndroidKeyStoreProvider.registerProvider()
        mockBiometricManager()
    }

    private fun mockBiometricManager() {
        mockkObject(PersonalIdSessionManager.Companion)
        every { PersonalIdSessionManager.getInstance() } returns mockPersonalIdSessionManager
        // CALLS_REAL_METHODS so only getBiometricManager is stubbed; the fragment relies on the
        // real checkFingerprintStatus / checkPinStatus
        biometricsHelperMock = Mockito.mockStatic(BiometricsHelper::class.java, Mockito.CALLS_REAL_METHODS)
        biometricsHelperMock
            .`when`<BiometricManager> { BiometricsHelper.getBiometricManager(Mockito.any()) }
            .thenReturn(mockBiometricManager)
    }

    protected fun setUpBiometricFragment(
        requiredLock: String = PersonalIdSessionData.PIN,
        demoUser: Boolean = false,
    ) {
        val sessionData =
            PersonalIdSessionData(
                requiredLock = requiredLock,
                demoUser = demoUser,
            )
        launchFragmentForTest(sessionData, R.id.personalid_biometric_config) {
            TestablePersonalIdBiometricConfigFragment(it)
        }
    }

    @After
    @CallSuper
    override fun tearDown() {
        runTeardownSteps(
            { activityController.pause().stop().destroy() },
            { mocksCloseable.close() },
            { unmockkObject(PersonalIdSessionManager.Companion) },
            { biometricsHelperMock.close() },
            { MockAndroidKeyStoreProvider.deregisterProvider() },
            { super.tearDown() },
        )
    }
}

/**
 * Testable subclass of PersonalIdBiometricConfigFragment that allows injecting a mock BiometricManager
 * and a test NavController for navigation testing.
 */
class TestablePersonalIdBiometricConfigFragment(
    private val testNavController: NavController? = null,
) : PersonalIdBiometricConfigFragment() {
    override fun getNavController(): NavController = testNavController ?: super.getNavController()

    /**
     * Simulates a successful biometric authentication by directly triggering the authentication callback.
     */
    fun simulateSuccessfulAuthentication() {
        val result = Mockito.mock(BiometricPrompt.AuthenticationResult::class.java)
        getBiometricCallback().onAuthenticationSucceeded(result)
    }

    /**
     * Simulates a failed biometric authentication by directly triggering the authentication callback.
     */
    fun simulateFailedAuthentication() {
        getBiometricCallback().onAuthenticationFailed()
    }

    /**
     * Simulates an unrecoverable biometric prompt error by directly triggering the authentication callback.
     */
    fun simulateAuthenticationError(
        errorCode: Int,
        errorMessage: String,
    ) {
        getBiometricCallback().onAuthenticationError(errorCode, errorMessage)
    }

    private fun getBiometricCallback(): BiometricPrompt.AuthenticationCallback {
        val callbackField = PersonalIdBiometricConfigFragment::class.java.getDeclaredField("biometricCallback")
        callbackField.isAccessible = true
        return callbackField.get(this) as BiometricPrompt.AuthenticationCallback
    }
}
