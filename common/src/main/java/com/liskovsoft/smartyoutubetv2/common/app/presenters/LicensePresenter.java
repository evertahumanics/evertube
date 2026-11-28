package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.annotation.SuppressLint;
import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.LicenseView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

public class LicensePresenter extends BasePresenter<LicenseView> {
    @SuppressLint("StaticFieldLeak")
    private static LicensePresenter sInstance;
    private Runnable mOnUnlocked;

    private LicensePresenter(Context context) {
        super(context);
    }

    public static LicensePresenter instance(Context context) {
        if (sInstance == null) {
            sInstance = new LicensePresenter(context);
        }

        sInstance.setContext(context);

        return sInstance;
    }

    /**
     * Opens the license screen. The callback runs once the app is activated —
     * the splash uses it to continue opening the browse screen.
     */
    public void start(Runnable onUnlocked) {
        mOnUnlocked = onUnlocked;
        getViewManager().startView(LicenseView.class);
    }

    /** Called by the license screen after a successful activation. */
    public void onActivated() {
        if (mOnUnlocked != null) {
            Runnable unlocked = mOnUnlocked;
            mOnUnlocked = null;
            // Let the license activity finish its toast before the next
            // screen slides in.
            Utils.postDelayed(unlocked, 150);
        }
    }
}
