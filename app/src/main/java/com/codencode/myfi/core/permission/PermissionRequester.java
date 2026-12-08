package com.codencode.myfi.core.permission;

import android.content.Context;
import android.content.pm.PackageManager;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultCaller;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class PermissionRequester {

    public interface PermissionCallback {
        void onGranted();

        void onDenied();
    }

    private interface ContextSupplier {
        @NonNull
        Context getContext();
    }

    private final ContextSupplier contextSupplier;
    private final ActivityResultLauncher<String[]> launcher;
    private final Set<String> promptedPermissions = new HashSet<>();

    @Nullable
    private String[] pendingPermissions;
    @Nullable
    private PermissionCallback pendingCallback;

    public PermissionRequester(@NonNull Fragment fragment) {
        this(fragment, fragment::requireContext);
    }

    public PermissionRequester(@NonNull ComponentActivity activity) {
        this(activity, () -> activity);
    }

    private PermissionRequester(
            @NonNull ActivityResultCaller caller,
            @NonNull ContextSupplier contextSupplier
    ) {
        this.contextSupplier = contextSupplier;
        this.launcher = caller.registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                ignored -> handleResult()
        );
    }

    public static boolean hasAllPermissions(
            @NonNull Context context,
            @NonNull String... permissions
    ) {
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(context, permission)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    public void ensurePermissions(
            @NonNull String[] permissions,
            @NonNull PermissionCallback callback
    ) {
        requestInternal(permissions, callback, false);
    }

    public void ensurePermissionsOnce(
            @NonNull String[] permissions,
            @NonNull PermissionCallback callback
    ) {
        requestInternal(permissions, callback, true);
    }

    private void requestInternal(
            @NonNull String[] permissions,
            @NonNull PermissionCallback callback,
            boolean oncePerSession
    ) {
        Context context = contextSupplier.getContext();
        if (permissions.length == 0 || hasAllPermissions(context, permissions)) {
            callback.onGranted();
            return;
        }

        if (oncePerSession && promptedPermissions.containsAll(Arrays.asList(permissions))) {
            return;
        }

        if (oncePerSession) {
            promptedPermissions.addAll(Arrays.asList(permissions));
        }

        pendingPermissions = permissions;
        pendingCallback = callback;
        launcher.launch(permissions);
    }

    private void handleResult() {
        String[] permissions = pendingPermissions;
        PermissionCallback callback = pendingCallback;
        pendingPermissions = null;
        pendingCallback = null;

        if (permissions == null || callback == null) {
            return;
        }

        if (hasAllPermissions(contextSupplier.getContext(), permissions)) {
            callback.onGranted();
        } else {
            callback.onDenied();
        }
    }
}
