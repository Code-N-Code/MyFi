package com.codencode.myfi.feature.settings.ui;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.format.Formatter;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.codencode.myfi.R;
import com.codencode.myfi.core.storage.MyFiPreferences;
import com.codencode.myfi.feature.discovery.util.BlePermissionHelper;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.File;

public class SettingsFragment extends Fragment {

    private MyFiPreferences preferences;

    private TextView deviceNameText;
    private TextView serverPortText;
    private TextView cacheSizeText;
    private TextView permissionBadgeText;
    private TextView appVersionText;
    private MaterialSwitch approvalSwitch;
    private MaterialSwitch autoStartSwitch;

    public SettingsFragment() {
        super(R.layout.fragment_settings);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        preferences = new MyFiPreferences(requireContext());
        bindViews(view);
        loadSettings();
        configureActions(view);
    }

    @Override
    public void onResume() {
        super.onResume();
        updatePermissionBadge();
        updateCacheSize();
    }

    private void bindViews(View view) {
        deviceNameText = view.findViewById(R.id.tv_setting_device_name);
        serverPortText = view.findViewById(R.id.tv_setting_port);
        cacheSizeText = view.findViewById(R.id.tv_setting_cache_size);
        permissionBadgeText = view.findViewById(R.id.tv_permission_badge);
        appVersionText = view.findViewById(R.id.tv_app_version);
        approvalSwitch = view.findViewById(R.id.switch_require_approval);
        autoStartSwitch = view.findViewById(R.id.switch_auto_start);
    }

    private void loadSettings() {
        deviceNameText.setText(preferences.getDeviceName());
        serverPortText.setText(String.valueOf(preferences.getServerPort()));

        boolean requireApproval = preferences.isRequireApprovalEnabled();
        boolean autoStart = preferences.isAutoStartEnabled();
        approvalSwitch.setChecked(requireApproval);
        autoStartSwitch.setChecked(autoStart);
        applySwitchTint(approvalSwitch, requireApproval);
        applySwitchTint(autoStartSwitch, autoStart);

        appVersionText.setText("v" + resolveVersionName());
        updatePermissionBadge();
        updateCacheSize();
    }

    private void configureActions(View view) {
        view.findViewById(R.id.row_device_name).setOnClickListener(v -> showEditDeviceNameDialog());
        view.findViewById(R.id.row_server_port).setOnClickListener(v -> showEditPortDialog());
        view.findViewById(R.id.row_receive_folder).setOnClickListener(v ->
                Toast.makeText(requireContext(), "Files save to Downloads/MyFi", Toast.LENGTH_SHORT).show());

        approvalSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            preferences.setRequireApprovalEnabled(isChecked);
            applySwitchTint(approvalSwitch, isChecked);
        });

        autoStartSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            preferences.setAutoStartEnabled(isChecked);
            applySwitchTint(autoStartSwitch, isChecked);
        });

        view.findViewById(R.id.btn_clear_cache).setOnClickListener(v -> clearCache());
        view.findViewById(R.id.row_nearby_permission).setOnClickListener(v -> openAppPermissionSettings());
    }

    private void applySwitchTint(MaterialSwitch materialSwitch, boolean checked) {
        int trackColor = ContextCompat.getColor(
                requireContext(),
                checked ? R.color.myfi_orange : R.color.myfi_text_muted
        );
        materialSwitch.setTrackTintList(ColorStateList.valueOf(trackColor));
    }

    private void updatePermissionBadge() {
        boolean granted = BlePermissionHelper.hasAdvertisePermission(requireContext())
                && BlePermissionHelper.hasConnectPermission(requireContext());

        if (granted) {
            permissionBadgeText.setText("Granted");
            permissionBadgeText.setBackgroundResource(R.drawable.bg_pill_green);
            permissionBadgeText.setTextColor(ContextCompat.getColor(requireContext(), R.color.myfi_green_text));
        } else {
            permissionBadgeText.setText("Missing");
            permissionBadgeText.setBackgroundResource(R.drawable.bg_pill_red);
            permissionBadgeText.setTextColor(ContextCompat.getColor(requireContext(), R.color.myfi_red));
        }
    }

    private void updateCacheSize() {
        long bytes = calculateDirSize(requireContext().getCacheDir());
        cacheSizeText.setText(Formatter.formatShortFileSize(requireContext(), bytes) + " cached");
    }

    private void clearCache() {
        deleteChildren(requireContext().getCacheDir());
        updateCacheSize();
        Toast.makeText(requireContext(), "Transfer cache cleared", Toast.LENGTH_SHORT).show();
    }

    private void openAppPermissionSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", requireContext().getPackageName(), null));
        startActivity(intent);
    }

    private void showEditDeviceNameDialog() {
        EditText input = createDialogInput(deviceNameText.getText().toString(), InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(requireContext())
                .setTitle("Device Name")
                .setMessage("Displayed to nearby MyFi Desktop devices")
                .setView(wrapDialogInput(input))
                .setPositiveButton("Save", (dialog, which) -> {
                    String updated = input.getText().toString().trim();
                    if (!updated.isEmpty()) {
                        preferences.setDeviceName(updated);
                        deviceNameText.setText(updated);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showEditPortDialog() {
        EditText input = createDialogInput(serverPortText.getText().toString(), InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(requireContext())
                .setTitle("Server Port")
                .setMessage("Choose a port between 1024 and 65535")
                .setView(wrapDialogInput(input))
                .setPositiveButton("Save", (dialog, which) -> {
                    try {
                        int port = Integer.parseInt(input.getText().toString().trim());
                        if (port >= 1024 && port <= 65535) {
                            preferences.setServerPort(port);
                            serverPortText.setText(String.valueOf(port));
                        } else {
                            Toast.makeText(requireContext(), "Port must be 1024–65535", Toast.LENGTH_SHORT).show();
                        }
                    } catch (NumberFormatException ignored) {
                        Toast.makeText(requireContext(), "Invalid port number", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private EditText createDialogInput(String initialText, int inputType) {
        EditText input = new EditText(requireContext());
        input.setInputType(inputType);
        input.setText(initialText);
        input.setSelection(initialText.length());
        return input;
    }

    private View wrapDialogInput(EditText input) {
        FrameLayout container = new FrameLayout(requireContext());
        int horizontalPadding = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(horizontalPadding, 8, horizontalPadding, 0);
        container.addView(input);
        return container;
    }

    private String resolveVersionName() {
        try {
            PackageInfo info = requireContext().getPackageManager()
                    .getPackageInfo(requireContext().getPackageName(), 0);
            return info.versionName != null ? info.versionName : "1.1.0";
        } catch (PackageManager.NameNotFoundException ignored) {
            return "1.1.0";
        }
    }

    private static long calculateDirSize(@Nullable File dir) {
        if (dir == null || !dir.exists()) {
            return 0;
        }
        File[] children = dir.listFiles();
        if (children == null) {
            return 0;
        }
        long total = 0;
        for (File child : children) {
            total += child.isDirectory() ? calculateDirSize(child) : child.length();
        }
        return total;
    }

    private static void deleteChildren(@Nullable File dir) {
        if (dir == null || !dir.exists()) {
            return;
        }
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                deleteChildren(child);
            }
            //noinspection ResultOfMethodCallIgnored
            child.delete();
        }
    }
}
