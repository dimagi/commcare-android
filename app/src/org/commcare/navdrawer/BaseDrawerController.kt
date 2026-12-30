package org.commcare.navdrawer

import android.graphics.Color
import android.view.MenuItem
import android.view.View
import androidx.annotation.DrawableRes
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.graphics.drawable.DrawerArrowDrawable
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import org.commcare.activities.CommCareActivity
import org.commcare.connect.core.navigation.ConnectNavHelper
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.dalvik.BuildConfig
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.personalid.core.utils.ConnectActivityCompleteListener
import org.commcare.personalid.messaging.PersonalIdMessagingDatabaseHelper
import org.commcare.personalid.profile.PersonalIdPhotoUpdater
import org.commcare.utils.GlobalErrorUtil
import org.commcare.utils.KeyboardHelper.hideVirtualKeyboard
import org.commcare.utils.NotificationUtil.getNotificationIcon
import org.commcare.views.dialogs.DialogCreationHelpers

class BaseDrawerController(
    private val activity: CommCareActivity<*>,
    private val binding: DrawerViewRefs,
    private val photoUpdater: PersonalIdPhotoUpdater,
    private val onItemClicked: (NavItemType) -> Unit,
) {
    private lateinit var drawerToggle: ActionBarDrawerToggle
    private lateinit var navDrawerAdapter: NavDrawerAdapter
    private var hasRefreshed = false
    private var showingError = false
    private val backArrow =
        DrawerArrowDrawable(activity).apply {
            color = Color.WHITE
            progress = 1f
        }
    var lastPhotoUploadFailed: Boolean = false

    /** Enum to represent navigation drawer menu items */
    enum class NavItemType {
        OPPORTUNITIES,
        COMMCARE_APPS,
        WORK_HISTORY,
        MESSAGING,
        PAYMENTS,
    }

    fun setupDrawer() {
        setupActionBarDrawerToggle()
        initializeAdapter()
        setupListeners()
        setupViews()
        refreshDrawerContent()

        if (showingError) {
            openDrawer()
        }
    }

    private fun setupActionBarDrawerToggle() {
        drawerToggle =
            object : ActionBarDrawerToggle(
                activity,
                binding.drawerLayout,
                binding.toolbar,
                R.string.nav_drawer_open,
                R.string.nav_drawer_close,
            ) {
                override fun onDrawerOpened(drawerView: View) {
                    super.onDrawerOpened(drawerView)
                    hideVirtualKeyboard(activity)
                    FirebaseAnalyticsUtil.reportNavDrawerOpen()
                }

                override fun onDrawerSlide(
                    drawerView: View,
                    slideOffset: Float,
                ) {
                    super.onDrawerSlide(drawerView, slideOffset)
                    if (slideOffset > 0 && !hasRefreshed) {
                        refreshDrawerContent()
                        hasRefreshed = true
                    }
                    if (slideOffset == 0f) hasRefreshed = false
                }
            }
        binding.drawerLayout.addDrawerListener(drawerToggle)
        (activity as? AppCompatActivity)?.apply {
            drawerToggle.drawerArrowDrawable.color = Color.WHITE
            // The toolbar has no up icon yet, so supply the back arrow shown when the sidebar icon is off.
            drawerToggle.setHomeAsUpIndicator(backArrow)
            drawerToggle.syncState()
        }
    }

    private fun setupViews() {
        binding.versionText.text = "v ${BuildConfig.VERSION_NAME}"
    }

    private fun initializeAdapter() {
        navDrawerAdapter =
            NavDrawerAdapter(
                activity,
                emptyList(),
                onItemClick = {
                    FirebaseAnalyticsUtil.reportNavDrawerItemSelected(it.title)
                    onItemClicked(it.type)
                },
            )
        binding.navDrawerRecycler.layoutManager = LinearLayoutManager(activity)
        binding.navDrawerRecycler.adapter = navDrawerAdapter
    }

    private fun setupListeners() {
        val loginHandler = {
            if (showingError) {
                GlobalErrorUtil.dismissGlobalErrors()
            }

            ConnectNavHelper.launchPersonalId(
                activity,
                ConnectConstants.PERSONAL_ID_SIGN_UP_LAUNCH,
            )
            closeDrawer()
        }

        binding.signInButton.setOnClickListener { loginHandler() }
        binding.reconfigureButton.setOnClickListener { loginHandler() }

        binding.aboutView.setOnClickListener {
            DialogCreationHelpers.showAboutCommCareDialog(
                activity,
            )
        }
        binding.notificationView.setOnClickListener {
            ConnectNavHelper.goToNotification(activity)
            closeDrawer()
        }
        binding.helpView.setOnClickListener { /* Future Help Action */ }
        binding.userImage.setOnClickListener {
            photoUpdater.initiatePhotoUpdate()
        }
        binding.manageProfileLink.setOnClickListener {
            ConnectNavHelper.unlockAndGoToProfile(
                activity,
                listener =
                    ConnectActivityCompleteListener { success, _ ->
                        if (success) {
                            closeDrawer()
                        }
                    },
            )
        }
    }

    fun onPhotoUpdateSuccess(photoBase64: String) {
        lastPhotoUploadFailed = false
        loadUserPhoto(photoBase64)
        binding.userImageOverlayIcon.setImageResource(R.drawable.ic_personalid_camera)
    }

    fun onPhotoUpdateFailure() {
        lastPhotoUploadFailed = true
        binding.userImageOverlayIcon.setImageResource(R.drawable.ic_personalid_warning)
    }

    fun refreshDrawerContent() {
        if (PersonalIdSessionManager.getInstance().isloggedIn()) {
            setSignedInState(true)
            binding.ivNotification.setImageResource(getNotificationIcon(activity))

            val user = ConnectUserDatabaseUtil.getUser()
            binding.userName.text = user.name
            user.photo?.let { loadUserPhoto(it) }

            val userImageOverlayIconRes =
                if (lastPhotoUploadFailed) {
                    R.drawable.ic_personalid_warning
                } else {
                    R.drawable.ic_personalid_camera
                }
            binding.userImageOverlayIcon.setImageResource(userImageOverlayIconRes)

            val hasConnectAccess = ConnectUserDatabaseUtil.hasConnectAccess()

            val items = ArrayList<NavDrawerItem>()
            if (hasConnectAccess) {
                items.add(
                    NavDrawerItem(
                        activity.getString(R.string.nav_drawer_opportunities),
                        R.drawable.connect_logo,
                        NavItemType.OPPORTUNITIES,
                    ),
                )
            }

            items.add(
                NavDrawerItem(
                    activity.getString(R.string.nav_drawer_commcare_apps),
                    R.drawable.commcare_actionbar_logo,
                    NavItemType.COMMCARE_APPS,
                ),
            )

            val unreadCount =
                if (PersonalIdMessagingDatabaseHelper.getMessagingChannels(activity).isNotEmpty()) {
                    PersonalIdMessagingDatabaseHelper.getUnviewedMessages().size
                } else {
                    0
                }
            val messageCount = if (unreadCount > 0) unreadCount else null

            items.add(
                NavDrawerItem(
                    activity.getString(R.string.connect_messaging_title),
                    R.drawable.ic_chat_bubble_outline,
                    NavItemType.MESSAGING,
                    badgeCount = messageCount,
                ),
            )

            if (shouldShowWorkHistory()) {
                items.add(
                    NavDrawerItem(
                        activity.getString(R.string.personalid_work_history),
                        R.drawable.ic_work_history,
                        NavItemType.WORK_HISTORY,
                    ),
                )
            }

            navDrawerAdapter.refreshList(items)
        } else {
            setSignedInState(false)
            configureErrorState()
        }
    }

    private fun setSignedInState(isSignedIn: Boolean) {
        binding.signoutView.visibility = if (isSignedIn) View.GONE else View.VISIBLE
        binding.navDrawerRecycler.visibility = if (isSignedIn) View.VISIBLE else View.GONE
        binding.profileCard.visibility = if (isSignedIn) View.VISIBLE else View.GONE
        binding.manageProfileLink.visibility = if (shouldShowManageProfile()) View.VISIBLE else View.GONE
        binding.notificationView.visibility =
            if (shouldShowNotifications()) View.VISIBLE else View.GONE
    }

    private fun configureErrorState() {
        val globalError = GlobalErrorUtil.checkGlobalErrors()
        showingError = globalError != null

        if (showingError) {
            binding.signedOutText.visibility = View.GONE
            binding.signInButton.visibility = View.GONE
            binding.errorContainer.visibility = View.VISIBLE
            binding.signedOutAvatar.setImageResource(R.drawable.ic_personalid_avatar_error)

            binding.errorTitle.setText(globalError.titleId)
            binding.errorMessage.setText(globalError.messageId)

            binding.dismissLink.setOnClickListener {
                GlobalErrorUtil.dismissGlobalErrors()
                refreshDrawerContent()
            }
        } else {
            binding.signedOutText.visibility = View.VISIBLE
            binding.signInButton.visibility = View.VISIBLE
            binding.errorContainer.visibility = View.GONE
            binding.signedOutAvatar.setImageResource(R.drawable.ic_personalid_avatar_placeholder)
        }
    }

    private fun shouldShowWorkHistory(): Boolean = PersonalIdSessionManager.getInstance().isloggedIn()

    private fun shouldShowNotifications(): Boolean = PersonalIdSessionManager.getInstance().isloggedIn()

    private fun shouldShowManageProfile(): Boolean = PersonalIdSessionManager.getInstance().isloggedIn()

    fun closeDrawer() {
        binding.drawerLayout.closeDrawer(GravityCompat.START)
    }

    fun openDrawer() {
        refreshDrawerContent()
        hasRefreshed = true
        binding.drawerLayout.openDrawer(GravityCompat.START)
    }

    // Screens nested inside a section show back and can't swipe the sidebar open.
    fun setTopLevel(
        isTopLevel: Boolean,
        isLocked: Boolean = false,
    ) {
        drawerToggle.isDrawerIndicatorEnabled = isTopLevel
        val lockMode =
            if (isTopLevel && !isLocked) DrawerLayout.LOCK_MODE_UNLOCKED else DrawerLayout.LOCK_MODE_LOCKED_CLOSED
        binding.drawerLayout.setDrawerLockMode(lockMode)
    }

    /** Sets the icon shown in place of the sidebar icon; null restores the back arrow. */
    fun setUpIndicator(
        @DrawableRes iconRes: Int?,
    ) {
        if (iconRes == null) {
            drawerToggle.setHomeAsUpIndicator(backArrow)
        } else {
            drawerToggle.setHomeAsUpIndicator(iconRes)
        }
    }

    fun isShowingError(): Boolean = showingError

    fun handleOptionsItem(item: MenuItem): Boolean = drawerToggle.onOptionsItemSelected(item)

    private fun loadUserPhoto(photoBase64: String) {
        Glide
            .with(binding.userImage)
            .load(photoBase64)
            .apply(
                RequestOptions()
                    .placeholder(R.drawable.nav_drawer_person_avatar)
                    .error(R.drawable.nav_drawer_person_avatar),
            ).into(binding.userImage)
    }
}
