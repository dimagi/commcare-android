package org.commcare.personalid.profile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil

class PersonalIdProfileViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val _profileDisplayModel = MutableLiveData<PersonalIdProfileDisplayModel>()
    val profileDisplayModel: LiveData<PersonalIdProfileDisplayModel> = _profileDisplayModel

    fun loadProfile() {
        val user = ConnectUserDatabaseUtil.getUser()
        _profileDisplayModel.value = PersonalIdProfileDisplayModel.fromUserRecord(getApplication(), user)
    }
}
