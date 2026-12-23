package org.commcare.navdrawer

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.annotation.DrawableRes
import androidx.drawerlayout.widget.DrawerLayout
import org.commcare.activities.CommCareActivity
import org.commcare.connect.core.navigation.ConnectNavHelper.unlockAndGoToConnectJobsList
import org.commcare.connect.core.navigation.ConnectNavHelper.unlockAndGoToMessaging
import org.commcare.connect.core.navigation.ConnectNavHelper.unlockAndGoToWorkHistory
import org.commcare.dalvik.R
import org.commcare.navdrawer.BaseDrawerController.NavItemType
import org.commcare.navdrawer.NavDrawerHelper.drawerShownBefore
import org.commcare.navdrawer.NavDrawerHelper.setDrawerShown
import org.commcare.personalid.core.auth.BiometricsHelper
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.personalid.core.utils.ConnectActivityCompleteListener
import org.commcare.personalid.core.utils.PersonalIdDeviceCompatibility
import org.commcare.personalid.notifications.NotificationBroadcastHelper
import org.commcare.personalid.profile.PersonalIdPhotoUpdater
import org.commcare.utils.AppLogoutHelper
import org.javarosa.core.services.Logger

abstract class BaseDrawerActivity<T> : CommCareActivity<T>() {
    private var drawerController: BaseDrawerController? = null
    private val photoUpdater =
        PersonalIdPhotoUpdater(
            this,
            this,
            onSuccess = { photoBase64 -> drawerController!!.onPhotoUpdateSuccess(photoBase64) },
            onFailure = { _, _ -> drawerController!!.onPhotoUpdateFailure() },
        )

    override fun onContentChanged() {
        super.onContentChanged()
        checkForDrawerSetUp()
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        if (drawerController != null) {
            NotificationBroadcastHelper.registerForNotifications(this, this) {
                refreshDrawer()
            }
        }
    }

    override fun onResume() {
        super.onResume()
    }

    override fun onPause() {
        super.onPause()
    }

    fun refreshDrawer() {
        drawerController?.refreshDrawerContent()
    }

    protected open fun shouldShowDrawer(): Boolean = false

    protected open val currentDrawerSection: NavItemType? = null

    protected open val isSidebarSection: Boolean = false

    private fun checkForDrawerSetUp() {
        if (shouldShowDrawer()) {
            setupDrawerController()
        } else {
            // Without a sidebar, keep the drawer in the layout from being swiped open from the left edge.
            findViewById<DrawerLayout?>(R.id.drawer_layout)?.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED)
        }
    }

    private fun setupDrawerController() {
        val rootView = findViewById<View>(android.R.id.content)
        val drawerRefs = DrawerViewRefs(rootView)
        drawerController =
            BaseDrawerController(
                this,
                drawerRefs,
                photoUpdater,
            ) { navItemType: NavItemType ->
                handleDrawerItemClick(navItemType)
            }
        drawerController!!.setupDrawer()
    }

    protected open fun handleDrawerItemClick(itemType: NavItemType) {
        if (itemType == currentDrawerSection) {
            closeDrawer()
            return
        }

        when (itemType) {
            NavItemType.OPPORTUNITIES -> {
                navigateToConnectMenu()
            }

            NavItemType.COMMCARE_APPS -> {
                closeDrawer()
                AppLogoutHelper.promptToReturnToLogin(
                    this,
                    R.string.nav_drawer_switch_app_from_section_dialog_title,
                    R.string.nav_drawer_switch_app_from_section_dialog_message,
                )
            }

            NavItemType.PAYMENTS -> {}

            NavItemType.MESSAGING -> {
                navigateToMessaging()
            }

            NavItemType.WORK_HISTORY -> {
                navigateToWorkHistory()
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (drawerController != null && drawerController!!.handleOptionsItem(item)) {
            return true
        } else {
            return super.onOptionsItemSelected(item)
        }
    }

    protected fun navigateToConnectMenu() {
        unlockAndGoToConnectJobsList(this, listener = getDrawerNavigationListener())
    }

    protected fun navigateToMessaging() {
        unlockAndGoToMessaging(this, listener = getDrawerNavigationListener())
    }

    protected fun navigateToWorkHistory() {
        unlockAndGoToWorkHistory(this, listener = getDrawerNavigationListener())
    }

    private fun getDrawerNavigationListener() =
        ConnectActivityCompleteListener { success, _ ->
            if (success) {
                closeDrawer()
                // A section is replaced by the one just opened rather than stacked beneath it.
                if (isSidebarSection) {
                    finish()
                }
            }
        }

    protected fun closeDrawer() {
        if (drawerController == null) {
            Logger.exception(
                "There was an error closing the app's sidebar.",
                NullPointerException("The BaseDrawerController is null!"),
            )
        }

        drawerController?.closeDrawer()
    }

    fun openDrawer() {
        if (drawerController == null) {
            Logger.exception(
                "There was an error opening the app's sidebar.",
                NullPointerException("The BaseDrawerController is null!"),
            )
        }

        drawerController?.openDrawer()
    }

    protected fun shouldShowDrawerAfterCheck(requirePersonalIDLogin: Boolean): Boolean {
        if (drawerShownBefore()) {
            return true
        }

        val personalIdSessionManager = PersonalIdSessionManager.getInstance()
        val showDrawer =
            (!requirePersonalIDLogin || personalIdSessionManager.isloggedIn()) &&
                PersonalIdDeviceCompatibility.isSupported()

        if (showDrawer) {
            setDrawerShown()
        }

        return showDrawer
    }

    protected fun setDrawerTopLevel(
        isTopLevel: Boolean,
        isLocked: Boolean = false,
    ) {
        drawerController?.setTopLevel(isTopLevel, isLocked)
    }

    /** Sets the top-left nav icon shown in place of the back arrow; null restores the default. */
    fun setUpIndicator(
        @DrawableRes iconRes: Int?,
    ) {
        drawerController?.setUpIndicator(iconRes) ?: supportActionBar?.setHomeAsUpIndicator(iconRes ?: 0)
    }

    fun isShowingGlobalError(): Boolean = drawerController?.isShowingError() ?: false
}
