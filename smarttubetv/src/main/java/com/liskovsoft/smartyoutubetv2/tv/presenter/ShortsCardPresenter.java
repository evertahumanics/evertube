package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.content.Context;
import android.util.Pair;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.GridFragmentHelper;

public class ShortsCardPresenter extends VideoCardPresenter {
    @Override
    protected Pair<Integer, Integer> getCardDimensPx(Context context) {
        return GridFragmentHelper.getCardDimensPx(context, R.dimen.shorts_card_width, R.dimen.shorts_card_height, MainUIData.instance(context).getVideoGridScale());
    }

    /** Shorts cards are narrow: title 13sp, channel 10sp, meta 9sp. */
    @Override
    protected float getTitleTextSize(Context context) {
        return 13f;
    }

    @Override
    protected float getChannelTextSize(Context context) {
        return 10f;
    }

    @Override
    protected float getMetaTextSize(Context context) {
        return 9f;
    }

    /**
     * The caption hugs its text stack (2-line 13sp title + 10sp channel +
     * 9sp meta + gaps + padding) instead of the 104dp default, so the card
     * ends right below the meta line.
     */
    @Override
    protected int getInfoFieldHeightPx(Context context) {
        return (int) (context.getResources().getDisplayMetrics().density * 78f);
    }
}
