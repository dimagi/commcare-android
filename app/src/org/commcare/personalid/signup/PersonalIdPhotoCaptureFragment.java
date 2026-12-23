package org.commcare.personalid.signup;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavDirections;
import androidx.navigation.Navigation;

import org.commcare.activities.camera.MicroImageActivity;
import org.commcare.android.database.connect.models.ConnectUserRecord;
import org.commcare.connect.core.utils.ConnectConstants;
import org.commcare.dalvik.BuildConfig;
import org.commcare.dalvik.R;
import org.commcare.dalvik.databinding.ScreenPersonalidPhotoCaptureBinding;
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil;
import org.commcare.personalid.core.db.ConnectDatabaseHelper;
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil;
import org.commcare.personalid.core.model.PersonalIdSessionData;
import org.commcare.personalid.core.network.PersonalIdApiHandler;
import org.commcare.personalid.core.network.base.PersonalIdOrConnectApiErrorHandler;
import org.commcare.personalid.core.session.PersonalIdSessionManager;
import org.commcare.personalid.core.ui.PersonalIdWorkflow;
import org.commcare.personalid.core.ui.base.BasePersonalIdFragment;
import org.commcare.utils.ImageSizeTooLargeException;
import org.commcare.utils.MediaUtil;
import org.commcare.utils.QaAutomationPlaceholderPhoto;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.Date;

import static org.commcare.activities.camera.MicroImageActivity.MICRO_IMAGE_MAX_DIMENSION_PX_EXTRA;
import static org.commcare.activities.camera.MicroImageActivity.MICRO_IMAGE_MAX_SIZE_BYTES_EXTRA;

/**
 * Screen to capture user's photo as part of Connect ID Account management process
 */
public class PersonalIdPhotoCaptureFragment extends BasePersonalIdFragment {

