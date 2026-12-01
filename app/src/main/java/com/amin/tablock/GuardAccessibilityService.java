package com.amin.tablock;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Locale;

/**
 * Monitors browser address bars. Direct URLs are allowed; omnibox search terms and
 * recognizable search-result URLs are cleared/closed. This is best-effort UI control,
 * not a browser-engine or network-level policy.
 */
public class GuardAccessibilityService extends AccessibilityService {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String pendingBrowser = null;
    private long lastSearchNotice = 0L;
    private long lastLockLaunch = 0L;
    private String lastLockPackage = "";
    private boolean screenOffReceiverRegistered = false;
    private final BroadcastReceiver screenOffReceiver = new BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, Intent intent) {
            if (intent != null && Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                PinStore.clearSessionUnlock(GuardAccessibilityService.this);
                DeviceOwnerController.refresh(GuardAccessibilityService.this);
            }
        }
    };
    private Runnable pendingBrowserCheck;
    private final Runnable policyRefresh = new Runnable() {
        @Override public void run() {
            DeviceOwnerController.refresh(GuardAccessibilityService.this);
            handler.postDelayed(this, 10000L);
        }
    };

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        // If Android restarts the guard service, fail closed and ask for PIN again.
        PinStore.clearSessionUnlock(this);
        DeviceOwnerController.refresh(this);
        if (!screenOffReceiverRegistered) {
            registerReceiver(screenOffReceiver, new IntentFilter(Intent.ACTION_SCREEN_OFF));
            screenOffReceiverRegistered = true;
        }
        handler.postDelayed(policyRefresh, 10000L);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        final String packageName = event.getPackageName().toString();
        if (packageName.equals(getPackageName())) return;

        // Keyboard and system-shade windows are overlays, not app switches.
        if (isInputMethodPackage(packageName) || "com.android.systemui".equals(packageName)) return;

        // A PIN unlock belongs only to the currently opened app. Switching to another
        // package immediately clears that session and restores Device Owner policies.
        String unlockedPackage = PinStore.getSessionUnlockedPackage(this);
        if (!unlockedPackage.isEmpty() && !unlockedPackage.equals(packageName)) {
            if (AppPackages.isInstallManagerPackage(unlockedPackage)
                    && AppPackages.isInstallManagerPackage(packageName)) {
                // Keep one PIN-authorized session while Android hands an install or
                // uninstall flow between Settings, the store and Package Installer.
                PinStore.unlockPackageForSession(this, packageName);
            } else {
                PinStore.clearSessionUnlock(this);
                DeviceOwnerController.refresh(this);
            }
        }

        if (AppPackages.isBrowser(packageName)) {
            scheduleBrowserCheck(packageName);
            return;
        }

        if (!AppPackages.isProtected(this, packageName)) return;
        if (PinStore.isPackageUnlockedForSession(this, packageName)) return;
        showLock(packageName);
    }


    private boolean isInputMethodPackage(String packageName) {
        InputMethodManager manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (manager == null) return false;
        try {
            for (InputMethodInfo info : manager.getEnabledInputMethodList()) {
                if (packageName.equals(info.getPackageName())) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private void scheduleBrowserCheck(final String packageName) {
        if (pendingBrowserCheck != null) handler.removeCallbacks(pendingBrowserCheck);
        pendingBrowser = packageName;
        pendingBrowserCheck = new Runnable() {
            @Override public void run() {
                if (!packageName.equals(pendingBrowser)) return;
                inspectBrowser(packageName);
            }
        };
        // Debounce typing so a complete direct address can be entered without each
        // intermediate character being mistaken for a search term.
        handler.postDelayed(pendingBrowserCheck, 650L);
    }

    private void inspectBrowser(String packageName) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        CharSequence rootPackage = root.getPackageName();
        if (rootPackage == null || !packageName.equals(rootPackage.toString())) {
            root.recycle();
            return;
        }

        AccessibilityNodeInfo address = findAddressNode(root);
        if (address != null) {
            CharSequence raw = address.getText();
            if (raw == null || raw.length() == 0) raw = address.getContentDescription();
            String value = raw == null ? "" : raw.toString().trim();
            boolean addressFocused = address.isFocused() || address.isAccessibilityFocused();
            if (!value.isEmpty() && addressFocused && isSearchLikeAddress(value)) {
                clearNodeText(address);
                address.recycle();
                root.recycle();
                showSearchBlocked(false);
                return;
            }
            if (!value.isEmpty() && isSearchResultsUrl(value)) {
                address.recycle();
                root.recycle();
                showSearchBlocked(true);
                return;
            }
            address.recycle();
        }
        root.recycle();
    }

    private AccessibilityNodeInfo findAddressNode(AccessibilityNodeInfo node) {
        if (node == null) return null;
        String id = node.getViewIdResourceName();
        if (id != null) {
            String lower = id.toLowerCase(Locale.US);
            boolean addressId = lower.contains("url_bar") || lower.contains("urlbar")
                    || lower.contains("omnibox") || lower.contains("location_bar")
                    || lower.contains("url_view") || lower.contains("url_edit")
                    || lower.contains("address_bar") || lower.contains("browser_toolbar_url");
            if (addressId) return AccessibilityNodeInfo.obtain(node);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                AccessibilityNodeInfo found = findAddressNode(child);
                child.recycle();
                if (found != null) return found;
            }
        }
        return null;
    }

    private boolean isSearchLikeAddress(String raw) {
        String value = raw.trim();
        if (value.isEmpty()) return false;
        String lower = value.toLowerCase(Locale.US);
        if (lower.equals("search or type web address") || lower.equals("search or type url")
                || lower.equals("search or enter address") || lower.equals("search or enter web address")
                || lower.equals("enter address") || lower.equals("search")) return false;
        if (value.matches("(?i)^(https?://|about:|chrome://|file://|ftp://).*$")) return false;
        if (value.matches("(?i)^(localhost|127(?:\\.\\d{1,3}){3})(:\\d+)?([/?#].*)?$")) return false;
        // A normal direct web address must contain a dotted host. Spaces or a bare
        // word in the omnibox are treated as a search query.
        if (value.matches("(?i)^[a-z0-9-]+(?:\\.[a-z0-9-]+)+(?:\\:\\d+)?(?:[/#?].*)?$")) return false;
        return true;
    }

    private boolean isSearchResultsUrl(String raw) {
        String candidate = raw.trim();
        if (!candidate.matches("(?i)^https?://.*")) candidate = "https://" + candidate;
        Uri uri;
        try { uri = Uri.parse(candidate); } catch (Exception e) { return false; }
        String host = uri.getHost();
        if (host == null) return false;
        host = host.toLowerCase(Locale.US);
        // Block known search-engine sites altogether. Some browser versions expose
        // only the host (not the full path/query) in the accessibility tree, so
        // path-only matching would miss result pages.
        return host.equals("google.com") || host.endsWith(".google.com")
                || host.matches("^(www\\.)?google\\.(de|fr|es|it|ca|co\\.uk|com\\.au)$")
                || host.matches(".*\\.google\\.(de|co\\.uk|fr|es|it|ca|com\\.au)$")
                || host.equals("bing.com") || host.endsWith(".bing.com")
                || host.equals("duckduckgo.com") || host.endsWith(".duckduckgo.com")
                || host.equals("search.yahoo.com") || host.equals("yahoo.com") || host.endsWith(".yahoo.com")
                || host.equals("yandex.ru") || host.endsWith(".yandex.com")
                || host.equals("ecosia.org") || host.endsWith(".ecosia.org")
                || host.equals("search.brave.com") || host.equals("brave.com")
                || host.equals("startpage.com") || host.endsWith(".startpage.com")
                || host.equals("search.naver.com") || host.equals("qwant.com")
                || host.equals("search.aol.com");
    }

    private void clearNodeText(AccessibilityNodeInfo node) {
        try {
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "");
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        } catch (Exception ignored) { }
    }

    @Override public boolean onKeyEvent(KeyEvent event) {
        if (event == null || event.getAction() != KeyEvent.ACTION_DOWN
                || event.getKeyCode() != KeyEvent.KEYCODE_ENTER) return false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        CharSequence pkg = root.getPackageName();
        if (pkg == null || !AppPackages.isBrowser(pkg.toString())) {
            root.recycle();
            return false;
        }
        AccessibilityNodeInfo address = findAddressNode(root);
        root.recycle();
        if (address == null) return false;
        CharSequence raw = address.getText();
        if (raw == null || raw.length() == 0) raw = address.getContentDescription();
        String value = raw == null ? "" : raw.toString().trim();
        boolean block = (address.isFocused() || address.isAccessibilityFocused())
                && isSearchLikeAddress(value);
        if (block) clearNodeText(address);
        address.recycle();
        if (block) {
            showSearchBlocked(false);
            return true;
        }
        return false;
    }

    private void showSearchBlocked(boolean goBack) {
        long now = System.currentTimeMillis();
        if (now - lastSearchNotice < 1400L) return;
        lastSearchNotice = now;
        pendingBrowser = null;
        if (pendingBrowserCheck != null) handler.removeCallbacks(pendingBrowserCheck);
        if (goBack) performGlobalAction(GLOBAL_ACTION_BACK);
        Intent intent = new Intent(this, SearchBlockedActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { startActivity(intent); } catch (Exception ignored) { }
    }

    private void showLock(String packageName) {
        long now = System.currentTimeMillis();
        if (packageName.equals(lastLockPackage) && now - lastLockLaunch < 1100L) return;
        lastLockLaunch = now;
        lastLockPackage = packageName;
        Intent lock = new Intent(this, LockActivity.class);
        lock.putExtra(LockActivity.EXTRA_BLOCKED_PACKAGE, packageName);
        lock.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { startActivity(lock); } catch (Exception ignored) { }
    }

    @Override public void onInterrupt() {
        PinStore.clearSessionUnlock(this);
        DeviceOwnerController.refresh(this);
        if (pendingBrowserCheck != null) handler.removeCallbacks(pendingBrowserCheck);
        handler.removeCallbacks(policyRefresh);
        unregisterScreenOffReceiver();
    }

    @Override public void onDestroy() {
        PinStore.clearSessionUnlock(this);
        DeviceOwnerController.refresh(this);
        unregisterScreenOffReceiver();
        super.onDestroy();
    }

    private void unregisterScreenOffReceiver() {
        if (!screenOffReceiverRegistered) return;
        try { unregisterReceiver(screenOffReceiver); } catch (IllegalArgumentException ignored) { }
        screenOffReceiverRegistered = false;
    }
}
