package com.liskovsoft.smartyoutubetv2.common.app.views;

import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerManager;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.listener.PlayerEventListener;

public interface PlaybackView extends PlayerManager {
    void showProgressBar(boolean show);

    /**
     * Tell the user that a loading spinner, caused by skipping an ad segment, means the skip is in progress
     */
    void showSkippingAds(boolean show);

    /**
     * Shows a short glass-styled notification over the player (e.g. an ad segment was skipped)
     */
    void showSkipMessage(String message);
}
