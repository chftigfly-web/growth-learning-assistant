package com.chftigfly.growthlearning;

import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.core.content.ContextCompat;

/** Native Java phone-number registration and sign-in screen. */
public class AccountActivity extends ComponentActivity {
    private EditText phoneInput;
    private EditText codeInput;
    private TextView status;
    private Button sendButton;
    private Button verifyButton;
    private PhoneAuthManager authManager;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        authManager = new PhoneAuthManager();
        buildScreen();
    }

    private void buildScreen() {
        int pad = dp(24);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xFFF7F8FA);

        TextView title = new TextView(this);
        title.setText("成长学习助手");
        title.setTextSize(26);
        title.setTextColor(0xFF172033);
        title.setGravity(Gravity.CENTER);
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("手机号注册 / 登录");
        subtitle.setTextSize(16);
        subtitle.setTextColor(0xFF5D687A);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subParams = matchWrap();
        subParams.topMargin = dp(12);
        root.addView(subtitle, subParams);

        phoneInput = new EditText(this);
        phoneInput.setSingleLine(true);
        phoneInput.setHint("国际区号 + 手机号，例如 +65...");
        phoneInput.setInputType(InputType.TYPE_CLASS_PHONE);
        LinearLayout.LayoutParams fieldParams = matchWrap();
        fieldParams.topMargin = dp(32);
        root.addView(phoneInput, fieldParams);

        sendButton = new Button(this);
        sendButton.setText("发送短信验证码");
        LinearLayout.LayoutParams buttonParams = matchWrap();
        buttonParams.topMargin = dp(12);
        root.addView(sendButton, buttonParams);

        codeInput = new EditText(this);
        codeInput.setSingleLine(true);
        codeInput.setHint("输入 6 位短信验证码");
        codeInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        codeInput.setVisibility(View.GONE);
        LinearLayout.LayoutParams codeParams = matchWrap();
        codeParams.topMargin = dp(20);
        root.addView(codeInput, codeParams);

        verifyButton = new Button(this);
        verifyButton.setText("验证并登录");
        verifyButton.setVisibility(View.GONE);
        LinearLayout.LayoutParams verifyParams = matchWrap();
        verifyParams.topMargin = dp(8);
        root.addView(verifyButton, verifyParams);

        status = new TextView(this);
        status.setText("请输入包含国家/地区代码的手机号");
        status.setTextSize(14);
        status.setTextColor(0xFF596579);
        LinearLayout.LayoutParams statusParams = matchWrap();
        statusParams.topMargin = dp(18);
        root.addView(status, statusParams);

        setContentView(root);
        sendButton.setOnClickListener(v -> requestCode());
        verifyButton.setOnClickListener(v -> verifyCode());
    }

    private void requestCode() {
        String phone = phoneInput.getText().toString().trim().replace(" ", "");
        if (!phone.matches("^\\+[1-9][0-9]{7,14}$")) {
            status.setText("请使用国际格式，例如 +65xxxxxxxx");
            return;
        }
        setBusy(true, "正在请求短信验证码…");
        authManager.requestCode(this, phone, new PhoneAuthManager.Listener() {
            @Override public void onCodeSent(String id) {
                runOnUiThread(() -> {
                    setBusy(false, "验证码已发送，请查收短信");
                    codeInput.setVisibility(View.VISIBLE);
                    verifyButton.setVisibility(View.VISIBLE);
                });
            }
            @Override public void onSignedIn(String uid, String number) {
                runOnUiThread(() -> {
                    status.setText("登录成功，正在打开学习空间…");
                    getSharedPreferences("account", MODE_PRIVATE).edit()
                            .putString("last_phone", number).apply();
                    setResult(RESULT_OK);
                    startActivity(new android.content.Intent(AccountActivity.this, MainActivity.class));
                    finish();
                });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> setBusy(false, "验证失败：" + message));
            }
        });
    }

    private void verifyCode() {
        String code = codeInput.getText().toString().trim();
        if (!code.matches("^[0-9]{6}$")) {
            status.setText("请输入 6 位短信验证码");
            return;
        }
        setBusy(true, "正在验证…");
        authManager.verifyCode(code);
    }

    private void setBusy(boolean busy, String message) {
        status.setText(message);
        sendButton.setEnabled(!busy);
        verifyButton.setEnabled(!busy);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
