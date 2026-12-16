package com.codencode.myfi.feature.send.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.codencode.myfi.R;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;

import java.util.Arrays;
import java.util.List;

public class TrustedDevicesBottomSheet extends BottomSheetDialogFragment {

    public interface OnDeviceSelectedListener {
        void onDeviceSelected(@NonNull String deviceName);
    }

    private static final class TrustedDevice {
        final String name;
        final String status;
        final boolean nearby;

        TrustedDevice(String name, String status, boolean nearby) {
            this.name = name;
            this.status = status;
            this.nearby = nearby;
        }
    }

    private OnDeviceSelectedListener listener;

    public void setOnDeviceSelectedListener(@Nullable OnDeviceSelectedListener listener) {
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

        LinearLayout listContainer = view.findViewById(R.id.trusted_devices_container);
        LayoutInflater inflater = LayoutInflater.from(requireContext());

        // Placeholder paired devices until persistent pairing is wired
        List<TrustedDevice> devices = Arrays.asList(
                new TrustedDevice("Danis-PC", "Nearby · Ready to connect", true),
                new TrustedDevice("Work-Laptop", "Offline · Last seen 2h ago", false),
                new TrustedDevice("Studio-PC", "Offline · Last seen 3d ago", false)
        );

        for (TrustedDevice device : devices) {
            View itemView = inflater.inflate(R.layout.item_trusted_device, listContainer, false);
            TextView nameText = itemView.findViewById(R.id.tv_device_name);
            TextView statusText = itemView.findViewById(R.id.tv_device_status);
            View dotView = itemView.findViewById(R.id.view_device_dot);
            MaterialButton openButton = itemView.findViewById(R.id.btn_device_open_chat);

            nameText.setText(device.name);
            statusText.setText(device.status);
            dotView.setBackgroundResource(device.nearby ? R.drawable.bg_dot_green : R.drawable.bg_pill_muted);

            openButton.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onDeviceSelected(device.name);
                }
                dismiss();
            });

            listContainer.addView(itemView);
        }
    }
}
