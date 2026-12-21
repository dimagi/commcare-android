package org.commcare.views.widgets;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.Chronometer;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.fragment.app.DialogFragment;

import org.commcare.CommCareApplication;
import org.commcare.CommCareNoficationManager;
import org.commcare.activities.DispatchActivity;
import org.commcare.dalvik.R;
import org.commcare.preferences.DeveloperPreferences;
import org.commcare.util.LogTypes;
import org.commcare.utils.NotificationUtil;
import org.commcare.utils.StringUtils;
import org.javarosa.core.services.Logger;
import org.javarosa.core.services.locale.Localization;

import java.io.File;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static android.view.View.GONE;
import static android.view.View.INVISIBLE;
import static android.view.View.VISIBLE;
import static org.commcare.utils.NotificationIdentifiers.RECORDING_NOTIFICATION_ID;
import static org.commcare.views.widgets.AudioRecordingService.RECORDING_FILENAME_EXTRA_KEY;

/**
 * A popup dialog fragment that handles recording_fragment and saving of audio
 * files without external callout.
 *
 * @author Saumya Jain (sjain@dimagi.com)
 */
public class RecordingFragment extends DialogFragment {

    public static final String AUDIO_FILE_PATH_ARG_KEY = "audio_file_path";
    public static final String APPEARANCE_ATTR_ARG_KEY = "appearance_attr_key";
    public static final String RESULT_REQUEST_KEY_ARG_KEY = "result_request_key";

    /** Path the recording ended up at, absent if the dialog was dismissed without changing anything. */
    public static final String RESULT_AUDIO_FILE_PATH_KEY = "result_audio_file_path";
    private static final CharSequence LONG_APPEARANCE_VALUE = "long";
    private static final String SAVE_TEXT_KEY = "save";
    private static final String CANCEL_TEXT_KEY = "recording.cancel";
    private static final String CLEAR_TEXT_KEY = "recording.clear";

    private static final String MIMETYPE_AUDIO_AAC = "audio/mp4a-latm";

    private static final String FILE_NAME_STATE_KEY = "file-name-state-key";
    private static final String SESSION_STARTED_STATE_KEY = "session-started-state-key";
    private static final String SAVED_RECORDING_EXISTS_STATE_KEY = "saved-recording-exists-state-key";
    private static final String PAUSED_BY_USER_STATE_KEY = "paused-by-user-state-key";
    private static final String QUALITY_PROFILE_STATE_KEY = "quality-profile-state-key";

    private String fileName;
    // The quality profile fileName's extension was picked for; null when fileName wasn't named here
    private String qualityProfile;

    private ScrollView layout;
    private FrameLayout recordingContainer;
    private ImageButton toggleRecording;
    private ImageButton discardRecording;
    private TextView recordingAnimationText;
    private Button negativeActionButton;
    private LinearLayout recordingActionContainer;
    private Button positiveActionButton;
    private TextView instruction;
    private ProgressBar recordingProgress;
    private Chronometer recordingDuration;

    private boolean resultDelivered = false;
    private boolean inPausedState = false;
    private boolean pausedByUser = true;
    private boolean savedRecordingExists = false;
    /** Whether a recording session has been handed to the service, and so survives this view. */
    private boolean recordingSessionStarted = false;
    private AudioManager.AudioRecordingCallback audioRecordingCallback;
    private boolean audioRecordingServiceBounded = false;
    private AudioRecordingService audioRecordingService;
    private ServiceConnection audioRecordingServiceConnection;
    private Animation recordingAnimation;
    private int primaryColor;
    private int lightGrayColor;
    private Drawable recordingDrawable;
    private Drawable pausedDrawable;
    private Drawable progressBarDrawable;
    private Drawable progressBarPausedDrawable;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        layout = (ScrollView) inflater.inflate(R.layout.recording_fragment, container);
        prepareButtons();
        prepareText();
        initMediaResources();
        setWindowSize();

        return layout;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (savedInstanceState != null) {
            fileName = savedInstanceState.getString(FILE_NAME_STATE_KEY);
            qualityProfile = savedInstanceState.getString(QUALITY_PROFILE_STATE_KEY);
            recordingSessionStarted = savedInstanceState.getBoolean(SESSION_STARTED_STATE_KEY);
            savedRecordingExists = savedInstanceState.getBoolean(SAVED_RECORDING_EXISTS_STATE_KEY);
            pausedByUser = savedInstanceState.getBoolean(PAUSED_BY_USER_STATE_KEY, true);
        } else {
            Bundle args = getArguments();
            if (args != null) {
                fileName = args.getString(AUDIO_FILE_PATH_ARG_KEY);
            }
        }

