package com.amin.tablock;

import android.content.Context;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class AppPackages {
    public static final String CHROME = "com.android.chrome";
    public static final String FIREFOX = "org.mozilla.firefox";
    public static final String SETTINGS = "com.android.settings";
    public static final String PLAY_STORE = "com.android.vending";
    public static final String GALAXY_STORE = "com.sec.android.app.samsungapps";

    private static final Set<String> BROWSERS = new HashSet<>(Arrays.asList(
            CHROME, FIREFOX, "org.mozilla.firefox_beta", "org.mozilla.fenix",
            "org.mozilla.firefox_nightly", "com.chrome.beta", "com.chrome.dev"
    ));

    private static final Set<String> INSTALLERS = new HashSet<>(Arrays.asList(
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.sec.android.app.install"
    ));

    private AppPackages() { }

    public static boolean isBrowser(String packageName) {
        return packageName != null && BROWSERS.contains(packageName);
    }

    public static boolean isInstaller(String packageName) {
        return packageName != null && INSTALLERS.contains(packageName);
    }

    public static boolean isInstallManagerPackage(String packageName) {
        return SETTINGS.equals(packageName) || PLAY_STORE.equals(packageName)
                || GALAXY_STORE.equals(packageName) || isInstaller(packageName);
    }

    public static boolean isCoreLockedPackage(String packageName) {
        return isInstallManagerPackage(packageName);
    }

    public static boolean isProtected(Context context, String packageName) {
        return isCoreLockedPackage(packageName)
                || PinStore.getUserLockedPackages(context).contains(packageName);
    }

    public static Set<String> getCorePackages() {
        Set<String> result = new HashSet<>(BROWSERS);
        result.add(SETTINGS);
        result.add(PLAY_STORE);
        result.add(GALAXY_STORE);
        result.addAll(INSTALLERS);
        return result;
    }
}
