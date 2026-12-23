package org.commcare.activities;

import android.annotation.SuppressLint;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.StringRes;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.widget.AppCompatButton;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import org.commcare.CommCareApp;
import org.commcare.CommCareApplication;
import org.commcare.adapters.HomeScreenAdapter;
import org.commcare.android.database.connect.models.ConnectAppRecord;
import org.commcare.android.database.connect.models.ConnectJobRecord;
import org.commcare.android.database.connect.models.ConnectTaskRecord;
import org.commcare.connect.core.db.ConnectJobUtils;
import org.commcare.connect.core.db.ConnectTaskUtils;
import org.commcare.connect.core.navigation.ConnectNavHelper;
import org.commcare.connect.delivery.ConnectDeliveryPaymentSummaryInfo;
import org.commcare.connect.delivery.ConnectProgressJobSummaryAdapter;
import org.commcare.dalvik.R;
import org.commcare.interfaces.CommCareActivityUIController;
import org.commcare.personalid.core.auth.UnlockPolicy;
import org.commcare.personalid.core.utils.ConnectDateUtils;
import org.commcare.preferences.DeveloperPreferences;
import org.commcare.preferences.HiddenPreferences;
import org.commcare.suite.model.Profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Vector;

import static org.commcare.android.database.connect.models.ConnectJobRecord.STATUS_DELIVERING;

/**
 * Handles UI of the normal home screen
 *
 * @author Aliza Stone (astone@dimagi.com)
 */
public class StandardHomeActivityUIController implements CommCareActivityUIController {

    private final StandardHomeActivity activity;
    private View viewJobCard;
    private CardView connectMessageCard;
    private ImageView connectMessageWarningIcon;
    private AppCompatButton acbOpenConversation;
    private ConnectProgressJobSummaryAdapter connectProgressJobSummaryAdapter;

    private HomeScreenAdapter adapter;

    public StandardHomeActivityUIController(StandardHomeActivity activity) {
        this.activity = activity;
    }

    @Override
    public void setupUI() {
        activity.setContentView(R.layout.home_screen);

        setupConnectJobTile();
        adapter = new HomeScreenAdapter(activity, getHiddenButtons(), activity.isDemoUser());
        setupGridView();
        setUpToolBar();
    }

    private void setUpToolBar() {
        androidx.appcompat.widget.Toolbar toolbar = activity.findViewById(R.id.toolbar);
        if (toolbar != null) {
            activity.setSupportActionBar(toolbar);
            ActionBar actionBar = activity.getSupportActionBar();
            if (actionBar != null) {
                actionBar.setDisplayHomeAsUpEnabled(true);
                actionBar.setTitle(CommCareActivity.getTopLevelTitleName(activity));
            }
        }
    }

    private void setupConnectJobTile() {
        viewJobCard = activity.findViewById(R.id.viewJobCard);
        connectMessageCard = activity.findViewById(R.id.cvConnectMessage);
        connectMessageWarningIcon = activity.findViewById(R.id.ivConnectMessageWarningIcon);
        acbOpenConversation = viewJobCard.findViewById(R.id.acb_open_conversation);
        connectProgressJobSummaryAdapter = new ConnectProgressJobSummaryAdapter(new ArrayList<>());
        RecyclerView recyclerView = viewJobCard.findViewById(R.id.rdDeliveryTypeList);
        recyclerView.setLayoutManager(new LinearLayoutManager(activity));
        recyclerView.setAdapter(connectProgressJobSummaryAdapter);

        ConnectJobRecord job = activity.getActiveJob();
        boolean show = job != null;

        viewJobCard.setVisibility(show ? View.VISIBLE : View.GONE);

        if (show) {
            TextView tvJobTitle = viewJobCard.findViewById(R.id.tv_job_title);
            TextView tvViewMore = viewJobCard.findViewById(R.id.tv_view_more);
            TextView tvJobDescription = viewJobCard.findViewById(R.id.tv_job_description);
            TextView connectJobEndDate = viewJobCard.findViewById(R.id.connect_job_end_date);

            tvJobTitle.setText(job.getTitle());
            tvViewMore.setVisibility(View.GONE);
            tvJobDescription.setText(job.getShortDescription());

            @StringRes int dateMessageStringRes = job.deliveryComplete()
                    ? R.string.connect_job_ended : R.string.connect_learn_complete_by;
            String formattedEndDate = ConnectDateUtils.INSTANCE.formatDate(job.getProjectEndDate());
            connectJobEndDate.setText(activity.getString(dateMessageStringRes, formattedEndDate));

            syncJobCardVisibility(job);
            updateConnectJobProgress();
        }
    }

