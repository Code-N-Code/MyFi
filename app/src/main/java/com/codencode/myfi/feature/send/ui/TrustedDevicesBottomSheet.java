package com.codencode.myfi.feature.send.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.codencode.myfi.R;
import com.codencode.myfi.feature.discovery.data.TrustedDevice;
import com.codencode.myfi.feature.discovery.data.TrustedDevicesStore;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;

import java.util.List;

public class TrustedDevicesBottomSheet extends BottomSheetDialogFragment {

    public interface Listener {
        void onDeviceSelected(@NonNull String deviceName);

        void onDevicesChanged();
    }

    private Listener listener;
    private TrustedDevicesStore store;
    private LinearLayout listContainer;
    private TextView emptyText;

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.bottom_sheet_trusted_devices, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        store = new TrustedDevicesStore(requireContext());
        listContainer = view.findViewById(R.id.trusted_devices_container);
        emptyText = view.findViewById(R.id.tv_trusted_empty);

        renderDevices();
    }

    private void renderDevices() {
        listContainer.removeAllViews();
        List<TrustedDevice> devices = store.getDevices();

        if (devices.isEmpty()) {
            emptyText.setVisibility(View.VISIBLE);
            return;
        }

        emptyText.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        long now = System.currentTimeMillis();

        for (TrustedDevice device : devices) {
            View itemView = inflater.inflate(R.layout.item_trusted_device, listContainer, false);
            TextView nameText = itemView.findViewById(R.id.tv_device_name);
            TextView statusText = itemView.findViewById(R.id.tv_device_status);
            View dotView = itemView.findViewById(R.id.view_device_dot);
            MaterialButton openButton = itemView.findViewById(R.id.btn_device_open_chat);
            ImageButton removeButton = itemView.findViewById(R.id.btn_device_remove);

            boolean recentlySeen = (now - device.lastSeenMillis) < 5 * 60_000L;
            nameText.setText(device.name);
            statusText.setText("Last seen " + device.formatLastSeen(now));
            dotView.setBackgroundResource(recentlySeen ? R.drawable.bg_dot_green : R.drawable.bg_pill_muted);

            openButton.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onDeviceSelected(device.name);
                }
                dismiss();
            });

            removeButton.setOnClickListener(v -> {
                store.removeDevice(device.id);
                if (listener != null) {
                    listener.onDevicesChanged();
                }
                renderDevices();
            });

            listContainer.addView(itemView);
        }
    }
}
