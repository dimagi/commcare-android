package org.commcare.connect.opportunity

import androidx.annotation.StringRes

sealed class ConnectJobListItem {
    data class SectionHeader(
        @StringRes val textResID: Int,
    ) : ConnectJobListItem()

    data class JobItem(
        val jobModel: ConnectLoginJobListModel,
    ) : ConnectJobListItem()
}