    private void syncJobCardVisibility(ConnectJobRecord job) {
        CardView cvRelearnTasksPending = viewJobCard.findViewById(R.id.cv_relearn_tasks_pending);
        TextView tvJobTime = viewJobCard.findViewById(R.id.tv_job_time);
        TextView hoursTitle = viewJobCard.findViewById(R.id.tvDailyVisitTitle);

        String workingHours = job.getWorkingHours();
        if (ConnectTaskUtils.hasPendingTask(activity, job.getJobUUID())) {
            cvRelearnTasksPending.setVisibility(View.VISIBLE);
            tvJobTime.setVisibility(View.GONE);
            hoursTitle.setVisibility(View.GONE);
        } else if (workingHours != null) {
            tvJobTime.setText(workingHours);
            cvRelearnTasksPending.setVisibility(View.GONE);
            tvJobTime.setVisibility(View.VISIBLE);
            hoursTitle.setVisibility(View.VISIBLE);
        } else {
            cvRelearnTasksPending.setVisibility(View.GONE);
            tvJobTime.setVisibility(View.GONE);
            hoursTitle.setVisibility(View.GONE);
        }
        setOpenConversationButtonVisibility(job);
    }

    private void setOpenConversationButtonVisibility(ConnectJobRecord job) {
        ConnectTaskRecord messagingTask = ConnectTaskUtils.getValidPendingOcsTask(activity, job);
        if (messagingTask == null) {
            acbOpenConversation.setVisibility(View.GONE);
        } else {
            acbOpenConversation.setVisibility(View.VISIBLE);
            acbOpenConversation.setOnClickListener(v ->
                    ConnectNavHelper.INSTANCE.unlockAndGoToMessaging(
                            activity,
                            UnlockPolicy.SESSION_WITH_TIME_THRESHOLD,
                            messagingTask.getConnectChannelId(),
                            (success, error) -> {
                            }
                    )
            );
        }
    }

    private void updateConnectJobMessage() {
        String messageText = null;
        ConnectAppRecord record = ConnectJobUtils.getSeatedAppRecord();
        ConnectJobRecord job = activity.getActiveJob();

        if (job != null && record != null) {
            messageText = job.getCardMessageText(activity, !record.getIsLearning());
        }

        if (messageText != null) {
            @ColorRes int textColorRes;
            @ColorRes int backgroundColorRes;

            if (job.deliveryComplete()) {
                textColorRes = R.color.rich_amber_gold;
                backgroundColorRes = R.color.pale_buttery_cream;
                connectMessageWarningIcon.setVisibility(View.VISIBLE);
            } else if (job.readyToTransitionToDelivery() || ConnectTaskUtils.shouldShowTasksCompletedMessage(activity, job)) {
                textColorRes = R.color.connect_green;
                backgroundColorRes = R.color.connect_light_green;
                connectMessageWarningIcon.setVisibility(View.GONE);
            } else {
                textColorRes = R.color.connect_warning_color;
                backgroundColorRes = R.color.connect_light_orange_color;
                connectMessageWarningIcon.setVisibility(View.VISIBLE);
            }

            TextView textView = connectMessageCard.findViewById(R.id.tvConnectMessage);
            textView.setText(messageText);
            textView.setTextColor(ContextCompat.getColor(activity, textColorRes));

            connectMessageCard.setCardBackgroundColor(ContextCompat.getColor(activity, backgroundColorRes));
            connectMessageCard.setVisibility(View.VISIBLE);
        } else {
            connectMessageCard.setVisibility(View.GONE);
            connectMessageWarningIcon.setVisibility(View.GONE);
        }
    }

