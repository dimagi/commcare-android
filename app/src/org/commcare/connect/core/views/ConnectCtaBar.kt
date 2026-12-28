package org.commcare.connect.core.views

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import org.commcare.connect.core.viewmodel.AppInstallState
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ViewConnectCtaBarBinding
import org.commcare.views.extensions.bindOptional
import org.commcare.views.extensions.themeColor
import androidx.appcompat.R as AppCompatR

/**
 * Reusable Connect bottom action bar.
 *
 * Shows a [titleText]/[subtitleText] block on the left and, on the right, either a CTA button
 * (Main state) or a circular progress ring (In-progress state) depending on [progress]. An
 * optional [infoMessage] shows a non-dismissible banner above the bar.
 *
 * While an app install runs, [showInstallProgress] takes the bar over — its own wording replaces
 * the idle content until [clearInstallProgress] or [showInstallFailure] hands the bar back. Setting
 * [titleText] or [subtitleText] meanwhile updates what the bar returns to rather than what it shows,
 * so a sync re-binding the screen mid-install cannot overwrite the install wording.
 */
class ConnectCtaBar
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : LinearLayout(context, attrs, defStyleAttr) {
        private val binding =
            ViewConnectCtaBarBinding.inflate(LayoutInflater.from(context), this)

        private var idleSubtitle: CharSequence? = null
        private var showingInstallProgress = false

        var titleText: CharSequence?
            get() = binding.ctaTitleText.text
            set(value) = binding.ctaTitleText.bindOptional(value)

        var subtitleText: CharSequence?
            get() = idleSubtitle
            set(value) {
                idleSubtitle = value
                if (!showingInstallProgress) {
                    binding.ctaSubtitleText.bindOptional(value)
                }
            }

        var buttonText: CharSequence?
            get() = binding.ctaButton.text
            set(value) {
                binding.ctaButton.text = value
            }

        var progress: Int? = null
            set(value) {
                field = value?.coerceIn(0, 100)
                updateProgressState()
            }

        var infoMessage: CharSequence?
            get() = binding.ctaInfoBanner.text
            set(value) = binding.ctaInfoBanner.bindOptional(value)

        /** Disabling the CTA mutes the title with it, so the whole bar reads as stood down. */
        var isCtaEnabled: Boolean
            get() = binding.ctaButton.isEnabled
            set(value) {
                binding.ctaButton.isEnabled = value
                binding.ctaTitleText.setTextColor(
                    context.themeColor(
                        if (value) AppCompatR.attr.colorPrimary else R.attr.connectOnSurfaceDisabled,
                    ),
                )
            }

        init {
            orientation = VERTICAL

            context.obtainStyledAttributes(attrs, R.styleable.ConnectCtaBar).apply {
                titleText = getString(R.styleable.ConnectCtaBar_titleText)
                subtitleText = getString(R.styleable.ConnectCtaBar_subtitleText)
                buttonText = getString(R.styleable.ConnectCtaBar_buttonText)
                infoMessage = getString(R.styleable.ConnectCtaBar_infoMessage)
                progress = getInt(R.styleable.ConnectCtaBar_progress, -1).takeIf { it >= 0 }
                recycle()
            }
        }

        fun setOnCtaClickListener(listener: OnClickListener?) {
            binding.ctaButton.setOnClickListener(listener)
        }

        /** Replaces the bar's subtitle and CTA with install wording and a progress ring. */
        fun showInstallProgress(
            percent: Int,
            subtitle: CharSequence,
        ) {
            binding.ctaFailureCard.visibility = GONE
            showingInstallProgress = true
            binding.ctaSubtitleText.bindOptional(subtitle)
            progress = percent
        }

        /** Hands the bar back to its idle wording and CTA. */
        fun clearInstallProgress() {
            showingInstallProgress = false
            binding.ctaSubtitleText.bindOptional(idleSubtitle)
            progress = null
        }

        /** Restores the CTA so the install can be retried, and explains why above the bar. */
        fun showInstallFailure(
            message: CharSequence,
            onDismiss: (() -> Unit)? = null,
        ) {
            clearInstallProgress()
            binding.ctaFailureCard.show(ConnectSuccessFailureCard.Mode.FAILURE, message, onDismiss)
        }

        /** Shows a sync's "up to date" banner above the bar, which hides itself after a moment. */
        fun showSyncUpToDate(message: CharSequence) {
            val card = binding.ctaFailureCard
            card.show(ConnectSuccessFailureCard.Mode.SUCCESS, message)
            card.removeCallbacks(hideSyncBanner)
            card.postDelayed(hideSyncBanner, SYNC_BANNER_MILLIS)
        }

        private val hideSyncBanner =
            Runnable {
                if (binding.ctaFailureCard.mode == ConnectSuccessFailureCard.Mode.SUCCESS) {
                    binding.ctaFailureCard.visibility = GONE
                }
            }

        fun hideInstallFailure() {
            if (binding.ctaFailureCard.mode == ConnectSuccessFailureCard.Mode.SUCCESS) {
                return
            }
            binding.ctaFailureCard.visibility = GONE
        }

        /**
         * Renders an app install in the bar the user started it from. [onFailureDismissed] lets the
         * caller forget the failure, so dismissing it is not undone by the next re-render.
         */
        fun renderAppInstallState(
            state: AppInstallState,
            isLearning: Boolean,
            onFailureDismissed: () -> Unit,
        ) {
            val downloading =
                context.getString(
                    if (isLearning) R.string.connect_downloading_learn else R.string.connect_downloading_delivery,
                )
            when (state) {
                is AppInstallState.Downloading -> {
                    showInstallProgress(state.percent, state.status ?: downloading)
                }

                // Verification and seating carry on after the download, so the bar stays busy through them.
                AppInstallState.Installed, AppInstallState.Verifying, AppInstallState.Verified -> {
                    showInstallProgress(FULL_PROGRESS, context.getString(R.string.connect_app_finishing_install))
                }

                AppInstallState.Launching -> {
                    showInstallProgress(FULL_PROGRESS, context.getString(R.string.connect_app_launching))
                }

                is AppInstallState.Failed -> {
                    showInstallFailure(state.message, onFailureDismissed)
                }

                AppInstallState.Idle -> {
                    clearInstallProgress()
                    hideInstallFailure()
                }
            }
        }

        private fun updateProgressState() {
            val value = progress
            if (value == null) {
                binding.ctaButton.visibility = VISIBLE
                binding.ctaProgressRing.visibility = GONE
            } else {
                binding.ctaButton.visibility = GONE
                binding.ctaProgressRing.visibility = VISIBLE
                binding.ctaProgressRing.setProgress(value.toFloat())
            }
        }

        companion object {
            private const val FULL_PROGRESS = 100
            private const val SYNC_BANNER_MILLIS = 4000L
        }
    }
