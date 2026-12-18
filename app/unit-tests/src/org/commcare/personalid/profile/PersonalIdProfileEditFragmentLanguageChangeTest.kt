package org.commcare.personalId.profile

import android.widget.TextView
import androidx.navigation.fragment.NavHostFragment
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import org.commcare.CommCareTestApplication
import org.commcare.dalvik.R
import org.commcare.personalId.profile.demographic.ChwExperience
import org.commcare.personalId.profile.demographic.DateOfBirth
import org.commcare.personalId.profile.demographic.Education
import org.commcare.personalId.profile.demographic.Gender
import org.commcare.personalId.profile.demographic.TechProficiency
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.Locale

/** Edit Profile's selected values follow a device language change, as the rest of the screen does. */
@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdProfileEditFragmentLanguageChangeTest : BasePersonalIdProfileTest() {
    private val originalLocale = Locale.getDefault()
    private lateinit var fragment: PersonalIdProfileEditFragment

    @Before
    fun openEditScreenWithSavedValues() {
        user.gender = Gender.FEMALE.key
        user.education = Education.COLLEGE_DIPLOMA.key
        user.chwExperience = ChwExperience.ONE_TO_TWO_YEARS.key
        user.techProficiency = TechProficiency.COMFORTABLE.key
        user.dateOfBirth = DATE_OF_BIRTH
        onUiThread { navController.navigate(R.id.action_profile_to_profile_edit) }
        findEditFragment()
    }

    @After
    fun restoreLocale() {
        Locale.setDefault(originalLocale)
    }

    private fun findEditFragment() {
        fragment =
            navHostFragment.childFragmentManager
                .primaryNavigationFragment as PersonalIdProfileEditFragment
    }

    private fun changeDeviceLanguage(languageTag: String) {
        RuntimeEnvironment.setQualifiers("+$languageTag")
        Locale.setDefault(Locale.forLanguageTag(languageTag))
        activityController.recreate()
        ShadowLooper.idleMainLooper()
        activity = activityController.get()
        navHostFragment =
            activity.supportFragmentManager
                .findFragmentById(R.id.profile_nav_host) as NavHostFragment
        navController = navHostFragment.navController
        findEditFragment()
    }

    private fun fieldText(id: Int) =
        fragment
            .requireView()
            .findViewById<TextView>(id)
            .text
            .toString()

    private fun assertFieldsShowSavedValuesInCurrentLanguage() {
        assertEquals(activity.getString(Gender.FEMALE.labelRes), fieldText(R.id.profile_gender_dropdown))
        assertEquals(activity.getString(Education.COLLEGE_DIPLOMA.labelRes), fieldText(R.id.profile_education_dropdown))
        assertEquals(
            activity.getString(ChwExperience.ONE_TO_TWO_YEARS.labelRes),
            fieldText(R.id.profile_chw_experience_dropdown),
        )
        assertEquals(
            activity.getString(TechProficiency.COMFORTABLE.labelRes),
            fieldText(R.id.profile_tech_proficiency_dropdown),
        )
        assertEquals(DateOfBirth.formatDate(DATE_OF_BIRTH), fieldText(R.id.profile_date_of_birth_edit_text))
    }

    @Test
    fun `saved values switch to Hindi and back to English with the device language`() {
        changeDeviceLanguage("hi")
        assertEquals("कॉलेज डिप्लोमा", fieldText(R.id.profile_education_dropdown))
        assertFieldsShowSavedValuesInCurrentLanguage()

        changeDeviceLanguage("en")
        assertEquals("College Diploma", fieldText(R.id.profile_education_dropdown))
        assertEquals("1–2 years", fieldText(R.id.profile_chw_experience_dropdown))
        assertFieldsShowSavedValuesInCurrentLanguage()
    }

    @Test
    fun `an unsaved pick survives a language change, shown in the new language`() {
        val dropdown = fragment.requireView().findViewById<MaterialAutoCompleteTextView>(R.id.profile_education_dropdown)
        val mastersPosition = Education.entries.indexOf(Education.MASTERS_OR_HIGHER)
        onUiThread {
            dropdown.showDropDown()
            dropdown.listSelection = mastersPosition
            dropdown.performCompletion()
        }

        changeDeviceLanguage("hi")

        assertEquals(activity.getString(Education.MASTERS_OR_HIGHER.labelRes), fieldText(R.id.profile_education_dropdown))
    }

    private companion object {
        const val DATE_OF_BIRTH = "1994-03-21"
    }
}
