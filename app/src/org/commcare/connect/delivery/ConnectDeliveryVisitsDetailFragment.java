package org.commcare.connect.delivery;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.view.MenuHost;
import androidx.core.view.MenuProvider;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.common.base.Strings;

import org.commcare.activities.CommonBaseActivity;
import org.commcare.android.database.connect.models.ConnectJobDeliveryFlagRecord;
import org.commcare.android.database.connect.models.ConnectJobDeliveryRecord;
import org.commcare.android.database.connect.models.ConnectJobRecord;
import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord;
import org.commcare.connect.core.repository.ConnectRepository;
import org.commcare.connect.core.ui.base.ConnectJobFragment;
import org.commcare.connect.core.utils.ConnectConstants;
import org.commcare.dalvik.R;
import org.commcare.dalvik.databinding.FragmentConnectDeliveryVisitsDetailBinding;
import org.commcare.fragments.RefreshableFragment;
import org.commcare.personalid.core.utils.ConnectDateUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ConnectDeliveryVisitsDetailFragment extends ConnectJobFragment<FragmentConnectDeliveryVisitsDetailBinding>
        implements RefreshableFragment {
    private static final String ALL_IDENTIFIER = "all";
    private static final String APPROVED_IDENTIFIER = ConnectConstants.DELIVERY_STATUS_APPROVED;
    private static final String REJECTED_IDENTIFIER = ConnectConstants.DELIVERY_STATUS_REJECTED;
    private static final String PENDING_IDENTIFIER = ConnectConstants.DELIVERY_STATUS_PENDING;
    private static final String[] FILTERS = {
            ALL_IDENTIFIER, APPROVED_IDENTIFIER, REJECTED_IDENTIFIER, PENDING_IDENTIFIER
    };

    private String currentFilter = ALL_IDENTIFIER;
    private String unitUuid;
    private DeliveryAdapter adapter;
    private ConnectDeliveryHomeViewModel viewModel;

    public static ConnectDeliveryVisitsDetailFragment newInstance() {
        return new ConnectDeliveryVisitsDetailFragment();
    }

    @Override
    public @NotNull View onCreateView(@NotNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = super.onCreateView(inflater, container, savedInstanceState);
        if (getArguments() != null) {
            unitUuid = ConnectDeliveryVisitsDetailFragmentArgs.fromBundle(getArguments()).getUnitId();
        }
        if (unitUuid != null) {
            ((CommonBaseActivity)requireActivity()).setActionBarTitle(
                    getString(R.string.connect_visit_type_title, getUnitName()));
            setupMenuProvider();
        }
        viewModel = new ViewModelProvider(
                this,
                ViewModelProvider.AndroidViewModelFactory.getInstance(requireActivity().getApplication())
        ).get(ConnectDeliveryHomeViewModel.class);
        setupRecyclerView();
        setupFilterControls();
        observeDeliveryProgress();
        return view;
    }

    private String getUnitName() {
        for (ConnectPaymentUnitRecord unit : job.getPaymentUnits()) {
            if (unit.getUnitUUID().equals(unitUuid)) {
                return unit.getDisplayName();
            }
        }
        return "";
    }

    private void setupRecyclerView() {
        getBinding().deliveryList.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new DeliveryAdapter(getContext(), new ArrayList<>());
        getBinding().deliveryList.setAdapter(adapter);
        showFilteredDeliveries();
    }

    private void showFilteredDeliveries() {
        List<ConnectJobDeliveryRecord> filteredDeliveries = getFilteredDeliveries();
        adapter.updateDeliveries(filteredDeliveries);

        if (filteredDeliveries.isEmpty()) {
            int emptyTextResId = ALL_IDENTIFIER.equals(currentFilter)
                    ? R.string.connect_delivery_visits_empty
                    : R.string.connect_delivery_visits_filter_empty;
            getBinding().deliveryListEmpty.setText(emptyTextResId);
            getBinding().deliveryListEmpty.setVisibility(View.VISIBLE);
        } else {
            getBinding().deliveryListEmpty.setVisibility(View.GONE);
        }
    }

    private void setupFilterControls() {
        CardView[] filterCards = {
                getBinding().allFilterButton, getBinding().approvedFilterButton, getBinding().rejectedFilterButton, getBinding().pendingFilterButton
        };

        TextView[] filterLabels = {
                getBinding().allTextView, getBinding().approvedTextView, getBinding().rejectedTextView, getBinding().pendingTextView
        };

        for (int i = 0; i < filterCards.length; i++) {
            final String filter = FILTERS[i];
            filterCards[i].setOnClickListener(v -> onFilterSelected(filter, filterCards, filterLabels));
        }

        updatePendingFilterVisibility();
        for (int i = 0; i < filterCards.length; i++) {
            setFilterHighlight(filterCards[i], filterLabels[i], filterCards[i].getId() == getFilterCardId(currentFilter));
        }
    }

    private void updatePendingFilterVisibility() {
        boolean hasPending = hasPendingDeliveries();
        getBinding().pendingFilterButton.setVisibility(hasPending ? View.VISIBLE : View.GONE);
        if (!hasPending && PENDING_IDENTIFIER.equals(currentFilter)) {
            getBinding().allFilterButton.performClick();
        }
    }

    private boolean hasPendingDeliveries() {
        for (ConnectJobDeliveryRecord delivery : job.getDeliveries()) {
            if (matchesFilter(delivery, PENDING_IDENTIFIER)) {
                return true;
            }
        }
        return false;
    }

    private void onFilterSelected(String selectedFilter, CardView[] filterCards, TextView[] filterLabels) {
        currentFilter = selectedFilter;
        for (int i = 0; i < filterCards.length; i++) {
            setFilterHighlight(filterCards[i], filterLabels[i], filterCards[i].getId() == getFilterCardId(selectedFilter));
        }
        showFilteredDeliveries();
    }

    private int getFilterCardId(String filter) {
        return switch (filter) {
            case APPROVED_IDENTIFIER -> R.id.approvedFilterButton;
            case REJECTED_IDENTIFIER -> R.id.rejectedFilterButton;
            case PENDING_IDENTIFIER -> R.id.pendingFilterButton;
            default -> R.id.allFilterButton;
        };
    }

    private void setupMenuProvider() {
        MenuHost host = requireActivity();
        host.addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (item.getItemId() == R.id.action_sync) {
                    refresh(true);
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    private void observeDeliveryProgress() {
        observeDataState(
                viewModel.getDeliveryProgress(),
                this::updateData,
                this::updateData
        );
    }

    private void updateData(@NotNull ConnectJobRecord job) {
        setActiveJob(job);
        updatePendingFilterVisibility();
        showFilteredDeliveries();
    }

    @Override
    public void refresh(boolean forceRefresh) {
        viewModel.loadDeliveryProgress(job, forceRefresh);
    }

    @Override
    public String getEndpoint() {
        return ConnectRepository.SYNC_KEY_DELIVERY_PREFIX + job.getJobUUID();
    }

    private void setFilterHighlight(CardView card, TextView label, boolean selected) {
        int bgColor = ContextCompat.getColor(requireContext(), selected ?
                R.color.connect_blue_color : R.color.connect_blue_color_10);
        int textColor = ContextCompat.getColor(requireContext(), selected ?
                android.R.color.white : R.color.connect_blue_color);
        card.setCardBackgroundColor(bgColor);
        label.setTextColor(textColor);
    }

    private List<ConnectJobDeliveryRecord> getFilteredDeliveries() {
        List<ConnectJobDeliveryRecord> filteredList = new ArrayList<>();
        for (ConnectJobDeliveryRecord delivery : job.getDeliveries()) {
            if (matchesFilter(delivery, currentFilter)) {
                filteredList.add(delivery);
            }
        }
        return filteredList;
    }

    private boolean matchesFilter(ConnectJobDeliveryRecord delivery, String filter) {
        boolean matchesUnit = unitUuid == null || unitUuid.equals(delivery.getSlugUUID());
        boolean matchesStatus = filter.equals(ALL_IDENTIFIER) || delivery.getStatus().equalsIgnoreCase(filter);
        return matchesUnit && matchesStatus;
    }

    @Override
    protected @NotNull FragmentConnectDeliveryVisitsDetailBinding inflateBinding(@NotNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return FragmentConnectDeliveryVisitsDetailBinding.inflate(inflater, container, false);
    }

    private static class DeliveryAdapter extends RecyclerView.Adapter<DeliveryAdapter.VerificationViewHolder> {
        private List<ConnectJobDeliveryRecord> deliveries;
        private final Context context;

        public DeliveryAdapter(Context context, List<ConnectJobDeliveryRecord> deliveries) {
            this.context = context;
            this.deliveries = new ArrayList<>(deliveries);
        }

        @NonNull
        @Override
        public VerificationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.connect_delivery_item, parent, false);
            return new VerificationViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull VerificationViewHolder holder, int position) {
            holder.bind(context, deliveries.get(position));
        }

        @Override
        public int getItemCount() {
            return deliveries.size();
        }

        public void updateDeliveries(List<ConnectJobDeliveryRecord> updatedList) {
            deliveries = new ArrayList<>(updatedList);
            notifyDataSetChanged();
        }

        static class VerificationViewHolder extends RecyclerView.ViewHolder {
            final TextView nameText, dateText, statusText, reasonText;
            final LinearLayout statusLayout;
            final ImageView statusIcon;

            public VerificationViewHolder(@NonNull View itemView) {
                super(itemView);
                nameText = itemView.findViewById(R.id.delivery_item_name);
                dateText = itemView.findViewById(R.id.delivery_item_date);
                statusText = itemView.findViewById(R.id.delivery_item_status);
                reasonText = itemView.findViewById(R.id.delivery_item_reason);
                statusLayout = itemView.findViewById(R.id.deliveryStatus);
                statusIcon = itemView.findViewById(R.id.imgDeliveryStatus);
            }

            public void bind(Context context, ConnectJobDeliveryRecord delivery) {
                nameText.setText(delivery.getEntityName());
                dateText.setText(ConnectDateUtils.INSTANCE.paymentDateFormat(delivery.getDate()));
                statusText.setText(delivery.getStatus());
                reasonText.setText(getDisplayReason(delivery));
                updateStatusUI(context, delivery.getStatus());
            }

            private String getDisplayReason(ConnectJobDeliveryRecord delivery) {
                if (!Strings.isNullOrEmpty(delivery.getReason())) {
                    return delivery.getReason();
                }
                if (delivery.getFlags() != null) {
                    List<String> flagDescriptions = new ArrayList<>();
                    for (ConnectJobDeliveryFlagRecord flag : delivery.getFlags()) {
                        flagDescriptions.add(flag.getDescription());
                    }
                    return TextUtils.join(", ", flagDescriptions);
                }
                return "";
            }

            private void updateStatusUI(Context context, String status) {
                int bgResId, iconResId;
                switch (status.toLowerCase(Locale.ENGLISH)) {
                    case APPROVED_IDENTIFIER :
                        bgResId = R.drawable.shape_connect_delivery_approved;
                        iconResId = R.drawable.ic_connect_delivery_approved;
                        break;
                    case REJECTED_IDENTIFIER :
                        bgResId = R.drawable.shape_connect_delivery_rejected;
                        iconResId = R.drawable.ic_connect_delivery_rejected;
                        break;
                    default :
                        bgResId = R.drawable.shape_connect_delivery_pending;
                        iconResId = R.drawable.ic_connect_delivery_pending;
                }
                statusLayout.setBackgroundResource(bgResId);
                statusIcon.setImageDrawable(ContextCompat.getDrawable(context, iconResId));
            }
        }
    }
}
