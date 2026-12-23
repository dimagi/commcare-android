package org.commcare.connect.core.ui

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import org.commcare.activities.CommCareActivity
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.DialogConnectSyncProgressBinding
import org.commcare.views.dialogs.CustomProgressDialog
import org.javarosa.core.services.locale.Localization

/**
 * Opportunity Home's sync progress dialog: a fixed title, the task's progress message with a bar
 * and percent, and a Cancel button that cancels the sync.
 */
class ConnectSyncProgressDialog : CustomProgressDialog() {
    private var cancelling = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let { cancelling = it.getBoolean(KEY_CANCELLING) }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        isCancelable = false
        val binding = DialogConnectSyncProgressBinding.inflate(LayoutInflater.from(requireContext()))
        binding.dialogTitleText.text = title
        binding.progressDialogMessage.text = if (cancelling) cancellingMessage() else message
        binding.progressBarHorizontal.max = progressBarMax
        binding.progressBarHorizontal.progress = progressBarProgress
        binding.progressBarHorizontal.visibility = if (isProgressBarVisible) View.VISIBLE else View.GONE
        bindPercent(binding.syncProgressPercent, progressBarProgress, progressBarMax, isProgressBarVisible)
        binding.syncProgressCancel.isEnabled = !cancelling
        binding.syncProgressCancel.setOnClickListener {
            (activity as? CommCareActivity<*>)?.cancelCurrentTask()
            showCancelling(binding)
        }
        return AlertDialog
            .Builder(requireContext())
            .setView(binding.root)
            .create()
            .apply {
                setCanceledOnTouchOutside(false)
                window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            }
    }

    /** The title stays the one the dialog was made with; the task's own titles don't apply. */
    override fun updateTitle(newTitle: String?) {}

    /** Once cancelling, the task's progress messages no longer apply. */
    override fun updateMessage(newMessage: String?) {
        if (!cancelling) {
            super.updateMessage(newMessage)
        }
    }

    private fun showCancelling(binding: DialogConnectSyncProgressBinding) {
        cancelling = true
        binding.progressDialogMessage.text = cancellingMessage()
        binding.syncProgressCancel.isEnabled = false
    }

    private fun cancellingMessage(): String = Localization.get("activity.task.cancelling.message")

    override fun updateProgressBar(
        progress: Int,
        max: Int,
    ) {
        super.updateProgressBar(progress, max)
        dialog?.findViewById<TextView>(R.id.sync_progress_percent)?.let {
            bindPercent(it, progress, max, true)
        }
    }

    override fun updateProgressBarVisibility(visible: Boolean) {
        super.updateProgressBarVisibility(visible)
        dialog?.findViewById<TextView>(R.id.sync_progress_percent)?.let {
            bindPercent(it, progressBarProgress, progressBarMax, visible)
        }
    }

    /** Shows a form send's progress: [message] says how many forms are sent, [percent] how far it is. */
    fun showFormProgress(
        message: String,
        percent: Int,
    ) {
        updateMessage(message)
        updateProgressBar(percent, FULL_PERCENT)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_CANCELLING, cancelling)
    }

    private fun bindPercent(
        view: TextView,
        progress: Int,
        max: Int,
        barVisible: Boolean,
    ) {
        val showPercent = barVisible && max > 0
        view.visibility = if (showPercent) View.VISIBLE else View.GONE
        if (showPercent) {
            view.text = getString(R.string.connect_sync_dialog_percent, percentOf(progress, max))
        }
    }

    companion object {
        private const val KEY_CANCELLING = "cancelling"
        private const val FULL_PERCENT = 100

        /** A dialog for the sync task [taskId]. */
        @JvmStatic
        fun newInstance(
            title: String,
            message: String,
            taskId: Int,
        ): ConnectSyncProgressDialog =
            ConnectSyncProgressDialog().apply {
                configure(title, message, taskId)
                addProgressBar()
            }

        fun percentOf(
            progress: Int,
            max: Int,
        ): Int = if (max <= 0) 0 else (progress * 100L / max).toInt().coerceIn(0, 100)
    }
}
