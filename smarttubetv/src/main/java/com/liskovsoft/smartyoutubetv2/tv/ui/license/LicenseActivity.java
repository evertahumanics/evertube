package com.liskovsoft.smartyoutubetv2.tv.ui.license;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.LicensePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.LicenseView;
import com.liskovsoft.smartyoutubetv2.common.misc.LicenseManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;

/**
 * Full-screen license gate shown on the first launch (or after a license
 * revocation): displays this device's id, accepts the license code and
 * unblocks the app once the activation succeeds.
 */
public class LicenseActivity extends LeanbackActivity implements LicenseView {
    private TextView mStatusView;
    private EditText mCodeInput;
    private boolean mActivated;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(buildContent());

        mCodeInput.requestFocus();
    }

    private LinearLayout buildContent() {
        boolean glass = MainUIData.instance(this).getColorScheme().isGlass;
        int textColor = ContextCompat.getColor(this, R.color.evertube_text_primary);
        int subColor = ContextCompat.getColor(this, R.color.evertube_text_secondary);
        float density = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding((int) (density * 60), (int) (density * 40),
                (int) (density * 60), (int) (density * 40));

        TextView title = new TextView(this);
        title.setText(R.string.license_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(textColor);
        title.setGravity(Gravity.CENTER);
        root.addView(title, params(null, (int) (density * 16)));

        TextView deviceIdLabel = new TextView(this);
        deviceIdLabel.setText(R.string.license_device_id);
        deviceIdLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        deviceIdLabel.setTextColor(subColor);
        root.addView(deviceIdLabel, params(null, (int) (density * 20)));

        TextView deviceId = new TextView(this);
        deviceId.setText(LicenseManager.instance(this).getDeviceId());
        deviceId.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        deviceId.setTypeface(Typeface.MONOSPACE);
        deviceId.setTextColor(textColor);
        deviceId.setGravity(Gravity.CENTER);
        deviceId.setTextIsSelectable(true);
        deviceId.setOnLongClickListener(v -> {
            copyDeviceId(deviceId.getText().toString());
            return true;
        });
        root.addView(deviceId, params(null, (int) (density * 6)));

        Button copyButton = new Button(this);
        copyButton.setText(R.string.license_copy_id);
        copyButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        copyButton.setOnClickListener(v -> copyDeviceId(deviceId.getText().toString()));
        root.addView(copyButton, params(null, (int) (density * 14)));

        TextView codeLabel = new TextView(this);
        codeLabel.setText(R.string.license_enter_code);
        codeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        codeLabel.setTextColor(textColor);
        root.addView(codeLabel, params(null, (int) (density * 10)));

        mCodeInput = new EditText(this);
        mCodeInput.setHint(R.string.license_code_hint);
        mCodeInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        mCodeInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        mCodeInput.setTextColor(textColor);
        mCodeInput.setHintTextColor(subColor);
        mCodeInput.setSingleLine(true);
        root.addView(mCodeInput, params(null, (int) (density * 16)));

        Button activateButton = new Button(this);
        activateButton.setText(R.string.license_activate);
        activateButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        activateButton.setOnClickListener(v -> tryActivate());
        root.addView(activateButton, params(null, (int) (density * 8)));

        mStatusView = new TextView(this);
        mStatusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        mStatusView.setTextColor(subColor);
        mStatusView.setGravity(Gravity.CENTER);
        root.addView(mStatusView, params(null, 0));

        if (glass) {
            root.setBackgroundColor(ContextCompat.getColor(this, R.color.evertube_bg));
        }

        return root;
    }

    private static LinearLayout.LayoutParams params(Integer width, Integer topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                width == null ? LinearLayout.LayoutParams.MATCH_PARENT : width,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        if (topMargin != null) {
            lp.topMargin = topMargin;
        }
        return lp;
    }

    private void copyDeviceId(String deviceId) {
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("device id", deviceId));
            MessageHelpers.showMessage(this, R.string.license_copied);
        }
    }

    private void tryActivate() {
        String code = mCodeInput.getText() != null ? mCodeInput.getText().toString() : "";
        mStatusView.setText(R.string.license_validating);
        LicenseManager.instance(this).activate(code, new LicenseManager.Callback() {
            @Override
            public void onActivated() {
                mActivated = true;
                mStatusView.setText(R.string.license_activated);
                MessageHelpers.showMessage(LicenseActivity.this, R.string.license_activated);
                // Let the splash continue into the browse screen.
                LicensePresenter.instance(LicenseActivity.this).onActivated();
                finish();
            }

            @Override
            public void onDenied(String reason) {
                mStatusView.setText(reason);
            }

            @Override
            public void onError(String reason) {
                mStatusView.setText(reason);
            }
        });
    }

    /** Activation is required: the back button can't bypass the gate. */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (!mActivated && keyCode == KeyEvent.KEYCODE_BACK) {
            MessageHelpers.showMessage(this, R.string.license_required);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    /** The guided/glass surface must follow the color scheme. */
    @Override
    protected void initTheme() {
        if (MainUIData.instance(this).getColorScheme().isGlass) {
            setTheme(R.style.App_Theme_Glass_Preferences);
            return;
        }

        super.initTheme();
    }

    @Override
    public void onActivationSuccess() {
        // Handled through the presenter callback (tryActivate).
    }

    @Override
    public void showStatus(String message) {
        if (mStatusView != null) {
            mStatusView.setText(message);
        }
    }
}
