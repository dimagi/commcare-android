package org.commcare.connect.learn

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.view.updatePadding
import org.commcare.AppUtils
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.connect.core.utils.ConnectMoneyUtils
import org.commcare.connect.core.viewmodel.AppInstallState
import org.commcare.connect.core.views.ConnectCtaBar
import org.commcare.connect.core.views.ConnectSuccessFailureCard
import org.commcare.connect.core.views.bindCertificate
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ViewConnectLearnCompleteBinding
import org.commcare.personalid.core.utils.ConnectDateUtils
import java.text.DateFormat
import java.util.Date

/**
 * Full-screen Connect view for an opportunity whose learning and assessment are both complete.
 *
 * Shows a Learn summary with a collapsible certificate, the delivery figures for the opportunity,
 * and a [ConnectCtaBar] pinned below the scrolling content. Call [bind] to populate it; the
 * certificate's expanded state is managed internally and starts expanded.
 *
 * Claiming is driven by the caller: toggle [isCtaEnabled] while a claim is in flight, and report the
 * outcome through [showClaimFailure] / [hideClaimFailure] — the failure message is supplied by the
 * caller rather than derived here.
 */
class ConnectLearnCompleteView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : LinearLayout(context, attrs, defStyleAttr) {
        private val binding =
            ViewConnectLearnCompleteBinding.inflate(LayoutInflater.from(context), this)

        private val certificateBottomPadding = binding.certificateContainer.paddingBottom

        var isCtaEnabled: Boolean
            get() = binding.learnCompleteCtaBar.isCtaEnabled
            set(value) {
                binding.learnCompleteCtaBar.isCtaEnabled = value
            }

        init {
            orientation = VERTICAL
            binding.certificateHeader.setOnClickListener { toggleCertificate() }
        }

        fun renderAppInstallState(
            state: AppInstallState,
            isLearning: Boolean,
            onFailureDismissed: () -> Unit,
        ) = binding.learnCompleteCtaBar.renderAppInstallState(state, isLearning, onFailureDismissed)

        fun showSyncUpToDate(message: String) = binding.learnCompleteCtaBar.showSyncUpToDate(message)

        fun showClaimFailure(message: String) {
            binding.learnCompleteFailureCard.show(ConnectSuccessFailureCard.Mode.FAILURE, message)
        }

        fun hideClaimFailure() {
            binding.learnCompleteFailureCard.visibility = GONE
        }

        fun bind(
            job: ConnectJobRecord,
            learnCompletionDate: Date,
            learnerName: String,
            onCtaClick: OnClickListener,
        ) {
            binding.learnCompleteCompletedOn.text = learnCompletionDateText(learnCompletionDate)
            binding.certificate.bindCertificate(job, learnerName, learnCompletionDate)
            bindDeliveryCards(job)
            bindCtaBar(job, onCtaClick)
        }

        private fun learnCompletionDateText(learnCompletionDate: Date): CharSequence {
            val date = ConnectDateUtils.formatDate(learnCompletionDate, DateFormat.SHORT)
            return context.getString(R.string.connect_learn_completed, date)
        }

        private fun bindDeliveryCards(job: ConnectJobRecord) {
            binding.cardTotalVisits.valueText = job.maxPossibleVisits.toString()
            binding.cardTotalVisits.subtitleText =
                if (job.hasDailyLimit()) context.getString(R.string.connect_opportunity_visits_per_day, job.maxDailyVisits) else null

            binding.cardDaysToComplete.valueText = job.daysRemaining.toString()

            binding.cardMaxEarnings.valueText =
                ConnectMoneyUtils.moneyStringWithSymbol(job.currency, job.totalBudget)
            binding.cardMaxEarnings.subtitleText =
                resources.getQuantityString(
                    R.plurals.connect_opportunity_payment_units,
                    job.paymentUnits.size,
                    job.paymentUnits.size,
                )
        }

        private fun bindCtaBar(
            job: ConnectJobRecord,
            onCtaClick: OnClickListener,
        ) {
            val deliveryAppInstalled = AppUtils.isAppInstalled(job.deliveryAppInfo.appId)

            binding.learnCompleteCtaBar.apply {
                if (deliveryAppInstalled) {
                    buttonText = context.getString(R.string.connect_delivery_go)
                    subtitleText = null
                } else {
                    buttonText = context.getString(R.string.connect_opportunity_footer_download_app)
                    subtitleText = context.getString(R.string.connect_download_delivery)
                }
                infoMessage =
                    if (job.isFinished) context.getString(R.string.connect_learn_warning_ended) else null
                isCtaEnabled = true
                setOnCtaClickListener(onCtaClick)
            }
        }

        private fun toggleCertificate() {
            val expand = binding.certificate.root.visibility != VISIBLE

            if (expand) {
                binding.certificate.root.visibility = VISIBLE
                binding.certificateHeaderLabel.setText(R.string.connect_learn_certificate)
                binding.certificateChevron.rotation = EXPANDED_CHEVRON_ROTATION
                binding.certificateContainer.updatePadding(bottom = certificateBottomPadding)
            } else {
                binding.certificate.root.visibility = GONE
                binding.certificateHeaderLabel.setText(R.string.connect_learn_view_certificate)
                binding.certificateChevron.rotation = 0f
                binding.certificateContainer.updatePadding(bottom = 0)
            }
        }

        companion object {
            private const val EXPANDED_CHEVRON_ROTATION = 180f
        }
    }
