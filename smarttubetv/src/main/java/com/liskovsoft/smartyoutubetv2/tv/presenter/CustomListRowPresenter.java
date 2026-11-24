package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.content.Context;

import androidx.leanback.widget.ListRowPresenter;

import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class CustomListRowPresenter extends ListRowPresenter {
    public CustomListRowPresenter() {
        this(null);
    }

    public CustomListRowPresenter(Context context) {
        super(ViewUtil.FOCUS_ZOOM_FACTOR, ViewUtil.FOCUS_DIMMER_ENABLED);
        setSelectEffectEnabled(ViewUtil.ROW_SELECT_EFFECT_ENABLED);

        // Liquid Glass cards are a flat translucent surface: leanback's drop
        // shadow would paint a grey halo behind them, including behind the
        // title block, which has no card surface of its own.
        if (context != null && MainUIData.instance(context).getColorScheme().isGlass) {
            setShadowEnabled(false);
        }
    }
}