    private static final int PHOTO_MAX_DIMENSION_PX = 160;
    private static final int PHOTO_MAX_SIZE_BYTES = 100 * 1024; // 100 KB
    private ActivityResultLauncher<Intent> takePhotoLauncher;
    private @NonNull ScreenPersonalidPhotoCaptureBinding viewBinding;
    private PersonalIdSessionData personalIdSessionData;
    private String photoAsBase64;


    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        viewBinding = ScreenPersonalidPhotoCaptureBinding.inflate(inflater, container, false);
        personalIdSessionData = new ViewModelProvider(requireActivity()).get(
                PersonalIdSessionDataViewModel.class).getPersonalIdSessionData();
        initTakePhotoLauncher();
        setUpUi();
        if (isQaAutomationBuild()) {
            applyPlaceholderPhoto();
        }
        return viewBinding.getRoot();
    }

    /**
     * Pre-loads a stand-in photo for QA build (to avoid the camera)
     */
    private void applyPlaceholderPhoto() {
        try {
            photoAsBase64 = QaAutomationPlaceholderPhoto.generateBase64(requireContext(),
                    PHOTO_MAX_DIMENSION_PX, PHOTO_MAX_SIZE_BYTES);
        } catch (IOException | ImageSizeTooLargeException e) {
            throw new RuntimeException("Failed to generate placeholder photo for QA automation", e);
        }
        displayImage(photoAsBase64);
        enableSaveButton();
    }

    @VisibleForTesting
    protected boolean isQaAutomationBuild() {
        return BuildConfig.IS_QA_AUTOMATION;
    }

    private void initTakePhotoLauncher() {
        takePhotoLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        photoAsBase64 = result.getData().getStringExtra(
                                MicroImageActivity.MICRO_IMAGE_BASE_64_RESULT_KEY);
                        displayImage(photoAsBase64);
                        enableSaveButton();
                    }
                    enableTakePhotoButton();
                }
        );
    }

    private void setUpUi() {
        setTitle(R.string.personalid_capture_photo);
        viewBinding.title.setText(getString(R.string.personalid_photo_capture_title, personalIdSessionData.getUserName()));
        viewBinding.takePhotoButton.setOnClickListener(v -> executeTakePhoto());
        viewBinding.savePhotoButton.setOnClickListener(v -> uploadImageAndCompleteProfile());
    }

    private void uploadImageAndCompleteProfile() {
        FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(this.getClass().getSimpleName(), null,
                PersonalIdWorkflow.CONFIGURATION);
        clearError();
        disableSaveButton();
        disableTakePhotoButton();
        new PersonalIdApiHandler<PersonalIdSessionData>() {
            @Override
            public void onSuccess(PersonalIdSessionData sessionData) {
                onPhotoUploadSuccess(photoAsBase64);
            }

            @Override
            public void onFailure(PersonalIdOrConnectApiErrorCodes failureCode, Throwable t) {
                onCompleteProfileFailure(failureCode, t);
            }
        }.completeProfile(requireContext(), personalIdSessionData.getUserName(),
                photoAsBase64,
                personalIdSessionData.getBackupCode(), personalIdSessionData.getToken(), personalIdSessionData);
    }

    private void onCompleteProfileFailure(PersonalIdApiHandler.PersonalIdOrConnectApiErrorCodes failureCode, Throwable t) {
        if (handleCommonSignupFailures(failureCode)) {
            return;
        }

        showError(PersonalIdOrConnectApiErrorHandler.handle(requireActivity(), failureCode, t));

        if (failureCode.shouldAllowRetry()) {
            enableTakePhotoButton();
            enableSaveButton();
        }
    }

    private void enableSaveButton() {
        viewBinding.savePhotoButton.setEnabled(true);
    }

    private void disableSaveButton() {
        viewBinding.savePhotoButton.setEnabled(false);
    }

    private void onPhotoUploadSuccess(String photoAsBase64) {
        enableTakePhotoButton();
        disableSaveButton();
        personalIdSessionData.setPhotoBase64(photoAsBase64);
        PersonalIdSessionManager.getInstance().onAccountConfigurationSuccess(personalIdSessionData);
        logAndShowAccountComplete();
    }

    private void clearError() {
        viewBinding.errorTextView.setVisibility(View.GONE);
        viewBinding.errorTextView.setText("");
    }

    private void showError(String error) {
        viewBinding.errorTextView.setText(error);
        viewBinding.errorTextView.setVisibility(View.VISIBLE);
    }

    private void displayImage(String photoAsBase64) {
        viewBinding.photoImageView.setImageBitmap(MediaUtil.decodeBase64EncodedBitmap(photoAsBase64));
    }

    private void executeTakePhoto() {
        disableTakePhotoButton();
        Intent intent = new Intent(requireContext(), MicroImageActivity.class);
        intent.putExtra(MICRO_IMAGE_MAX_DIMENSION_PX_EXTRA, PHOTO_MAX_DIMENSION_PX);
        intent.putExtra(MICRO_IMAGE_MAX_SIZE_BYTES_EXTRA, PHOTO_MAX_SIZE_BYTES);
        takePhotoLauncher.launch(intent);
    }

    private void logAndShowAccountComplete() {
        FirebaseAnalyticsUtil.reportPersonalIdAccountCreated();
        navigateToMessageDisplay(
                        getString(R.string.connect_register_success_title),
                        getString(R.string.connect_register_success_message),
                        false,
                        ConnectConstants.PERSONALID_REGISTRATION_SUCCESS,
                        R.string.connect_register_success_button);
    }

    private void disableTakePhotoButton() {
        viewBinding.takePhotoButton.setEnabled(false);
    }

    private void enableTakePhotoButton() {
        viewBinding.takePhotoButton.setEnabled(true);
    }

    @Override
    protected void navigateToMessageDisplay(@NotNull String title,
            @org.jetbrains.annotations.Nullable String message, boolean isCancellable, int phase, int buttonText) {
        NavDirections directions = PersonalIdPhotoCaptureFragmentDirections
                .actionPersonalidPhotoCaptureToPersonalidMessage(title, message, phase, getString(buttonText), null)
                .setIsCancellable(isCancellable);
        Navigation.findNavController(viewBinding.getRoot()).navigate(directions);
    }
}
