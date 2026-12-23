package org.commcare.fragments;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.google.zxing.BarcodeFormat;

import org.commcare.CommCareApplication;
import org.commcare.CommCareNoficationManager;
import org.commcare.activities.CommCareSetupActivity;
import org.commcare.dalvik.R;
import org.commcare.personalid.core.session.PersonalIdSessionManager;
import org.commcare.utils.StringUtils;
import org.commcare.views.RectangleButtonWithText;
import org.commcare.views.widgets.WidgetUtils;
import org.javarosa.core.services.locale.Localization;

/**
 * Fragment for choosing app installation mode (barcode or manual install).
 *
 * @author Daniel Luna (dluna@dimagi.com)
 */
public class SelectInstallModeFragment extends Fragment {

    private TextView mErrorMessageView;
    private RectangleButtonWithText mViewErrorButton;
    private View mViewErrorContainer;
    private Button mConnectButton;
    private View mOrText;

    @Override
    public void onResume() {
        super.onResume();
        if (!CommCareApplication.notificationManager().messagesForCommCareArePending()) {
            mViewErrorContainer.setVisibility(View.GONE);
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.select_install_mode_fragment, container, false);

        TextView setupMsg = view.findViewById(R.id.str_setup_message);
        setupMsg.setText(StringUtils.getStringRobust(requireContext(), R.string.install_get_started_title));

        TextView setupMsg2 = view.findViewById(R.id.str_setup_message_2);
        setupMsg2.setText(StringUtils.getStringRobust(requireContext(), R.string.install_get_started_message));

        mConnectButton = view.findViewById(R.id.connect_login_button);
        mOrText = view.findViewById(R.id.login_or);

        View scanBarcodeButton = view.findViewById(R.id.btn_fetch_uri);

        scanBarcodeButton.setOnClickListener(v -> {
            try {
                AppCompatActivity currentActivity = (AppCompatActivity)getActivity();
                if (currentActivity instanceof CommCareSetupActivity) {
                    ((CommCareSetupActivity)currentActivity).clearErrorMessage();
                }
                Intent intent = WidgetUtils.createScanIntent(getContext(), BarcodeFormat.QR_CODE.name());
                currentActivity.startActivityForResult(intent, CommCareSetupActivity.BARCODE_CAPTURE);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(getActivity(), "No barcode scanner installed on phone!", Toast.LENGTH_SHORT).show();
                scanBarcodeButton.setVisibility(View.GONE);
            }
        });

        View enterURLButton = view.findViewById(R.id.enter_app_location);
        enterURLButton.setOnClickListener(v -> {
            SetupEnterURLFragment enterUrl = new SetupEnterURLFragment();
            AppCompatActivity currentActivity = (AppCompatActivity)getActivity();
            if (currentActivity instanceof CommCareSetupActivity) {
                ((CommCareSetupActivity)currentActivity).setUiState(CommCareSetupActivity.UiState.IN_URL_ENTRY);
                ((CommCareSetupActivity)currentActivity).clearErrorMessage();
                ((CommCareSetupActivity)currentActivity).checkManagedConfiguration();
            }
            // if we use getChildFragmentManager, we're going to have a crash
            FragmentManager fm = getActivity().getSupportFragmentManager();
            FragmentTransaction ft = fm.beginTransaction();
            ft.remove(SelectInstallModeFragment.this);
            ft.replace(SelectInstallModeFragment.this.getId(), enterUrl);
            ft.commit();
        });

        mErrorMessageView = view.findViewById(R.id.install_error_text);

        mViewErrorContainer = view.findViewById(R.id.btn_view_errors_container);

        mViewErrorButton = view.findViewById(R.id.btn_view_errors);

        mViewErrorButton.setText(Localization.get("error.button.text"));

        mViewErrorButton.setOnClickListener(view1 -> CommCareNoficationManager.performIntentCalloutToNotificationsView((AppCompatActivity)getActivity()));
        showOrHideErrorMessage();

        InputMethodManager inputManager = (InputMethodManager)getActivity().getSystemService(Context.INPUT_METHOD_SERVICE);
        inputManager.hideSoftInputFromWindow(view.getWindowToken(), 0);

        return view;
    }

    public void showOrHideErrorMessage() {
        AppCompatActivity currentActivity = (AppCompatActivity)getActivity();
        if (currentActivity instanceof CommCareSetupActivity) {
            String msg = ((CommCareSetupActivity)currentActivity).getErrorMessageToDisplay();
            if (msg != null && !"".equals(msg)) {
                mErrorMessageView.setText(msg);
                mErrorMessageView.setVisibility(View.VISIBLE);
                if (((CommCareSetupActivity)this.getActivity()).shouldShowNotificationErrorButton()
                        && CommCareApplication.notificationManager().messagesForCommCareArePending()) {
                    mViewErrorContainer.setVisibility(View.VISIBLE);
                }
            } else {
                mErrorMessageView.setVisibility(View.GONE);
                mViewErrorContainer.setVisibility(View.GONE);
            }
        }
    }

    /**
     * Updates the visibility and click listener of the Connect button and related UI elements.
     *
     * @param connectEnabled Whether the connect feature should be enabled
     * @param listener       Click listener to be set when the button is enabled
     */
    public void updateConnectButton(boolean connectEnabled, View.OnClickListener listener) {
        if (mConnectButton != null) {
            boolean enabled = connectEnabled && PersonalIdSessionManager.getInstance().isloggedIn();
            if (enabled && listener != null) {
                mConnectButton.setOnClickListener(listener);
            }

            mConnectButton.setVisibility(enabled ? View.VISIBLE : View.GONE);
            mOrText.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
    }
}
