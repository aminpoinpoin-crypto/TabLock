package com.amin.tablock;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {

    private boolean authenticated = false;
    private boolean reauthRequired = false;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (PinStore.isPinSet(this)) {
            askForMainPin();
        } else {
            askToCreatePin();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        PinStore.clearSessionUnlock(this);
        DeviceOwnerController.refresh(this);
        if (reauthRequired && authenticated) {
            reauthRequired = false;
            authenticated = false;
            askForMainPin();
        }
    }

    @Override protected void onStop() {
        super.onStop();
        if (authenticated && !isFinishing()) reauthRequired = true;
    }

    private void askToCreatePin() {
        final EditText first = new EditText(this);
        first.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        first.setHint("PIN (حداقل ۶ رقم)");
        final EditText second = new EditText(this);
        second.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        second.setHint("تکرار PIN");
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        form.addView(first);
        form.addView(second);

        new AlertDialog.Builder(this)
                .setTitle("ساخت PIN مدیر")
                .setMessage("یک PIN عددی انتخاب کن. آن را در جای امنی نگه دار؛ بازیابی خودکار PIN وجود ندارد.")
                .setView(form)
                .setCancelable(false)
                .setPositiveButton("ذخیره", (dialog, which) -> {
                    String a = first.getText().toString();
                    String b = second.getText().toString();
                    if (a.length() < 6 || !a.equals(b)) {
                        Toast.makeText(this, "PIN باید حداقل ۶ رقم باشد و دو ورودی یکسان باشند.", Toast.LENGTH_LONG).show();
                        askToCreatePin();
                        return;
                    }
                    try {
                        PinStore.setPin(this, a);
                        authenticated = true;
                        renderDashboard();
                    } catch (Exception e) {
                        Toast.makeText(this, "ذخیره PIN انجام نشد.", Toast.LENGTH_LONG).show();
                        askToCreatePin();
                    }
                })
                .show();
    }

    private void askForMainPin() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint("PIN مدیر");
        String lockMessage = PinStore.isLockedOut(this)
                ? "به‌دلیل چند تلاش ناموفق، ورود موقتاً محدود شده است. زمان باقی‌مانده: "
                    + Math.max(1L, PinStore.getLockoutRemainingMs(this) / 1000L) + " ثانیه."
                : "برای تغییر تنظیمات، PIN را وارد کن.";
        new AlertDialog.Builder(this)
                .setTitle("ورود به Tab Lock")
                .setMessage(lockMessage)
                .setView(input)
                .setCancelable(false)
                .setPositiveButton("ورود", (dialog, which) -> {
                    if (PinStore.verifyPin(this, input.getText().toString())) {
                        authenticated = true;
                        renderDashboard();
                    } else {
                        String msg = PinStore.isLockedOut(this)
                                ? "ورود موقتاً قفل شد. چند لحظه بعد دوباره تلاش کن."
                                : "PIN اشتباه است.";
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                        askForMainPin();
                    }
                })
                .show();
    }

    private void renderDashboard() {
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(22), dp(18), dp(24));
        content.setBackgroundColor(0xFFF4F6FA);
        scroll.addView(content);

        TextView title = new TextView(this);
        title.setText("Tab Lock");
        title.setTextSize(28);
        title.setTextColor(0xFF142238);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        content.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("قفل دائمی برنامه‌ها و محدودسازی جست‌وجو · نسخهٔ ۱٫۲");
        subtitle.setTextSize(13);
        subtitle.setTextColor(0xFF5C6878);
        subtitle.setGravity(Gravity.CENTER_HORIZONTAL);
        subtitle.setPadding(0, dp(5), 0, dp(18));
        content.addView(subtitle, matchWrap());

        addSection("کنترل جست‌وجو در مرورگرها");
        addInfo("Chrome و Firefox اصلی باز می‌مانند و شورتکات‌های فعلی‌شان تغییر نمی‌کند.");
        addInfo("نشانی مستقیم سایت‌ها مجاز است؛ عبارت‌های جست‌وجو در نوار آدرس شناسایی و پاک می‌شوند.");
        addInfo("صفحه‌های نتایج موتورهای جست‌وجوی شناخته‌شده نیز شناسایی و با بازگشت بسته می‌شوند.");
        addInfo("این کنترل از Accessibility استفاده می‌کند و تضمین صددرصدی یا فیلتر شبکه نیست؛ ممکن است روی بعضی نسخه‌های مرورگر/صفحات تمام‌صفحه کار نکند.");

        addSection("قفل نصب و حذف برنامه‌ها");
        addInfo("تنظیمات دستگاه، Google Play، Galaxy Store و Package Installer به‌صورت پیش‌فرض با PIN محافظت می‌شوند.");
        addButton("راهنمای فعال‌سازی قفل سیستمی نصب/حذف (Device Owner)", v -> showDeviceOwnerGuide());
        addInfo("فقط در حالت Device Owner می‌توان محدودیت سیستمی نصب و حذف را فعال کرد. فعال‌سازی معمولاً به راه‌اندازی اولیه دستگاه و ADB نیاز دارد.");

        addSection("قفل برنامه‌های دیگر");
        addButton("انتخاب برنامه‌هایی که قفل شوند", v -> showInstalledAppsPicker());
        addInfo("مرورگرها از طریق قفل جست‌وجو کنترل می‌شوند؛ تنظیمات و نصب‌کننده‌ها قفل PIN دارند.");

        addSection("فعال‌سازی محافظت");
        addButton("فعال‌کردن سرویس دسترس‌پذیری", v -> {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Exception e) {
                Toast.makeText(this, "بازکردن تنظیمات دسترس‌پذیری ممکن نشد.", Toast.LENGTH_LONG).show();
            }
        });
        addInfo("در فهرست سرویس‌ها، Tab Lock را پیدا کن و آن را روشن کن. این سرویس باید فعال بماند؛ اگر خاموش شود، قفل برنامه‌های انتخابی اعمال نمی‌شود.");

        addButton("فعال‌کردن Device Administrator", v -> activateDeviceAdmin());
        addInfo("Device Administrator به‌تنهایی قفل کامل نصب/حذف ایجاد نمی‌کند.");
        if (DeviceOwnerController.isDeviceOwner(this)) {
            addInfo("وضعیت Device Owner: فعال — محدودیت‌های سیستمی نصب و حذف اعمال می‌شوند و فقط در نشست PIN ابزارهای مدیریت نصب/حذف برداشته می‌شوند.");
            addButton("خروج از حالت Device Owner (با PIN)", v -> exitDeviceOwner());
        } else {
            addInfo("وضعیت Device Owner: فعال نیست — قفل نصب/حذف فعلاً فقط از طریق کنترل برنامه‌هاست.");
        }

        addSection("قفل دائمی با PIN");
        addInfo("برنامه‌های انتخاب‌شده و ابزارهای نصب/حذف همیشه قفل می‌مانند. پس از PIN، برنامهٔ انتخاب‌شده تا خروج از آن باز است؛ ابزارهای نصب/حذف نیز برای کامل‌شدن همان فرایند یک نشست مشترک دارند و پس از خروج از آن قفل می‌شوند.");
        addButton("تغییر PIN مدیر", v -> changePin());

        addSection("وضعیت");
        addInfo("سرویس دسترس‌پذیری: " + (isAccessibilityServiceEnabled() ? "فعال" : "غیرفعال"));
        addInfo("Device Administrator: " + (isDeviceAdminActive() ? "فعال" : "غیرفعال"));
        addInfo("Device Owner: " + (DeviceOwnerController.isDeviceOwner(this) ? "فعال" : "غیرفعال"));
        addInfo("برنامه‌های انتخاب‌شده: " + PinStore.getUserLockedPackages(this).size());

        TextView warning = new TextView(this);
        warning.setText("هشدار: مسدودسازی جست‌وجو با Accessibility بهترین‌تلاش است، نه کنترل درونی مرورگر یا فیلتر شبکه. ممکن است بعضی جست‌وجوها/پیشنهادها قبل از واکنش سرویس دیده شوند. روی خود تبلت و هر دو مرورگر آزمایش کن.");
        warning.setTextColor(0xFF8A3B18);
        warning.setTextSize(13);
        warning.setPadding(dp(12), dp(12), dp(12), dp(12));
        warning.setBackgroundColor(0xFFFFEBD9);
        LinearLayout.LayoutParams warningParams = matchWrap();
        warningParams.topMargin = dp(18);
        content.addView(warning, warningParams);

        setContentView(scroll);
    }

    private void showInstalledAppsPicker() {
        final List<ApplicationInfo> apps = new ArrayList<>();
        PackageManager pm = getPackageManager();
        for (ApplicationInfo app : pm.getInstalledApplications(PackageManager.GET_META_DATA)) {
            if (app.packageName.equals(getPackageName())) continue;
            if ((app.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (AppPackages.isCoreLockedPackage(app.packageName) || AppPackages.isBrowser(app.packageName)) continue;
            apps.add(app);
        }
        Collections.sort(apps, new Comparator<ApplicationInfo>() {
            @Override public int compare(ApplicationInfo a, ApplicationInfo b) {
                Collator collator = Collator.getInstance();
                return collator.compare(pm.getApplicationLabel(a).toString(), pm.getApplicationLabel(b).toString());
            }
        });

        final CharSequence[] labels = new CharSequence[apps.size()];
        final boolean[] checked = new boolean[apps.size()];
        final Set<String> selected = PinStore.getUserLockedPackages(this);
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = pm.getApplicationLabel(apps.get(i));
            checked[i] = selected.contains(apps.get(i).packageName);
        }

        new AlertDialog.Builder(this)
                .setTitle("برنامه‌های قفل‌شونده")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                    checked[which] = isChecked;
                })
                .setPositiveButton("ذخیره", (dialog, which) -> {
                    Set<String> result = new HashSet<>();
                    for (int i = 0; i < apps.size(); i++) {
                        if (checked[i]) result.add(apps.get(i).packageName);
                    }
                    PinStore.setUserLockedPackages(this, result);
                    Toast.makeText(this, "فهرست برنامه‌ها ذخیره شد.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("انصراف", null)
                .show();
    }

    private void activateDeviceAdmin() {
        DevicePolicyManager manager = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, TabLockAdminReceiver.class);
        if (manager != null && manager.isAdminActive(admin)) {
            Toast.makeText(this, "Device Administrator از قبل فعال است.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
        intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "برای دشوارکردن حذف عادی Tab Lock، مدیر دستگاه را فعال کن.");
        startActivity(intent);
    }

    private void showDeviceOwnerGuide() {
        String command = "adb shell dpm set-device-owner com.amin.tablock.debug/com.amin.tablock.TabLockAdminReceiver";
        new AlertDialog.Builder(this)
                .setTitle("فعال‌سازی قفل سیستمی")
                .setMessage("این مرحله از داخل برنامه قابل اعطا نیست. Device Owner معمولاً باید روی دستگاه تازه‌راه‌اندازی‌شده و پیش از افزودن حساب‌ها تنظیم شود. فعال‌سازی می‌تواند به بازنشانی کارخانه‌ای و رایانه با ADB نیاز داشته باشد.\n\nپس از نصب APK و اتصال USB با USB debugging، دستور زیر را اجرا کن:\n\n" + command + "\n\nقبل از انجام این کار از اطلاعات تبلت پشتیبان بگیر. اگر Device Owner فعال شود، نصب و حذف برنامه‌ها به‌صورت سیستمی محدود می‌شود و محدودیت فقط در نشست PIN ابزارهای مدیریت نصب/حذف برداشته می‌شود.")
                .setPositiveButton("متوجه شدم", null)
                .show();
    }

    private void exitDeviceOwner() {
        new AlertDialog.Builder(this)
                .setTitle("خروج از Device Owner")
                .setMessage("این کار محافظت Device Owner را غیرفعال می‌کند. توجه: در نسخه‌های جدید اندروید، روش خروج برنامه‌ای فقط برای آزمایش در نظر گرفته شده و ممکن است همهٔ محدودیت‌های باقی‌مانده را پاک نکند؛ گاهی بازنشانی کارخانه‌ای لازم می‌شود. فقط در صورت اطمینان ادامه بده.")
                .setNegativeButton("انصراف", null)
                .setPositiveButton("خروج", (dialog, which) -> {
                    DeviceOwnerController.setInstallManagementLocked(this, false);
                    DeviceOwnerController.allowTabLockUninstall(this);
                    try {
                        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
                        if (dpm != null && dpm.isDeviceOwnerApp(getPackageName())) {
                            dpm.clearDeviceOwnerApp(getPackageName());
                            Toast.makeText(this, "مدیریت Device Owner غیرفعال شد.", Toast.LENGTH_LONG).show();
                            renderDashboard();
                        }
                    } catch (Exception e) {
                        DeviceOwnerController.refresh(this);
                        Toast.makeText(this, "خروج انجام نشد؛ وضعیت دستگاه را بررسی کن.", Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private boolean isDeviceAdminActive() {
        DevicePolicyManager manager = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        return manager != null && manager.isAdminActive(new ComponentName(this, TabLockAdminReceiver.class));
    }

    private boolean isAccessibilityServiceEnabled() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        ComponentName expected = new ComponentName(this, GuardAccessibilityService.class);
        return enabled.toLowerCase().contains(expected.flattenToString().toLowerCase());
    }

    private void changePin() {
        final EditText current = new EditText(this);
        current.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        current.setHint("PIN فعلی");
        final EditText next = new EditText(this);
        next.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        next.setHint("PIN جدید (حداقل ۶ رقم)");
        final EditText confirm = new EditText(this);
        confirm.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        confirm.setHint("تکرار PIN جدید");
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(4), dp(18), 0);
        form.addView(current);
        form.addView(next);
        form.addView(confirm);
        new AlertDialog.Builder(this)
                .setTitle("تغییر PIN")
                .setView(form)
                .setPositiveButton("ذخیره", (dialog, which) -> {
                    String a = current.getText().toString();
                    String b = next.getText().toString();
                    if (!PinStore.verifyPin(this, a)) {
                        Toast.makeText(this, "PIN فعلی اشتباه است.", Toast.LENGTH_LONG).show();
                    } else if (b.length() < 6 || !b.equals(confirm.getText().toString())) {
                        Toast.makeText(this, "PIN جدید باید حداقل ۶ رقم باشد و با تکرار آن یکسان باشد.", Toast.LENGTH_LONG).show();
                    } else {
                        try {
                            PinStore.setPin(this, b);
                            Toast.makeText(this, "PIN تغییر کرد.", Toast.LENGTH_SHORT).show();
                        } catch (Exception e) {
                            Toast.makeText(this, "تغییر PIN انجام نشد.", Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("انصراف", null)
                .show();
    }

    private void addSection(String text) {
        TextView section = new TextView(this);
        section.setText(text);
        section.setTextSize(18);
        section.setTextColor(0xFF172A46);
        section.setPadding(0, dp(20), 0, dp(8));
        content.addView(section, matchWrap());
    }

    private void addInfo(String text) {
        TextView item = new TextView(this);
        item.setText("• " + text);
        item.setTextSize(13);
        item.setTextColor(0xFF4D5B6C);
        item.setPadding(dp(2), dp(4), dp(2), dp(4));
        content.addView(item, matchWrap());
    }

    private void addButton(String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(7);
        content.addView(button, params);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
