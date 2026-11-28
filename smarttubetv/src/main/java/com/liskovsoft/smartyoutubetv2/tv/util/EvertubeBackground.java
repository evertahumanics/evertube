package com.liskovsoft.smartyoutubetv2.tv.util;

import android.content.Context;
import android.graphics.drawable.Drawable;
import androidx.core.content.ContextCompat;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * evertube: resolves the user-picked background image for the glass scheme.
 * The default is the theme's own aurora window background.
 */
public final class EvertubeBackground {
    private EvertubeBackground() {}

    /** Resolves the preference id to its drawable (null-safe on failures). */
    public static Drawable resolve(Context context, int backgroundImage) {
        try {
            switch (backgroundImage) {
                case MainUIData.BACKGROUND_DEEP_SPACE:
                    return ContextCompat.getDrawable(context, R.drawable.evertube_bg_deep_space);
                case MainUIData.BACKGROUND_EMERALD:
                    return ContextCompat.getDrawable(context, R.drawable.evertube_bg_emerald);
                case MainUIData.BACKGROUND_DUSK:
                    return ContextCompat.getDrawable(context, R.drawable.evertube_bg_dusk);
                case MainUIData.BACKGROUND_GRAPHITE:
                    return ContextCompat.getDrawable(context, R.drawable.evertube_bg_graphite);
                default:
                    return ContextCompat.getDrawable(context, R.drawable.evertube_window_bg);
            }
        } catch (Exception e) {
            return null;
        }
    }
}
