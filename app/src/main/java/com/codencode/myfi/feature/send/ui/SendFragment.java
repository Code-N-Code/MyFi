package com.codencode.myfi.feature.send.ui;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.text.format.Formatter;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.codencode.myfi.MainActivity;
import com.codencode.myfi.R;
import com.codencode.myfi.core.format.FileSizeFormatter;
import com.codencode.myfi.core.network.LocalAddressProvider;
import com.codencode.myfi.core.permission.PermissionRequester;
import com.codencode.myfi.core.storage.MyFiPreferences;
import com.codencode.myfi.feature.discovery.broadcast.BleDeviceBroadcaster;
import com.codencode.myfi.feature.discovery.data.TrustedDevice;
import com.codencode.myfi.feature.discovery.data.TrustedDevicesStore;
import com.codencode.myfi.feature.discovery.gatt.BleGattServerManager;
import com.codencode.myfi.feature.discovery.gatt.GattServerManager;
import com.codencode.myfi.feature.discovery.util.BlePermissionHelper;
import com.codencode.myfi.feature.history.data.TransferHistoryStore;
import com.codencode.myfi.feature.history.data.TransferRecord;
import com.codencode.myfi.feature.send.domain.ShareSession;
import com.codencode.myfi.feature.send.domain.TransferProgress;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.List;

public class SendFragment extends Fragment {
    private static final String TAG = "ShareServer";

    private SendViewModel viewModel;
    private String lastShownServerUrl;

    private LinearLayout serverStatusPill;
    private View serverStatusDot;
    private TextView serverStatusText;
    private ImageButton serverToggleButton;
    private TextView heroTitleText;
    private TextView bleDeviceLabel;
    private TextView serverIpPillText;
    private ImageView qrCodeView;
    private TextView todayStatsText;
    private TextView saveLocationText;
    private TextView activityTitleText;
    private TextView activitySubtitleText;
    private TextView activityBadgeText;
    private ProgressBar transferProgressBar;
    private TextView trustedAllBadge;
    private TextView trustedSubtitleText;
    private MaterialButton openChatButton;
    private View bluetoothOffBanner;
    private View wifiOffBanner;
    private boolean connectivityReceiverRegistered;

    private BleDeviceBroadcaster bleBroadcaster;
    private GattServerManager gattServerManager;
    private PermissionRequester permissionRequester;
    private MyFiPreferences preferences;
    private TrustedDevicesStore trustedDevicesStore;
    private TransferHistoryStore historyStore;
    private boolean serverRunning;
    private volatile String currentServerUrl;
    @Nullable
    private Bitmap currentQrBitmap;
    @Nullable
    private AlertDialog pendingApprovalDialog;