    @Override
    public void refreshView() {
        if (adapter != null) {
            // adapter can be null if backstack was cleared for memory reasons
            adapter.notifyDataSetChanged();
        }

        updateConnectJobProgress();
    }

    public void updateConnectJobProgress() {
        ConnectJobRecord job = activity.getActiveJob();
        if (job == null) {
            return;
        }

        syncJobCardVisibility(job);

        RecyclerView recyclerView = viewJobCard.findViewById(R.id.rdDeliveryTypeList);
        if (job.getStatus() != STATUS_DELIVERING || job.isFinished() || isSeatedAppLearnApp() ||
                ConnectTaskUtils.hasPendingTask(activity, job.getJobUUID())) {
            recyclerView.setVisibility(View.GONE);
        } else {
            recyclerView.setVisibility(View.VISIBLE);
        }

        updateConnectJobMessage();

        //Note: Only showing a single daily progress bar for now
        //Adding more entries to the list would show multiple progress bars
        //(i.e. one for each payment type)
        List<ConnectDeliveryPaymentSummaryInfo> list = new ArrayList<>();
        boolean hasDailyLimit = job.hasDailyLimit();
        list.add(new ConnectDeliveryPaymentSummaryInfo(
                activity.getString(hasDailyLimit
                        ? R.string.connect_job_tile_daily_visits
                        : R.string.connect_visits_completed_today),
                job.numberOfDeliveriesToday(),
                hasDailyLimit
                        ? job.getMaxDailyVisits()
                        : ConnectDeliveryPaymentSummaryInfo.NO_DAILY_LIMIT
        ));

        connectProgressJobSummaryAdapter.setDeliverySummaries(list);
    }

    private boolean isSeatedAppLearnApp() {
        ConnectAppRecord record = ConnectJobUtils.getSeatedAppRecord();
        return record != null && record.getIsLearning();
    }

    private Vector<String> getHiddenButtons() {
        CommCareApp ccApp = CommCareApplication.instance().getCurrentApp();
        Vector<String> hiddenButtons = new Vector<>();

        Profile p = ccApp.getCommCarePlatform().getCurrentProfile();
        if ((p != null && !p.isFeatureActive(Profile.FEATURE_REVIEW))
                || !HiddenPreferences.isSavedFormsEnabled()) {
            hiddenButtons.add("saved");
        }

        if (!HiddenPreferences.isIncompleteFormsEnabled()) {
            hiddenButtons.add("incomplete");
        }
        if (!DeveloperPreferences.isHomeReportEnabled()) {
            hiddenButtons.add("report");
        }
        if (!CommCareApplication.instance().getCurrentApp().hasVisibleTrainingContent()) {
            hiddenButtons.add("training");
        }
        if (!ConnectJobUtils.shouldShowJobStatus(activity, ccApp.getUniqueId())) {
            hiddenButtons.add("connect");
        }
        return hiddenButtons;
    }

    private void setupGridView() {
        final RecyclerView grid = activity.findViewById(R.id.home_gridview_buttons);
        grid.setHasFixedSize(false);

        StaggeredGridLayoutManager gridView =
                new StaggeredGridLayoutManager(2, StaggeredGridLayoutManager.VERTICAL);
        grid.setLayoutManager(gridView);
        grid.setItemAnimator(null);
        grid.setAdapter(adapter);

        grid.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @SuppressLint("NewApi")
            @Override
            public void onGlobalLayout() {
                grid.getViewTreeObserver().removeOnGlobalLayoutListener(this);

                grid.requestLayout();
                adapter.notifyDataSetChanged();
                activity.rebuildOptionsMenu();
            }
        });
    }

    protected void updateSyncButtonMessage(String message) {
        // Manually route message payloads since RecyclerView payloads are a pain in the ass
        adapter.setMessagePayload(adapter.getSyncButtonPosition(), message);
        adapter.notifyItemChanged(adapter.getSyncButtonPosition());
    }

    protected void clearSyncButtonMessage() {
        if (adapter != null) {
            adapter.clearMessagePayloads();
        }
    }
}
