package com.amin.tablock;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class LockActivity extends Activity {
    public static final String EXTRA_BLOCKED_PACKAGE = "blocked_package";
    private String blockedPackage = "";
    private EditText pinInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        blockedPackage = getIntent().getStringExtra(EXTRA_BLOCKED_PACKAGE);
        if (blockedPackage == null) blockedPackage = "";
        buildScreen();
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String value = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE);
        if (value != null) blockedPackage = value;
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(28), dp(44), dp(28), dp(28));
        root.setBackgroundColor(0xFF101827);

        TextView title = new TextView(this);
        title.setText("Tab Lock");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(28);
        title.setGravity(Gravity.CENTER);
        root.addView(title, matchWrap());

        TextView message = new TextView(this);
        message.setText("این برنامه قفل است. برای دسترسی PIN را وارد کن. پس از خروج از مسیر مجاز، قفل دوباره فعال می‌شود.");
        message.setTextColor(0xFFD8E1EF);
        message.setTextSize(16);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, dp(18), 0, dp(24));
        root.addView(message, matchWrap());

        pinInput = new EditText(this);
        pinInput.setSingleLine(true);
        pinInput.setInputType(2 | 16);
        pinInput.setHint("PIN");
        pinInput.setTextColor(0xFFFFFFFF);
        pinInput.setHintTextColor(0xFF9AA8BA);
        pinInput.setGravity(Gravity.CENTER);
        pinInput.setTextSize(22);
        root.addView(pinInput, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)));

        Button unlock = new Button(this);
        unlock.setText("بازکردن برنامه با PIN");
        unlock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { verifyAndUnlock(); }
        });
        LinearLayout.LayoutParams buttonParams = matchWrap();
        buttonParams.topMargin = dp(18);
        root.addView(unlock, buttonParams);

        setContentView(root);
    }

    private void verifyAndUnlock() {
        if (PinStore.isLockedOut(this)) {
            long seconds = Math.max(1L, PinStore.getLockoutRemainingMs(this) / 1000L);
            Toast.makeText(this, "تلاش‌ها موقتاً محدود شده‌اند؛ " + seconds + " ثانیه صبر کن.", Toast.LENGTH_LONG).show();
            return;
        }
        String pin = pinInput.getText().toString();
        if (PinStore.verifyPin(this, pin)) {
            PinStore.unlockPackageForSession(this, blockedPackage);
            DeviceOwnerController.refresh(this);
            Toast.makeText(this, "برنامه تا زمان خروج باز است.", Toast.LENGTH_SHORT).show();
            finish();
        } else {
            pinInput.setText("");
            String message = PinStore.isLockedOut(this)
                    ? "تلاش‌های ناموفق زیاد شد؛ ورود موقتاً قفل شد."
                    : "PIN اشتباه است";
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onBackPressed() {
        // Do not let Back simply reveal the protected app behind the lock screen.
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
