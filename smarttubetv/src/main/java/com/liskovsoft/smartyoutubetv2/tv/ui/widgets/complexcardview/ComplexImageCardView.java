package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.complexcardview;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.widget.ImageView.ScaleType;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.leanback.widget.ImageCardView;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class ComplexImageCardView extends ImageCardView {
    private ComplexImageView mComplexImageView;
    private TextView mCardTitle;
    private TextView mCardChannel;
    private TextView mCardMeta;
    private Handler mHandler;
    private boolean mIsCardTextAutoScrollEnabled;
    private boolean mIsBadgeEnabled;
    /** Glass scheme only: the hovered card becomes one full glass sheet. */
    private boolean mHovered;

    public ComplexImageCardView(Context context) {
        super(context);

        init();
    }

    public ComplexImageCardView(Context context, AttributeSet attrs) {
        super(context, attrs);

        init();
    }

    public ComplexImageCardView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        init();
    }

    private void init() {
        mComplexImageView = findViewById(R.id.main_image_wrapper);
        mHandler = new Handler(Looper.getMainLooper());

        // The card draws its own information area (title, channel, views/time),
        // so leanback's built-in title/content views are parked out of the way.
        setGone(R.id.title_text);
        setGone(R.id.content_text);

        mCardTitle = findViewById(R.id.card_title);
        mCardChannel = findViewById(R.id.card_channel);
        mCardMeta = findViewById(R.id.card_meta);

        setOnFocusChangeListener((v, hasFocus) -> updateThumbnailDecor(hasFocus));

        View menu = findViewById(R.id.card_menu);
        if (menu != null) {
            // Keep the existing long-press context menu as the menu's action.
            menu.setOnClickListener(v -> performLongClick());
        }

        // Rounded thumbnail + soft depth. Leanback's shadow overlay used to round
        // card corners; with shadows disabled we clip the thumbnail ourselves so
        // the image never spills past its border.
        applyRoundedThumbnail(true);

        // Cards show the glass edge from the start, not only once focused.
        updateThumbnailDecor(false);
    }

    private void setGone(int id) {
        View view = findViewById(id);
        if (view != null) {
            view.setVisibility(View.GONE);
        }
    }

    /** Binds the text-only information area (no avatars, per the card spec). */
    public void bindCardText(CharSequence title, CharSequence channel, CharSequence meta) {
        if (mCardTitle != null) {
            mCardTitle.setText(title);
        }
        if (mCardChannel != null) {
            mCardChannel.setText(channel);
            mCardChannel.setVisibility(channel == null || channel.length() == 0 ? View.GONE : View.VISIBLE);
        }
        if (mCardMeta != null) {
            mCardMeta.setText(meta);
            mCardMeta.setVisibility(meta == null || meta.length() == 0 ? View.GONE : View.VISIBLE);
        }
    }

    public void setCardTextColors(int titleColor, int channelColor, int metaColor) {
        if (mCardTitle != null) {
            mCardTitle.setTextColor(titleColor);
        }
        if (mCardChannel != null) {
            mCardChannel.setTextColor(channelColor);
        }
        if (mCardMeta != null) {
            mCardMeta.setTextColor(metaColor);
        }
    }

    /**
     * Overrides the layout's title size, in sp. Card flavors call this with
     * their own scale; 0 keeps the layout default.
     */
    public void setTitleTextSize(float sp) {
        if (mCardTitle != null && sp > 0f) {
            mCardTitle.setTextSize(sp);
        }
    }

    /** Same contract as {@link #setTitleTextSize(float)}, for the channel line. */
    public void setChannelTextSize(float sp) {
        if (mCardChannel != null && sp > 0f) {
            mCardChannel.setTextSize(sp);
        }
    }

    /** Same contract as {@link #setTitleTextSize(float)}, for the meta line. */
    public void setMetaTextSize(float sp) {
        if (mCardMeta != null && sp > 0f) {
            mCardMeta.setTextSize(sp);
        }
    }

    /**
     * Overrides the caption area height, in px, so compact flavors end the
     * card right below their text. 0 keeps the layout default (104dp).
     */
    public void setInfoFieldHeightPx(int px) {
        View infoField = findViewById(R.id.info_field);
        if (infoField != null && px > 0) {
            ViewGroup.LayoutParams lp = infoField.getLayoutParams();
            lp.height = px;
            infoField.setLayoutParams(lp);
        }
    }

    @Override
    public void setTitleText(CharSequence text) {
        // Route to the card's own title view; fall back while still constructing.
        if (mCardTitle != null) {
            mCardTitle.setText(text);
        } else {
            super.setTitleText(text);
        }
    }

    @Override
    public void setContentText(CharSequence text) {
        if (mCardChannel != null) {
            mCardChannel.setText(text);
        } else {
            super.setContentText(text);
        }
    }

    private void enableTitleAnimation(boolean enable) {
        enableTextAnimation(findViewById(R.id.title_text), enable);
    }

    private void enableContentAnimation(boolean enable) {
        enableTextAnimation(findViewById(R.id.content_text), enable);
    }

    private void enableTextAnimation(TextView view, boolean enable) {
        if (view == null) {
            return;
        }

        if (enable) {
            Runnable enableMarquee = () -> ViewUtil.enableMarquee(view);

            mHandler.postDelayed(enableMarquee, 1_000);

            view.setTag(enableMarquee);
        } else {
            if (view.getTag() instanceof Runnable) {
                mHandler.removeCallbacks((Runnable) view.getTag());
                view.setTag(null);
            }

            ViewUtil.disableMarquee(view);
        }
    }

    /**
     * Sets the badge text.
     */
    public void setBadgeText(String text) {
        if (mIsBadgeEnabled) {
            mComplexImageView.setBadgeText(text);
        }
    }

    public void setBadgeColor(int color) {
        mComplexImageView.setBadgeColor(color);
    }

    /**
     * Sets the progress.
     */
    public void setProgress(int percent) {
        mComplexImageView.setProgress(percent);
    }

    /**
     * Hover is the card's glass state: at rest only the thumbnail carries the
     * glass look, while the hovered card becomes one full glass sheet (image +
     * caption) with a single shadow around its silhouette.
     */
    private void updateThumbnailDecor(boolean focused) {
        if (mComplexImageView == null || Build.VERSION.SDK_INT < 23) {
            return;
        }

        if (!MainUIData.instance(getContext()).getColorScheme().isGlass) {
            return;
        }

        mHovered = focused;

        // Re-route the container background through the override: rest = clean,
        // hover = the border-less glass sheet wrapping thumbnail and caption.
        setBackground(null);
        // The thumbnail outline switches between floating (uniform) and fused
        // (top-rounded) with the hover state.
        mComplexImageView.invalidateOutline();

        // evertube: the thumbnail stays a plain image — the glass is only its
        // 3D border ring + edge lights (glass_thumbnail_border), clipped to
        // the rounded outline. Hover keeps the existing card-wide sheet.
        mComplexImageView.setForeground(focused ? null
                : ContextCompat.getDrawable(getContext(), R.drawable.glass_thumbnail_border));
    }


    /**
     * Rounds the thumbnail so it reads as part of the hovered card sheet: only
     * the top corners are rounded while hovered, where the image forms the
     * card's top edge; the bottom corners fuse into the caption. At rest — and
     * under other schemes — the thumbnail is a floating, fully rounded tile.
     */
    private void applyRoundedThumbnail(boolean enabled) {
        if (mComplexImageView == null) {
            return;
        }

        final boolean glass = isGlassScheme();
        final float radius = getResources().getDimension(R.dimen.evertube_card_corner_radius);

        mComplexImageView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                if (!glass || !mHovered) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                    return;
                }

                Path path = new Path();
                path.addRoundRect(
                        new RectF(0, 0, view.getWidth(), view.getHeight()),
                        new float[]{radius, radius, radius, radius, 0f, 0f, 0f, 0f},
                        Path.Direction.CW);
                outline.setConvexPath(path);
            }
        });
        mComplexImageView.setClipToOutline(enabled);
    }


    private boolean isGlassScheme() {
        try {
            Context context = getContext();
            return context != null && MainUIData.instance(context).getColorScheme().isGlass;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Guarantee a single surface behind the hovered glass card: presenters,
     * styles and leanback itself may all try to set a background, and any one
     * of them produces a panel behind the title block. Hovered cards land on
     * the border-less glass sheet; resting cards stay clean.
     */
    @Override
    public void setBackground(Drawable background) {
        super.setBackground(isGlassScheme() && mHovered ? glassCardDrawable() : background);
    }

    @Override
    public void setBackgroundColor(int color) {
        if (isGlassScheme()) {
            super.setBackground(mHovered ? glassCardDrawable() : null);
        } else {
            super.setBackgroundColor(color);
        }
    }

    private Drawable glassCardDrawable() {
        return ContextCompat.getDrawable(getContext(), R.drawable.glass_card_hover);
    }

    @Override
    public void setInfoAreaBackground(Drawable drawable) {
        super.setInfoAreaBackground(isGlassScheme() ? null : drawable);
    }

    @Override
    public void setInfoAreaBackgroundColor(int color) {
        super.setInfoAreaBackgroundColor(isGlassScheme() ? Color.TRANSPARENT : color);
    }

    @Override
    public void setSelected(boolean selected) {
        super.setSelected(selected);

        updateThumbnailDecor(selected);

        if (mIsCardTextAutoScrollEnabled) {
            enableTitleAnimation(selected);
            enableContentAnimation(selected);
        }

        enableVideoPreview(selected);
    }

    @Override
    public boolean performClick() {
        mComplexImageView.stopPlayback(true);

        return super.performClick();
    }

    @Override
    public boolean performLongClick() {
        mComplexImageView.stopPlayback(true);

        return super.performLongClick();
    }

    private void enableVideoPreview(boolean selected) {
        if (selected) {
            mComplexImageView.startPlayback();
        } else {
            mComplexImageView.stopPlayback();
        }
    }

    public void setPreview(Video video) {
        mComplexImageView.setPreview(video);
    }

    public void setMute(boolean muted) {
        mComplexImageView.setMute(muted);
    }

    public void setTitleLinesNum(int lines) {
        TextView titleView = findViewById(R.id.title_text);

        if (titleView == null || lines <= 0) {
            return;
        }

        titleView.setMaxLines(lines);
        titleView.setLines(lines);
    }

    public void setContentLinesNum(int lines) {
        TextView contentView = findViewById(R.id.content_text);

        if (contentView == null || lines <= 0) {
            return;
        }

        contentView.setMaxLines(lines);
        contentView.setLines(lines);
    }

    public void enableBadge(boolean enabled) {
        mIsBadgeEnabled = enabled;
    }

    public void enableTextAutoScroll(boolean enabled) {
        mIsCardTextAutoScrollEnabled = enabled;
    }

    public void setTextScrollSpeed(float speed) {
        ViewUtil.setTextScrollSpeed(findViewById(R.id.title_text), speed);
        ViewUtil.setTextScrollSpeed(findViewById(R.id.content_text), speed);
    }

    public void enableTitle(boolean enabled) {
        ViewUtil.enableView(findViewById(R.id.title_text), enabled);
    }

    public void enableContent(boolean enabled) {
        ViewUtil.enableView(findViewById(R.id.content_text), enabled);
    }

    /**
     * Enables or disables adjustment of view bounds on the main image.
     */
    @Override
    public void setMainImageAdjustViewBounds(boolean adjustViewBounds) {
        super.setMainImageAdjustViewBounds(adjustViewBounds);
        mComplexImageView.setMainImageAdjustViewBounds(adjustViewBounds);
    }

    /**
     * Sets the ScaleType of the main image.
     */
    @Override
    public void setMainImageScaleType(ScaleType scaleType) {
        super.setMainImageScaleType(scaleType);
        mComplexImageView.setMainImageScaleType(scaleType);
    }

    /**
     * Sets the layout dimensions of the ImageView.
     */
    @Override
    public void setMainImageDimensions(int width, int height) {
        super.setMainImageDimensions(width, height);
        mComplexImageView.setMainImageDimensions(width, height);
    }
}
