package com.codencode.myfi;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.codencode.myfi.feature.chat.ui.TransferChatFragment;
import com.codencode.myfi.feature.history.ui.HistoryFragment;
import com.codencode.myfi.feature.send.ui.SendFragment;
import com.codencode.myfi.feature.settings.ui.SettingsFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    private static final String TAG_HOME = "tab_home";
    private static final String TAG_HISTORY = "tab_history";
    private static final String TAG_SETTINGS = "tab_settings";
    private static final String KEY_ACTIVE_TAG = "active_tab_tag";

    private BottomNavigationView bottomNavigation;
    private View bottomNavDivider;

    private Fragment homeFragment;
    private Fragment historyFragment;
    private Fragment settingsFragment;
    private String activeTag = TAG_HOME;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(
                this,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        );
        setContentView(R.layout.activity_main);

        bottomNavigation = findViewById(R.id.bottom_navigation);
        bottomNavDivider = findViewById(R.id.bottom_nav_divider);
        View fragmentContainer = findViewById(R.id.fragment_container);

        applySystemBarInsets(fragmentContainer);
        setupFragments(savedInstanceState);
        setupBottomNavigation();

        getSupportFragmentManager().addOnBackStackChangedListener(() -> {
            boolean hasBackStack = getSupportFragmentManager().getBackStackEntryCount() > 0;
            setBottomNavigationVisible(!hasBackStack);
        });
    }

    public void openHistoryTab() {
        bottomNavigation.setSelectedItemId(R.id.nav_history);
    }

    public void openSettingsTab() {
        bottomNavigation.setSelectedItemId(R.id.nav_settings);
    }

    public void openTransferChat(@NonNull String deviceName) {
        FragmentManager fm = getSupportFragmentManager();
        if (fm.getBackStackEntryCount() > 0) {
            fm.popBackStackImmediate();
        }
        Fragment active = fm.findFragmentByTag(activeTag);
        FragmentTransaction tx = fm.beginTransaction();
        if (active != null && !active.isHidden()) {
            tx.hide(active);
        }
        tx.add(R.id.fragment_container, TransferChatFragment.newInstance(deviceName))
                .addToBackStack("transfer_chat")
                .commit();
    }

    public void setBottomNavigationVisible(boolean visible) {
        int visibility = visible ? View.VISIBLE : View.GONE;
        bottomNavigation.setVisibility(visibility);
        bottomNavDivider.setVisibility(visibility);
    }

    private void applySystemBarInsets(View fragmentContainer) {
        ViewCompat.setOnApplyWindowInsetsListener(fragmentContainer, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, 0);
            return windowInsets;
        });
    }

    private void setupFragments(Bundle savedInstanceState) {
        FragmentManager fm = getSupportFragmentManager();

        if (savedInstanceState != null) {
            activeTag = savedInstanceState.getString(KEY_ACTIVE_TAG, TAG_HOME);
            homeFragment = fm.findFragmentByTag(TAG_HOME);
            historyFragment = fm.findFragmentByTag(TAG_HISTORY);
            settingsFragment = fm.findFragmentByTag(TAG_SETTINGS);
        }

        FragmentTransaction tx = fm.beginTransaction();
        if (homeFragment == null) {
            homeFragment = new SendFragment();
            tx.add(R.id.fragment_container, homeFragment, TAG_HOME);
        }
        if (historyFragment == null) {
            historyFragment = new HistoryFragment();
            tx.add(R.id.fragment_container, historyFragment, TAG_HISTORY);
        }
        if (settingsFragment == null) {
            settingsFragment = new SettingsFragment();
            tx.add(R.id.fragment_container, settingsFragment, TAG_SETTINGS);
        }

        showOnlyTab(tx, activeTag);
        tx.commit();
    }

    private void setupBottomNavigation() {
        bottomNavigation.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                switchTab(TAG_HOME);
                return true;
            } else if (itemId == R.id.nav_history) {
                switchTab(TAG_HISTORY);
                return true;
            } else if (itemId == R.id.nav_settings) {
                switchTab(TAG_SETTINGS);
                return true;
            }
            return false;
        });
    }

    private void switchTab(String tag) {
        if (tag.equals(activeTag) && getSupportFragmentManager().getBackStackEntryCount() == 0) {
            return;
        }
        activeTag = tag;
        FragmentTransaction tx = getSupportFragmentManager().beginTransaction();
        showOnlyTab(tx, tag);
        tx.commit();
    }

    private void showOnlyTab(FragmentTransaction tx, String tagToShow) {
        if (TAG_HOME.equals(tagToShow)) {
            tx.show(homeFragment).hide(historyFragment).hide(settingsFragment);
        } else if (TAG_HISTORY.equals(tagToShow)) {
            tx.hide(homeFragment).show(historyFragment).hide(settingsFragment);
        } else {
            tx.hide(homeFragment).hide(historyFragment).show(settingsFragment);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_ACTIVE_TAG, activeTag);
    }
}
