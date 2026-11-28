package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass;

import android.content.Context;

import androidx.core.content.ContextCompat;
import androidx.leanback.widget.SearchBar;

import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * Restyles the leanback voice-search bar for the Liquid Glass scheme: a glass
 * pill instead of the opaque leanback capsule, and environment text colors.
 * No-op under every other color scheme.
 */
public final class GlassSearchBar {
    private GlassSearchBar() {
    }

    public static void apply(SearchBar searchBar) {
        if (searchBar == null) {
            return;
        }
        Context context = searchBar.getContext();
        if (!MainUIData.instance(context).getColorScheme().isGlass) {
            return;
        }

        searchBar.setBarBackgroundDrawable(
                ContextCompat.getDrawable(context, R.drawable.glass_pill));
        searchBar.setSearchBarColors(
                ContextCompat.getColor(context, R.color.evertube_text_primary),
                ContextCompat.getColor(context, R.color.evertube_text_primary),
                ContextCompat.getColor(context, R.color.evertube_text_muted),
                ContextCompat.getColor(context, R.color.evertube_text_secondary));
    }
}
