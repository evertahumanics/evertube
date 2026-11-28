package com.liskovsoft.smartyoutubetv2.tv.ui.signin;

import android.os.Bundle;
import androidx.leanback.app.GuidedStepSupportFragment;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;

public class SignInActivity extends LeanbackActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (null == savedInstanceState) {
            GuidedStepSupportFragment.addAsRoot(this, new SignInFragment(), android.R.id.content);
        }
    }

    /**
     * The guided step surface must follow the color scheme like every other
     * screen; the manifest theme is only the non-glass fallback.
     */
    @Override
    protected void initTheme() {
        if (MainUIData.instance(this).getColorScheme().isGlass) {
            setTheme(R.style.App_Theme_Glass_GuidedStep);
            return;
        }

        super.initTheme();
    }

    @Override
    public void finish() {
        super.finish();

        finishReally();
    }
}
