package org.commcare.connect.delivery;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import org.commcare.android.database.connect.models.ConnectJobPaymentRecord;
import org.commcare.android.database.connect.models.ConnectJobRecord;
import org.commcare.connect.core.db.ConnectJobUtils;
import org.commcare.connect.core.network.models.ConnectPaymentConfirmationModel;
import org.commcare.connect.core.repository.ConnectRepository;
import org.commcare.connect.core.ui.base.ConnectJobFragment;
import org.commcare.connect.core.utils.ConnectMoneyUtils;
import org.commcare.dalvik.R;
import org.commcare.dalvik.databinding.DialogPaymentConfirmationBinding;
import org.commcare.dalvik.databinding.FragmentConnectDeliveryPaymentBinding;
import org.commcare.fragments.RefreshableTab;
import org.commcare.personalid.core.utils.ConnectDateUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ConnectDeliveryPaymentFragment extends ConnectJobFragment<FragmentConnectDeliveryPaymentBinding>
        implements RefreshableTab {
    private ResultsAdapter adapter;

    public static ConnectDeliveryPaymentFragment newInstance() {
        return new ConnectDeliveryPaymentFragment();
    }

    @Override
    public @NotNull View onCreateView(@NotNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        reloadActiveJob();
        setupRecyclerView();
        updateSummaryView();
        return view;
    }

    @Override
    public void updateView() {
        reloadActiveJob();
        updateSummaryView();

        if (adapter != null) {
            adapter.updateJobForAdapter(job);
        }
    }

    private void setupRecyclerView() {
        RecyclerView rvPayments = getBinding().rvPayments;
        LinearLayoutManager layoutManager = new LinearLayoutManager(getContext());
        rvPayments.setLayoutManager(layoutManager);
        adapter = new ResultsAdapter(requireContext(), job);
        rvPayments.setAdapter(adapter);
    }

    private void updateSummaryView() {
        getBinding().tilePaymentEarned.setValueText(
                ConnectMoneyUtils.moneyStringWithSymbol(job.getCurrency(), job.getPaymentAccrued())
        );
        getBinding().tilePaymentTransferred.setValueText(
                ConnectMoneyUtils.moneyStringWithSymbol(job.getCurrency(), job.getPaymentTotal())
        );
    }

    @Override
    protected @NotNull FragmentConnectDeliveryPaymentBinding inflateBinding(@NotNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return FragmentConnectDeliveryPaymentBinding.inflate(inflater, container, false);
    }

    private static class ResultsAdapter extends RecyclerView.Adapter<ResultsAdapter.PaymentViewHolder> {
        private ConnectJobRecord job;
        private final Context context;
        private final ArrayList<ConnectJobPaymentRecord> payments = new ArrayList<>();

        public ResultsAdapter(Context context, ConnectJobRecord job) {
            this.context = context;
            this.job = job;
            buildPaymentsDisplayList();
        }

        @NonNull
        @Override
        public PaymentViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.connect_payment_item, parent, false);
            return new PaymentViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull PaymentViewHolder holder, int position) {
            bindPaymentItem(holder, payments.get(position), job);
        }

        private void bindPaymentItem(PaymentViewHolder holder, ConnectJobPaymentRecord payment,
                                     ConnectJobRecord job) {
            String amount = ConnectMoneyUtils.moneyStringWithSymbol(
                    job.getCurrency(),
                    payment.getAmount()
            );
            holder.tvPaymentAmount.setText(amount);
            holder.tvPaymentDate.setText(ConnectDateUtils.INSTANCE.paymentDateFormat(payment.getDate()));
            boolean enabled = holder.updateConfirmedText(context, payment);

            if (enabled) {
                setupPaymentAction(holder, payment, amount, true,
                        R.drawable.ic_connect_payment_status_not_transferred,
                        R.string.connect_payment_confirm_transferred);
                setupPaymentAction(holder, payment, amount, false,
                        R.drawable.ic_connect_payment_status_transferred,
                        R.string.connect_payment_revoke_transferred);
            }
        }

        private void setupPaymentAction(PaymentViewHolder holder, ConnectJobPaymentRecord payment, String money,
                                        boolean isConfirmation, int iconResId, int titleResId) {
            View.OnClickListener listener = v -> showDialog(context,
                    ContextCompat.getDrawable(context, iconResId), context.getString(titleResId),
                    money, ConnectDateUtils.INSTANCE.paymentDateFormat(payment.getDate()),
                    isConfirmation,
                    result -> handleConfirmationDialogResult(holder, payment, result)
            );

            if (isConfirmation) {
                holder.btnConfirmReceived.setOnClickListener(listener);
            } else {
                holder.btnRevertPayment.setOnClickListener(listener);
            }
        }

        private void handleConfirmationDialogResult(
                PaymentViewHolder holder,
                ConnectJobPaymentRecord payment,
                boolean result
        ) {
            ConnectRepository.getInstance().updatePaymentsConfirmedForJava(
                    Collections.singletonList(
                            new ConnectPaymentConfirmationModel(payment, result)
                    ),
                    (success, error) -> {
                        holder.updateConfirmedText(context, payment);
                        rebuildPaymentsDisplayList();
                        notifyDataSetChanged();
                    }
            );
        }

        @Override
        public int getItemCount() {
            return payments.size();
        }

        public static class PaymentViewHolder extends RecyclerView.ViewHolder {
            final TextView tvPaymentAmount, tvPaymentDate, tvPaymentStatus;
            final MaterialButton btnConfirmReceived, btnRevertPayment;
            final ImageView imgPaymentStatusIcon, imgReceived;

            public PaymentViewHolder(@NonNull View itemView) {
                super(itemView);
                tvPaymentAmount = itemView.findViewById(R.id.tvPaymentAmount);
                tvPaymentDate = itemView.findViewById(R.id.tvPaymentDate);
                btnConfirmReceived = itemView.findViewById(R.id.btnConfirmReceived);
                tvPaymentStatus = itemView.findViewById(R.id.tvPaymentStatus);
                imgPaymentStatusIcon = itemView.findViewById(R.id.imgPaymentStatusIcon);
                imgReceived = itemView.findViewById(R.id.imgReceived);
                btnRevertPayment = itemView.findViewById(R.id.btnRevertPayment);
            }

            public boolean updateConfirmedText(Context context, ConnectJobPaymentRecord payment) {
                if (payment.getConfirmed()) {
                    setConfirmedState(context);
                    return payment.allowConfirmUndo();
                } else {
                    setUnconfirmedState(context);
                    return payment.allowConfirm();
                }
            }

            private void setConfirmedState(Context context) {
                imgReceived.setVisibility(View.VISIBLE);
                btnConfirmReceived.setVisibility(View.GONE);
                btnRevertPayment.setVisibility(View.VISIBLE);
                setPaymentStatus(context, R.string.connect_payment_received,
                        R.drawable.ic_connect_payment_status_transferred);
            }

            private void setUnconfirmedState(Context context) {
                imgReceived.setVisibility(View.GONE);
                btnConfirmReceived.setVisibility(View.VISIBLE);
                btnRevertPayment.setVisibility(View.GONE);
                setPaymentStatus(context, R.string.connect_payment_transferred,
                        R.drawable.ic_connect_payment_status_not_transferred);
            }

            private void setPaymentStatus(Context context, int statusTextId, int iconResId) {
                tvPaymentStatus.setText(statusTextId);
                imgPaymentStatusIcon.setImageDrawable(ContextCompat.getDrawable(context, iconResId));
            }
        }

        public void showDialog(Context context, Drawable statusIcon, String title, String amount, String date,
                               boolean paymentStatus, OnDialogResultListener dialogResultListener) {
            final Dialog dialog = new Dialog(context);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

            DialogPaymentConfirmationBinding binding = DialogPaymentConfirmationBinding.inflate(
                    LayoutInflater.from(context));
            dialog.setContentView(binding.getRoot());

            dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT);
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));

            binding.imgPaymentStatus.setImageDrawable(statusIcon);
            binding.tvPaymentConfirmationTitle.setText(title);
            binding.tvPaymentAmount.setText(amount);
            binding.tvPaymentDate.setText(date);

            binding.riYes.setOnClickListener(view -> {
                if (dialogResultListener != null) dialogResultListener.onYesClicked(paymentStatus);
                dialog.dismiss();
            });

            binding.riNo.setOnClickListener(view -> dialog.dismiss());
            dialog.show();
        }

        private void buildPaymentsDisplayList() {
            List<ConnectJobPaymentRecord> confirmedPayments = new ArrayList<>();
            List<ConnectJobPaymentRecord> unconfirmedPayments = new ArrayList<>();
            List<ConnectJobPaymentRecord> sortedPayments = ConnectJobUtils.getPaymentsSortedByDate(job);

            for (ConnectJobPaymentRecord payment : sortedPayments) {
                boolean paymentConfirmed = payment.getConfirmed();

                if (paymentConfirmed) {
                    confirmedPayments.add(payment);
                } else {
                    unconfirmedPayments.add(payment);
                }
            }

            payments.addAll(unconfirmedPayments);
            payments.addAll(confirmedPayments);
        }

        void updateJobForAdapter(ConnectJobRecord updatedJob) {
            job = updatedJob;
            rebuildPaymentsDisplayList();
            notifyDataSetChanged();
        }

        void rebuildPaymentsDisplayList() {
            payments.clear();
            buildPaymentsDisplayList();
        }
    }

    public interface OnDialogResultListener {
        void onYesClicked(boolean result);
    }
}