        if (recordingSessionStarted) {
            // Recreated mid-session; the service kept recording, so rebind and restore from it rather
            // than looking at the audio file, which exists but is still being written to.
            if (rebindToRunningRecording()) {
                return;
            }
            // The service went down with the process, so there is nothing to pick up.
            recordingSessionStarted = false;
            discardUnfinalisedRecording();
        }

        if (fileName != null && new File(fileName).exists()) {
            reloadSavedRecording();
            return;
        }

        if (fileName == null) {
            initAudioFile();
        } else if (qualityProfile == null) {
            // Named by the caller, so its extension wasn't picked for any profile
            qualityProfile = DeveloperPreferences.getAudioQualityProfile();
        }
        startRecording();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(FILE_NAME_STATE_KEY, fileName);
        outState.putString(QUALITY_PROFILE_STATE_KEY, qualityProfile);
        outState.putBoolean(SESSION_STARTED_STATE_KEY, recordingSessionStarted);
        outState.putBoolean(SAVED_RECORDING_EXISTS_STATE_KEY, savedRecordingExists);
        outState.putBoolean(PAUSED_BY_USER_STATE_KEY, pausedByUser);
    }

    private void initMediaResources() {
        recordingAnimation = AnimationUtils.loadAnimation(getContext(), R.anim.blink);
        primaryColor = getContext().getColor(R.color.audio_recording_primary_color);
        lightGrayColor = getContext().getColor(R.color.grey_light);

        progressBarDrawable = getContext().getDrawable(R.drawable.progress_bar);
        progressBarPausedDrawable = getContext().getDrawable(R.drawable.progress_bar_paused);
        pausedDrawable = getContext().getDrawable(R.drawable.recording_paused);
        recordingDrawable = getContext().getDrawable(R.drawable.recording_dot);
    }

    private void initAudioFile() {
        qualityProfile = DeveloperPreferences.getAudioQualityProfile();
        String extension = new AudioRecordingHelper().getFileExtension(qualityProfile);
        fileName = CommCareApplication.instance().getAndroidFsTemp() + new Date().getTime() + extension;
    }

    private void reloadSavedRecording() {
        savedRecordingExists = true;
        negativeActionButton.setVisibility(VISIBLE);
        setActionText(negativeActionButton, CANCEL_TEXT_KEY);
        negativeActionButton.setOnClickListener(v -> dismiss());
        recordingDuration.setVisibility(GONE);
        recordingContainer.setVisibility(GONE);
        recordingActionContainer.setVisibility(VISIBLE);
        positiveActionButton.setVisibility(VISIBLE);
        setActionText(positiveActionButton, R.string.confirm_audio_file_deletion);
        positiveActionButton.setOnClickListener(v -> resetRecordingView());

        instruction.setText(Localization.get("delete.recording"));
    }

    private void setWindowSize() {
        Rect displayRectangle = new Rect();
        Window window = getActivity().getWindow();
        window.getDecorView().getWindowVisibleDisplayFrame(displayRectangle);

        int maxWidth = getResources().getDimensionPixelSize(R.dimen.audio_recording_dialog_max_width);
        layout.findViewById(R.id.recording_content)
                .setMinimumWidth((int)(Math.min(displayRectangle.width() * 0.9f, maxWidth)));
        getDialog().getWindow().requestFeature(Window.FEATURE_NO_TITLE);
    }

    private void prepareText() {
        instruction = layout.findViewById(R.id.recording_header);
        instruction.setText(Localization.get("before.recording"));
        recordingDuration = layout.findViewById(R.id.recording_time);
    }

    private void prepareButtons() {
        discardRecording = layout.findViewById(R.id.discardrecording);
        recordingContainer = layout.findViewById(R.id.recording_layout);
        discardRecording.setOnClickListener(v -> dismiss());
        toggleRecording = layout.findViewById(R.id.startrecording);
        negativeActionButton = layout.findViewById(R.id.negative_action_button);
        recordingActionContainer = layout.findViewById(R.id.recording_action_container);
        positiveActionButton = layout.findViewById(R.id.positive_action_button);
        recordingProgress = layout.findViewById(R.id.demo_mpc);
        recordingAnimationText = layout.findViewById(R.id.recording_animation_text);
    }

    private void setActionText(Button actionButton, String textKey) {
        actionButton.setText(Localization.get(textKey));
    }

    private void setActionText(Button actionButton, int stringResourceId) {
        actionButton.setText(StringUtils.getStringRobust(getContext(), stringResourceId));
    }


    //reset recording view
    private void resetRecordingView() {
        // reset the file path
        initAudioFile();
        deliverResult(fileName);
        dismiss();
    }

    private void startRecording() {
        setCancelable(false);
        recordingSessionStarted = true;

        Intent serviceIntent = new Intent(requireActivity(), AudioRecordingService.class);
        serviceIntent.putExtra(RECORDING_FILENAME_EXTRA_KEY, fileName);
        serviceIntent.putExtra(AudioRecordingService.PAUSE_SUPPORTED_EXTRA_KEY, isPauseSupported());
        serviceIntent.putExtra(AudioRecordingService.QUALITY_PROFILE_EXTRA_KEY, qualityProfile);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            requireActivity().startForegroundService(serviceIntent);
        } else {
            requireActivity().startService(serviceIntent);
        }
        bindAudioRecordingService(serviceIntent, Context.BIND_AUTO_CREATE);
    }

    private boolean bindAudioRecordingService(Intent serviceIntent, int flags) {
        boolean bound = requireActivity().bindService(serviceIntent, getAudioRecordingServiceConnection(), flags);
        audioRecordingServiceBounded = true;
        return bound;
    }

    /**
     * Attaches to a recording that is already running. Omits BIND_AUTO_CREATE so a session whose service
     * is gone reports itself as such, rather than spinning up an idle one we would misread as live.
     *
     * @return whether there was a running recording to attach to
     */
    private boolean rebindToRunningRecording() {
        Intent serviceIntent = new Intent(requireActivity(), AudioRecordingService.class);
        return bindAudioRecordingService(serviceIntent, 0);
    }

    /**
     * Drops the file left behind by a session whose service died mid-recording; the recorder never
     * finalised it, so it won't play.
     */
    private void discardUnfinalisedRecording() {
        if (savedRecordingExists || fileName == null) {
            return;
        }
        if (!new File(fileName).delete()) {
            Logger.log(LogTypes.TYPE_MEDIA_EVENT, "Failed to delete partial recording file");
        }
        fileName = null;
    }

    private ServiceConnection getAudioRecordingServiceConnection() {
        return audioRecordingServiceConnection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
                audioRecordingService = ((AudioRecordingService.AudioRecorderBinder) service).getService();

                // The service is the source of truth for the file and how far along we are, which is how
                // a view recreated mid-recording picks the session back up.
                if (audioRecordingService.getFileName() != null) {
                    fileName = audioRecordingService.getFileName();
                }
                restoreViewFromRecordingState();

                // Relay notification action presses back to the recording UI. Invoked on the
                // main thread from the service; guarded in case the dialog is no longer attached.
                audioRecordingService.setRecordingActionListener(new AudioRecordingService.RecordingActionListener() {
                    @Override
                    public void onSaveRequested() {
                        if (isAdded() && getView() != null) {
                            stopRecording(true);
                        }
                    }

                    @Override
                    public void onPauseRequested() {
                        if (isAdded() && getView() != null && !inPausedState) {
                            pauseRecording(true);
                        }
                    }

                    @Override
                    public void onResumeRequested() {
                        if (isAdded() && getView() != null && inPausedState) {
                            resumeRecording();
                        }
                    }

                    @Override
                    public void onRecordingFailed() {
                        if (isAdded()) {
                            Toast.makeText(getContext(), Localization.get("start.recording.failed"),
                                    Toast.LENGTH_SHORT).show();
                            recordingSessionStarted = false;
                            setCancelable(true);
                            dismiss();
                        }
                    }
                });

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    registerAudioRecordingConfigurationChangeCallback();
                }

                Logger.log(LogTypes.TYPE_MEDIA_EVENT, "Recording started");

                // Extend the user extension if about to expire, this is to prevent the session from expiring
                // in the middle of a recording
                CommCareApplication.instance().getSession().extendUserSessionIfNeeded();

                audioRecordingServiceBounded = true;
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                audioRecordingService = null;
                audioRecordingServiceBounded = false;
            }
        };
    }

    /**
     * Renders whichever point of the recording the service is at. Called on every bind, so it covers
     * both starting a fresh recording and picking one back up after the view was recreated.
     */
    private void restoreViewFromRecordingState() {
        switch (audioRecordingService.getState()) {
            case PAUSED:
                inPausedState = true;
                pausedRecording(pausedByUser);
                break;
            case STOPPED:
                // Nothing left to show; the dialog is already on its way out.
                break;
            default:
                // IDLE means the start command hasn't been dispatched yet, but it is on its way.
                recordingInProgress();
        }
    }

    private void recordingInProgress() {
        recordingDuration.setBase(audioRecordingService.getChronometerBase());
        recordingDuration.start();
        if (isPauseSupported()) {
            toggleRecording.setBackgroundResource(R.drawable.pause);
            toggleRecording.setOnClickListener(v -> pauseRecording(true));
        } else {
            toggleRecording.setBackgroundResource(R.drawable.record_in_progress);
            toggleRecording.setOnClickListener(v -> stopRecording(true));
        }
        instruction.setText(Localization.get("during.recording"));
        recordingProgress.setVisibility(VISIBLE);
        resumeRecordingIndicators();
        recordingActionContainer.setVisibility(GONE);

        recordingDuration.setVisibility(VISIBLE);
        negativeActionButton.setVisibility(GONE);
        discardRecording.setVisibility(INVISIBLE);
    }

    @SuppressLint("NewApi")
    private void stopRecording(boolean shouldSave) {
        Logger.log(LogTypes.TYPE_MEDIA_EVENT, "Recording stopping");
        recordingDuration.stop();
        recordingProgress.setVisibility(INVISIBLE);
        recordingActionContainer.setVisibility(VISIBLE);
        recordingAnimationText.clearAnimation();
        recordingAnimationText.setVisibility(GONE);

        // resume first just in case we were paused
        if (inPausedState) {
            audioRecordingService.resumeRecording();
            inPausedState = false;
        }

        audioRecordingService.stopRecording();
        Logger.log(LogTypes.TYPE_MEDIA_EVENT, "Recording stopped");
        if (shouldSave) {
            saveRecording();
        }
    }

    @SuppressLint("NewApi")
    private void pauseRecording(boolean pausedByUser) {
        Logger.log(LogTypes.TYPE_MEDIA_EVENT, "Recording pausing");
        inPausedState = true;
        this.pausedByUser = pausedByUser;
        audioRecordingService.pauseRecording();

        pausedRecording(pausedByUser);
        Logger.log(LogTypes.TYPE_MEDIA_EVENT, "Recording paused");
    }

    private void pausedRecording(boolean pausedByUser) {
        recordingDuration.stop();
        recordingDuration.setBase(audioRecordingService.getChronometerBase());
        recordingDuration.setVisibility(VISIBLE);
        recordingProgress.setVisibility(VISIBLE);
        pauseRecordingIndicators();

        recordingActionContainer.setVisibility(VISIBLE);
        enableSave(true);
        toggleRecording.setBackgroundResource(R.drawable.record);
        toggleRecording.setOnClickListener(v -> resumeRecording());
        instruction.setText(Localization.get(pausedByUser ? "pause.recording"
                : "pause.recording.because.no.sound.captured"));
    }

    private void pauseRecordingIndicators() {
        progressBarPausedDrawable.setBounds(0,0, recordingProgress.getWidth(), recordingProgress.getHeight());
        recordingProgress.setIndeterminateDrawable(progressBarPausedDrawable);

        recordingAnimationText.clearAnimation();
        recordingAnimationText.setText(R.string.recording_paused);
        recordingAnimationText.setTextColor(lightGrayColor);
        recordingAnimationText.setCompoundDrawablesRelativeWithIntrinsicBounds(pausedDrawable, null, null, null);
    }

    private void resumeRecordingIndicators() {
        progressBarDrawable.setBounds(0,0, recordingProgress.getWidth(), recordingProgress.getHeight());
        recordingProgress.setIndeterminateDrawable(progressBarDrawable);

        recordingAnimationText.setVisibility(VISIBLE);
        recordingAnimationText.setText(R.string.recording_in_progress);
        recordingAnimationText.setTextColor(primaryColor);
        recordingAnimationText.startAnimation(recordingAnimation);
        recordingAnimationText.setCompoundDrawablesRelativeWithIntrinsicBounds(recordingDrawable, null, null, null);
    }

    private void enableSave(boolean isPaused) {
        discardRecording.setVisibility(savedRecordingExists ? VISIBLE : INVISIBLE);
        if (!isPaused) {
            recordingAnimationText.setVisibility(GONE);
        }
        positiveActionButton.setVisibility(VISIBLE);
        setActionText(positiveActionButton, SAVE_TEXT_KEY);
        positiveActionButton.setOnClickListener(v -> saveRecording());
    }

    @SuppressLint("NewApi")
    private void resumeRecording() {
        Logger.log(LogTypes.TYPE_MEDIA_EVENT, "Recording resuming");
        inPausedState = false;

        audioRecordingService.resumeRecording();
        recordingInProgress();
        Logger.log(LogTypes.TYPE_MEDIA_EVENT, "Recording resumed");
    }

    private boolean isPauseSupported() {
        Bundle args = getArguments();
        if (args != null) {
            String appearance = args.getString(APPEARANCE_ATTR_ARG_KEY);
            return LONG_APPEARANCE_VALUE.equals(appearance)
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N;
        }
        return false;
    }

    private void saveRecording() {
        if (inPausedState) {
            stopRecording(false);
        }
        deliverResult(fileName);
        dismissAllowingStateLoss();
    }

    /**
     * Reports the outcome through the fragment result API rather than a listener the caller holds, so
     * that it still reaches a caller that was rebuilt while this dialog was open.
     */
    private void deliverResult(@Nullable String audioFile) {
        resultDelivered = true;
        Bundle args = getArguments();
        String requestKey = args == null ? null : args.getString(RESULT_REQUEST_KEY_ARG_KEY);
        if (requestKey == null) {
            return;
        }
        Bundle result = new Bundle();
        result.putString(RESULT_AUDIO_FILE_PATH_KEY, audioFile);
        getParentFragmentManager().setFragmentResult(requestKey, result);
    }

    @RequiresApi(api = Build.VERSION_CODES.N)
    private void registerAudioRecordingConfigurationChangeCallback() {
        audioRecordingCallback = new AudioManager.AudioRecordingCallback() {
            @Override
            public void onRecordingConfigChanged(List<AudioRecordingConfiguration> configs) {
                super.onRecordingConfigChanged(configs);
                if (audioRecordingService == null || !audioRecordingService.isRecorderActive()) {
                    return;
                }

                if (hasRecordingGoneSilent(configs)) {
                    if (!inPausedState) {
                        pauseRecording(false);
                        NotificationUtil.showNotification(
                                getContext(),
                                CommCareNoficationManager.NOTIFICATION_CHANNEL_USER_SESSION_ID,
                                RECORDING_NOTIFICATION_ID,
                                Localization.get("recording.paused.due.another.app.recording.title"),
                                Localization.get("recording.paused.due.another.app.recording.message"),
                                new Intent(getContext(), DispatchActivity.class)
                                        .setAction(Intent.ACTION_MAIN)
                                        .addCategory(Intent.CATEGORY_LAUNCHER));
                    }
                } else {
                    if (inPausedState) {
                        NotificationUtil.cancelNotification(getContext(), RECORDING_NOTIFICATION_ID);
                    }
                }
            }
        };
        ((AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE))
                .registerAudioRecordingCallback(audioRecordingCallback, null);
    }

    @RequiresApi(api = Build.VERSION_CODES.N)
    private void unregisterAudioRecordingConfigurationChangeCallback() {
        if (audioRecordingCallback != null) {
            ((AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE))
                    .unregisterAudioRecordingCallback(audioRecordingCallback);
            audioRecordingCallback = null;
        }
    }

    private boolean hasRecordingGoneSilent(List<AudioRecordingConfiguration> configs) {
        if (audioRecordingService == null || !audioRecordingService.isRecorderActive()) {
            return false;
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            if (audioRecordingService.getActiveRecordingConfiguration() == null) {
                return false;
            }

            Optional<AudioRecordingConfiguration> currentAudioConfig = configs.stream().filter(config ->
                    config.getClientAudioSessionId() == audioRecordingService.getActiveRecordingConfiguration()
                            .getClientAudioSessionId())
                    .findAny();
            return currentAudioConfig.isPresent() ? currentAudioConfig.get().isClientSilenced() : false;
        } else {
            // TODO: Add logic to check if the recording has gone silent for Android 9 and prior
            return false;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            unregisterAudioRecordingConfigurationChangeCallback();
        }
        // A config change, or the system reclaiming a stopped activity, rebuilds this view and the
        // recording has to outlive it. Only a dismissal or a finishing activity ends the session.
        boolean endingSession = isRemoving() || requireActivity().isFinishing();
        if (endingSession && audioRecordingService != null) {
            audioRecordingService.finishAndRelease();
        }
        unbindAudioRecordingService();
        if (endingSession) {
            requireActivity().stopService(new Intent(requireActivity(), AudioRecordingService.class));
            if (!resultDelivered) {
                // Dismissed without saving; tell the caller so it can drop the state it put up while
                // this dialog was open.
                deliverResult(null);
            }
        }
    }

    private void unbindAudioRecordingService() {
        if (audioRecordingServiceBounded) {
            if (audioRecordingService != null) {
                audioRecordingService.setRecordingActionListener(null);
            }
            requireActivity().unbindService(audioRecordingServiceConnection);
            audioRecordingServiceBounded = false;
        }
    }
}