    public SendFragment() {
        super(R.layout.fragment_send);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = new MyFiPreferences(requireContext());
        trustedDevicesStore = new TrustedDevicesStore(requireContext());
        historyStore = new TransferHistoryStore(requireContext());
        bleBroadcaster = new BleDeviceBroadcaster(requireContext());
        gattServerManager = new BleGattServerManager(requireContext());
        gattServerManager.setApprovalPolicy(() -> preferences.isRequireApprovalEnabled());
        gattServerManager.setPairingRequestListener((deviceId, clientName) -> {
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> showPairingApprovalDialog(deviceId, clientName));
            }
        });
        gattServerManager.setClientConnectedListener((deviceId, deviceName) -> {
            trustedDevicesStore.saveOrUpdateDevice(deviceId, deviceName);
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    refreshTrustedDevicesCard();
                    openTransferChat(deviceName);
                });
            }
        });
        permissionRequester = new PermissionRequester(this);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(requireActivity()).get(SendViewModel.class);
        bindViews(view);
        configureActions(view);
        populateDeviceAndStorageInfo();
        refreshConnectivityBanners();
        refreshTrustedDevicesCard();
        refreshHistorySummary();
        viewModel.getUiState().observe(getViewLifecycleOwner(), this::render);
        viewModel.getHistoryUpdatedAt().observe(getViewLifecycleOwner(), ignored -> refreshHistorySummary());
        viewModel.getWebPairingRequests().observe(getViewLifecycleOwner(), this::handleWebPairingRequest);
        viewModel.onScreenStarted();
    }

    private void bindViews(View view) {
        serverStatusPill = view.findViewById(R.id.server_status_pill);
        serverStatusDot = view.findViewById(R.id.server_status_view);
        serverStatusText = view.findViewById(R.id.serverStatus);
        serverToggleButton = view.findViewById(R.id.server_on_off_button);
        heroTitleText = view.findViewById(R.id.tv_hero_title);
        bleDeviceLabel = view.findViewById(R.id.tv_ble_device_label);
        serverIpPillText = view.findViewById(R.id.tv_server_ip_pill);
        qrCodeView = view.findViewById(R.id.imgQRCode);
        todayStatsText = view.findViewById(R.id.tv_today_stats);
        saveLocationText = view.findViewById(R.id.tv_save_location);
        activityTitleText = view.findViewById(R.id.tv_activity_title);
        activitySubtitleText = view.findViewById(R.id.tv_activity_subtitle);
        activityBadgeText = view.findViewById(R.id.tv_activity_badge);
        transferProgressBar = view.findViewById(R.id.transfer_progress_bar);
        trustedAllBadge = view.findViewById(R.id.tv_trusted_all);
        trustedSubtitleText = view.findViewById(R.id.tv_trusted_subtitle);
        openChatButton = view.findViewById(R.id.btn_open_chat);
        bluetoothOffBanner = view.findViewById(R.id.banner_bluetooth_off);
        wifiOffBanner = view.findViewById(R.id.banner_wifi_off);
    }

    private void configureActions(View view) {
        serverToggleButton.setOnClickListener(ignored -> viewModel.onServerToggleClicked());

        View.OnClickListener openTrustedSheet = ignored -> showTrustedDevicesSheet();
        view.findViewById(R.id.card_trusted_devices).setOnClickListener(openTrustedSheet);
        trustedAllBadge.setOnClickListener(openTrustedSheet);

        View.OnClickListener expandQr = ignored -> showFullscreenQrDialog();
        view.findViewById(R.id.btn_expand_qr).setOnClickListener(expandQr);
        qrCodeView.setOnClickListener(expandQr);
        view.findViewById(R.id.btn_copy_link).setOnClickListener(ignored -> copyServerLink());

        View.OnClickListener openHistory = ignored -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openHistoryTab();
            }
        };
        view.findViewById(R.id.card_today_stats).setOnClickListener(openHistory);
        view.findViewById(R.id.card_recent_activity).setOnClickListener(openHistory);

        View.OnClickListener enableBluetooth = ignored -> openBluetoothEnablePrompt();
        bluetoothOffBanner.setOnClickListener(enableBluetooth);
        view.findViewById(R.id.btn_turn_on_bluetooth).setOnClickListener(enableBluetooth);

        View.OnClickListener enableWifi = ignored -> openWifiEnablePanel();
        wifiOffBanner.setOnClickListener(enableWifi);
        view.findViewById(R.id.btn_turn_on_wifi).setOnClickListener(enableWifi);
    }

    private void populateDeviceAndStorageInfo() {
        bleDeviceLabel.setText("BLE · " + preferences.getDeviceName());

        File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        String freeFormatted = getAvailableSpaceFormatted(downloadsDir);
        saveLocationText.setText(freeFormatted != null
                ? "Downloads/MyFi · " + freeFormatted
                : "Downloads/MyFi");
    }

    @Nullable
    private String getAvailableSpaceFormatted(File targetDir) {
        try {
            File path = targetDir != null && targetDir.exists() ? targetDir : requireContext().getFilesDir();
            StatFs statFs = new StatFs(path.getAbsolutePath());
            return Formatter.formatShortFileSize(requireContext(), statFs.getAvailableBytes());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private void render(SendUiState state) {
        ShareSession session = state.getShareSession();
        renderServerState(session);
        renderTransfer(state.getTransferProgress());

        currentQrBitmap = state.getQrCode();
        if (currentQrBitmap != null) {
            qrCodeView.setImageBitmap(currentQrBitmap);
        }
    }

    private void renderTransfer(@Nullable TransferProgress progress) {
        if (progress == null) {
            transferProgressBar.setVisibility(View.GONE);
            refreshHistorySummary();
            return;
        }

        transferProgressBar.setVisibility(View.VISIBLE);
        transferProgressBar.setProgress(progress.getPercentage());
        activityTitleText.setText("Transferring...");
        activitySubtitleText.setText(progress.getPercentage() + "% · " + progress.getSpeed());
        activityBadgeText.setBackgroundResource(R.drawable.bg_pill_orange);
        activityBadgeText.setTextColor(ContextCompat.getColor(requireContext(), R.color.myfi_orange));
        activityBadgeText.setText(progress.getPercentage() + "%");
    }

    private void refreshHistorySummary() {
        if (!isAdded() || historyStore == null) {
            return;
        }

        TransferHistoryStore.TodayStats stats = historyStore.getTodayStats();
        todayStatsText.setText(stats.count + " files · " + FileSizeFormatter.format(stats.totalBytes));

        TransferRecord latest = historyStore.getLatestRecord();
        if (latest == null) {
            activityTitleText.setText("Recent Activity");
            activitySubtitleText.setText("No transfers recorded yet");
            activityBadgeText.setBackgroundResource(R.drawable.bg_pill_muted);
            activityBadgeText.setTextColor(ContextCompat.getColor(requireContext(), R.color.myfi_text_secondary));
            activityBadgeText.setText("Idle");
            return;
        }

        activityTitleText.setText("Recent Activity");
        activitySubtitleText.setText(latest.formatCompactSummary());
        if (latest.direction == TransferRecord.Direction.RECEIVED) {
            activityBadgeText.setBackgroundResource(R.drawable.bg_pill_orange);
            activityBadgeText.setTextColor(ContextCompat.getColor(requireContext(), R.color.myfi_orange));
            activityBadgeText.setText("Received");
        } else {
            activityBadgeText.setBackgroundResource(R.drawable.bg_pill_green);
            activityBadgeText.setTextColor(ContextCompat.getColor(requireContext(), R.color.myfi_green_text));
            activityBadgeText.setText("Sent");
        }
    }

    private void renderServerState(ShareSession session) {
        serverRunning = session.isServerRunning();
        if (serverRunning) {
            currentServerUrl = session.getServerUrl();
            serverStatusPill.setBackgroundResource(R.drawable.bg_pill_green);
            serverStatusDot.setBackgroundResource(R.drawable.bg_dot_green);
            serverStatusText.setText("Online");
            serverStatusText.setTextColor(ContextCompat.getColor(requireContext(), R.color.myfi_green_text));
            serverToggleButton.setBackgroundResource(R.drawable.bg_power_on);
            heroTitleText.setText("Ready to Connect");
            serverIpPillText.setText(formatDisplayAddress(currentServerUrl));
            refreshConnectivityBanners();
            logServerStarted(currentServerUrl);
            if (isResumed()) {
                startBleIfPermitted();
            }
            return;
        }

        currentServerUrl = null;
        lastShownServerUrl = null;
        serverStatusPill.setBackgroundResource(R.drawable.bg_pill_red);
        serverStatusDot.setBackgroundResource(R.drawable.bg_dot_red);
        serverStatusText.setText("Offline");
        serverStatusText.setTextColor(ContextCompat.getColor(requireContext(), R.color.myfi_red));
        serverToggleButton.setBackgroundResource(R.drawable.bg_power_off);
        heroTitleText.setText("Server Paused");
        serverIpPillText.setText("Tap power to resume");
        bleDeviceLabel.setText("BLE · Paused");
        stopBle();
    }

    private String formatDisplayAddress(@Nullable String url) {
        if (url == null || url.isEmpty() || url.contains("IP Not Found")) {
            return "Wi-Fi / Hotspot off";
        }
        return url.replace("http://", "");
    }

    private void logServerStarted(@Nullable String serverUrl) {
        if (serverUrl == null || serverUrl.equals(lastShownServerUrl)) {
            return;
        }
        lastShownServerUrl = serverUrl;
        Log.d(TAG, "Server started at " + serverUrl);
    }

    private void refreshTrustedDevicesCard() {
        if (!isAdded()) {
            return;
        }
        List<TrustedDevice> devices = trustedDevicesStore.getDevices();
        if (devices.isEmpty()) {
            trustedAllBadge.setText("All (0)");
            trustedSubtitleText.setText("No paired PCs yet");
            openChatButton.setText("Pair Desktop");
            openChatButton.setOnClickListener(ignored -> showTrustedDevicesSheet());
            return;
        }

        TrustedDevice latest = devices.get(0);
        trustedAllBadge.setText("All (" + devices.size() + ") ›");
        trustedSubtitleText.setText(latest.name + " · " + latest.formatLastSeen(System.currentTimeMillis()));
        openChatButton.setText("Open Chat");
        openChatButton.setOnClickListener(ignored -> openTransferChat(latest.name));
    }

    private void showTrustedDevicesSheet() {
        TrustedDevicesBottomSheet sheet = new TrustedDevicesBottomSheet();
        sheet.setListener(new TrustedDevicesBottomSheet.Listener() {
            @Override
            public void onDeviceSelected(@NonNull String deviceName) {
                openTransferChat(deviceName);
            }

            @Override
            public void onDevicesChanged() {
                refreshTrustedDevicesCard();
            }
        });
        sheet.show(getChildFragmentManager(), "trusted_devices_sheet");
    }

    private void openTransferChat(String deviceName) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).openTransferChat(deviceName);
        }
    }

    private void showPairingApprovalDialog(String deviceId, String clientName) {
        if (!isAdded()) {
            return;
        }
        if (pendingApprovalDialog != null && pendingApprovalDialog.isShowing()) {
            pendingApprovalDialog.dismiss();
        }

        pendingApprovalDialog = new AlertDialog.Builder(requireContext())
                .setTitle("Connection Request")
                .setMessage("Allow " + clientName + " to connect and share files?")
                .setCancelable(false)
                .setPositiveButton("Accept", (dialog, which) -> gattServerManager.approveClient(deviceId))
                .setNegativeButton("Decline", (dialog, which) -> gattServerManager.declineClient(deviceId))
                .create();
        pendingApprovalDialog.show();
    }

    private void handleWebPairingRequest(@Nullable SendViewModel.WebPairingRequestEvent event) {
        if (event == null || !isAdded()) {
            return;
        }
        viewModel.clearPendingWebPairingRequest();

        if (!preferences.isRequireApprovalEnabled()) {
            trustedDevicesStore.saveOrUpdateDevice("web:" + event.requestId, event.clientName);
            refreshTrustedDevicesCard();
            openTransferChat(event.clientName);
            return;
        }

        if (pendingApprovalDialog != null && pendingApprovalDialog.isShowing()) {
            pendingApprovalDialog.dismiss();
        }

        pendingApprovalDialog = new AlertDialog.Builder(requireContext())
                .setTitle("Connection Request")
                .setMessage("Allow " + event.clientName + " to connect and share files?")
                .setCancelable(false)
                .setPositiveButton("Accept", (dialog, which) -> {
                    viewModel.approveWebPairing(event.requestId);
                    trustedDevicesStore.saveOrUpdateDevice("web:" + event.requestId, event.clientName);
                    refreshTrustedDevicesCard();
                    openTransferChat(event.clientName);
                })
                .setNegativeButton("Decline", (dialog, which) -> viewModel.declineWebPairing(event.requestId))
                .create();
        pendingApprovalDialog.show();
    }

    private void showFullscreenQrDialog() {
        if (currentQrBitmap == null) {
            Toast.makeText(requireContext(), "Server is offline", Toast.LENGTH_SHORT).show();
            return;
        }

        View dialogView = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_qr_fullscreen, null, false);
        ImageView qrImage = dialogView.findViewById(R.id.fullscreen_qr_image);
        TextView urlText = dialogView.findViewById(R.id.fullscreen_qr_url);
        View copyBtn = dialogView.findViewById(R.id.btn_fullscreen_copy);
        View closeBtn = dialogView.findViewById(R.id.btn_fullscreen_close);

        qrImage.setImageBitmap(currentQrBitmap);
        urlText.setText(currentServerUrl != null ? currentServerUrl : "Unavailable");

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        copyBtn.setOnClickListener(v -> copyServerLink());
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void copyServerLink() {
        String url = currentServerUrl;
        if (url == null || url.isEmpty() || url.contains("IP Not Found")) {
            Toast.makeText(requireContext(), "Connect to Wi-Fi or Hotspot first", Toast.LENGTH_SHORT).show();
            return;
        }

        ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("MyFi Server URL", url));
            Toast.makeText(requireContext(), "Link copied: " + url, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDestroy() {
        viewModel.onScreenDestroyed();
        super.onDestroy();
    }

    private void refreshConnectivityBanners() {
        if (!isAdded() || bluetoothOffBanner == null || wifiOffBanner == null) {
            return;
        }
        boolean bluetoothEnabled = isBluetoothEnabled();
        boolean wifiOrHotspotReady = isWifiOrHotspotReady();

        bluetoothOffBanner.setVisibility(bluetoothEnabled ? View.GONE : View.VISIBLE);
        wifiOffBanner.setVisibility(wifiOrHotspotReady ? View.GONE : View.VISIBLE);

        if (serverRunning && !bluetoothEnabled) {
            bleDeviceLabel.setText("BLE · Bluetooth off");
        } else if (serverRunning) {
            bleDeviceLabel.setText("BLE · " + preferences.getDeviceName());
        }
    }

    private boolean isBluetoothEnabled() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        return adapter != null && adapter.isEnabled();
    }

    private boolean isWifiOrHotspotReady() {
        try {
            WifiManager wifiManager = (WifiManager) requireContext()
                    .getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wifiManager != null && wifiManager.isWifiEnabled()) {
                return true;
            }
        } catch (RuntimeException ignored) {
            // Fall through to IP check.
        }
        String ip = LocalAddressProvider.getHotspotIpv4Address();
        return ip != null && !ip.isEmpty() && !ip.contains("IP Not Found");
    }

    private void openBluetoothEnablePrompt() {
        boolean canRequestDirectEnable = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;

        if (canRequestDirectEnable) {
            try {
                startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
                return;
            } catch (RuntimeException ignored) {
                // Fall back to Bluetooth settings screen.
            }
        }

        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (RuntimeException ignored) {
            Toast.makeText(requireContext(), "Please turn on Bluetooth in Settings", Toast.LENGTH_SHORT).show();
        }
    }

    private void openWifiEnablePanel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                startActivity(new Intent(Settings.Panel.ACTION_WIFI));
                return;
            } catch (RuntimeException ignored) {
                // Fall back to Wi-Fi settings screen.
            }
        }

        try {
            startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
        } catch (RuntimeException ignored) {
            Toast.makeText(requireContext(), "Please turn on Wi-Fi in Settings", Toast.LENGTH_SHORT).show();
        }
    }

    private final BroadcastReceiver connectivityReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshConnectivityBanners();
            if (serverRunning && intent != null
                    && BluetoothAdapter.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
                if (state == BluetoothAdapter.STATE_ON && isResumed()) {
                    startBleIfPermitted();
                }
            }
        }
    };

    private void registerConnectivityReceiver() {
        if (connectivityReceiverRegistered || !isAdded()) {
            return;
        }
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        ContextCompat.registerReceiver(
                requireContext(),
                connectivityReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
        );
        connectivityReceiverRegistered = true;
    }

    private void unregisterConnectivityReceiver() {
        if (!connectivityReceiverRegistered || !isAdded()) {
            return;
        }
        try {
            requireContext().unregisterReceiver(connectivityReceiver);
        } catch (IllegalArgumentException ignored) {
            // Already unregistered.
        }
        connectivityReceiverRegistered = false;
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) {
            refreshConnectivityBanners();
            refreshTrustedDevicesCard();
            refreshHistorySummary();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        registerConnectivityReceiver();
        refreshConnectivityBanners();
        refreshTrustedDevicesCard();
        refreshHistorySummary();
        if (serverRunning) {
            startBleIfPermitted();
        }
    }

    @Override
    public void onPause() {
        unregisterConnectivityReceiver();
        super.onPause();
        stopBle();
    }

    private void startBleIfPermitted() {
        permissionRequester.ensurePermissionsOnce(
                BlePermissionHelper.getRequiredDiscoveryPermissions(),
                blePermissionCallback
        );
    }

    private void stopBle() {
        bleBroadcaster.stopBroadcasting();
        gattServerManager.stopServer();
    }

    private final PermissionRequester.PermissionCallback blePermissionCallback =
            new PermissionRequester.PermissionCallback() {
                @Override
                public void onGranted() {
                    bleDeviceLabel.setText("BLE · " + preferences.getDeviceName());
                    bleBroadcaster.startBroadcasting();
                    gattServerManager.startServer(() -> currentServerUrl != null ? currentServerUrl : "");
                }

                @Override
                public void onDenied() {
                    Toast.makeText(
                            requireContext(),
                            "Nearby devices permission is required for desktop auto-discovery.",
                            Toast.LENGTH_LONG
                    ).show();
                }
            };
}
