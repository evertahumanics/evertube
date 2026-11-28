package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;
import java.util.ArrayList;
import java.util.List;

/**
 * evertube: the own-built glass navigation rail.
 *
 * Structure: root (animated width) → ScrollView → pill column. The scroll view
 * lets long section lists reach the entries below the fold, and the framework
 * scrolls it along as D-pad focus moves.
 *
 * Collapsed is the resting look — a narrow column of uniform pills, each the
 * icon stacked over its label. Focus or pointer hover sweeps the rail open to
 * the full-width column (icon + label side by side); leaving collapses it
 * again.
 *
 * Entry states are clearly separated:
 * - Hover/focus: the bright rounded glass sheet (plus a slight lift).
 * - Active (live section): quiet pill + accent stripe on the left edge and an
 *   accent label.
 * - Everything else: bare and dimmed.
 *
 * The width/shift sweep is driven manually per frame — deliberately not a
 * ValueAnimator, which devices with animation scale 0 would skip entirely.
 */
public class EvertubeRailView extends LinearLayout {
    public interface Listener {
        /** Focus landed on an entry — highlight only; content switches on activation. */
        void onSectionFocused(int adapterIndex, long sectionId);
        /** The user pressed OK / clicked an entry — switch and jump to content. */
        void onSectionActivated(int adapterIndex, long sectionId);
        /** The user pressed Back while the rail held focus. */
        void onBackRequested();
        /** The pointer entered or left the rail. */
        void onHoverStateChanged(boolean expanded);
    }

    private static class Entry {
        final int adapterIndex;
        final long id;
        final String title;
        final int iconResId;
        final String iconUrl;
        FrameLayout pill;
        View stripe;
        ImageView icon;
        TextView label;

        Entry(int adapterIndex, long id, String title, int iconResId, String iconUrl) {
            this.adapterIndex = adapterIndex;
            this.id = id;
            this.title = title;
            this.iconResId = iconResId;
            this.iconUrl = iconUrl;
        }
    }

    private static final int SWEEP_MS = 220;

    private final List<Entry> mEntries = new ArrayList<>();
    private final ScrollView mScroller;
    private final LinearLayout mColumn;
    private Listener mListener;
    private long mSelectedId = -1;
    private boolean mExpanded;
    private Drawable mFocusedBg;
    private Drawable mDefaultIcon;
    private int mAccentColor;
    private int mPrimaryColor;
    private float mUnselectedAlpha = 0.5f;

    private Choreographer.FrameCallback mSweepFrame;
    private int mSweepGeneration;

    public EvertubeRailView(Context context) {
        this(context, null);
    }

    public EvertubeRailView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public EvertubeRailView(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        setOrientation(VERTICAL);
        setHorizontalGravity(Gravity.CENTER_HORIZONTAL);

        mFocusedBg = ContextCompat.getDrawable(context, R.drawable.glass_rail_hover);
        mDefaultIcon = new ColorDrawable(ContextCompat.getColor(context, R.color.lb_grey));
        mAccentColor = ContextCompat.getColor(context, R.color.evertube_accent);
        mPrimaryColor = ContextCompat.getColor(context, R.color.evertube_text_primary);

        mColumn = new LinearLayout(context);
        mColumn.setOrientation(VERTICAL);
        mColumn.setGravity(Gravity.CENTER_HORIZONTAL);
        mColumn.setPaddingRelative(dp(10), 0, dp(10), dp(6));

        mScroller = new ScrollView(context);
        mScroller.setVerticalScrollBarEnabled(false);
        mScroller.setClipToPadding(false);
        mScroller.setClipChildren(false);
        mScroller.addView(mColumn, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // The focused pill lifts (scale) a few px past the column bounds —
        // clipping at any level would slice its rounded corners.
        mColumn.setClipChildren(false);
        mColumn.setClipToPadding(false);
        setClipChildren(false);
        addView(mScroller, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setOnHoverListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_HOVER_ENTER:
                case MotionEvent.ACTION_HOVER_MOVE:
                    setExpanded(true);
                    break;
                case MotionEvent.ACTION_HOVER_EXIT:
                    setExpanded(false);
                    break;
            }
            return false;
        });
    }

    public void setListener(Listener listener) {
        mListener = listener;
    }

    public void clearEntries() {
        mEntries.clear();
        mColumn.removeAllViews();
    }

    public void addEntry(int adapterIndex, long id, String title, int iconResId, String iconUrl) {
        for (Entry entry : mEntries) {
            if (entry.adapterIndex == adapterIndex) {
                return; // already there
            }
        }

        Entry entry = new Entry(adapterIndex, id, title, iconResId, iconUrl);
        mEntries.add(entry);
        mColumn.addView(createPill(entry));
        restyle();
    }

    public void setSelectedSection(long sectionId) {
        if (mSelectedId == sectionId) {
            return;
        }

        mSelectedId = sectionId;
        restyle();
    }

    public boolean hasFocusInside() {
        return hasFocus();
    }

    /** The pill of the given section, or null. Used to land focus on the
     *  current section when the user first steps into the rail. */
    public View getPillFor(long sectionId) {
        for (Entry entry : mEntries) {
            if (entry.pill != null && entry.id == sectionId) {
                return entry.pill;
            }
        }

        return null;
    }

    private View createPill(Entry entry) {
        Context context = getContext();

        FrameLayout pill = new FrameLayout(context);
        pill.setClickable(true);
        pill.setFocusable(true);
        pill.setLayoutParams(new LayoutParams(dp(72), dp(72)));

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPaddingRelative(dp(4), dp(10), dp(4), dp(10));
        content.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pill.addView(content);

        // Active-section marker: an accent stripe hugging the left edge.
        View stripe = new View(context);
        GradientDrawable stripeDrawable = new GradientDrawable();
        stripeDrawable.setColor(mAccentColor);
        stripeDrawable.setCornerRadius(dp(2));
        stripe.setBackground(stripeDrawable);
        stripe.setVisibility(GONE);
        FrameLayout.LayoutParams stripeParams = new FrameLayout.LayoutParams(
                dp(4), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START | Gravity.CENTER_VERTICAL);
        stripeParams.setMargins(dp(5), dp(12), 0, dp(12));
        stripe.setLayoutParams(stripeParams);
        pill.addView(stripe);

        ImageView icon = new ImageView(context);
        icon.setId(R.id.header_icon);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setLayoutParams(new LayoutParams(dp(26), dp(26)));
        content.addView(icon);

        TextView label = new TextView(context);
        label.setId(R.id.header_label);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        label.setMaxWidth(dp(64));
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setTextColor(mPrimaryColor);
        LayoutParams labelParams = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(6);
        labelParams.gravity = Gravity.CENTER_HORIZONTAL;
        label.setLayoutParams(labelParams);
        content.addView(label);

        pill.setOnFocusChangeListener((v, hasFocus) -> {
            // Hover cue: the focused entry lifts slightly — clearly separate
            // from the active section's accent stripe.
            v.animate().scaleX(hasFocus ? 1.06f : 1f)
                    .scaleY(hasFocus ? 1.06f : 1f)
                    .setDuration(120)
                    .start();

            if (hasFocus) {
                setExpanded(true);
            } else {
                // Focus moved within the rail fires loss-then-gain; collapse
                // only once it has fully left the rail.
                pill.post(() -> {
                    if (!hasFocusInside()) {
                        setExpanded(false);
                    }
                });
            }

            restyle();

            if (hasFocus && mListener != null) {
                mListener.onSectionFocused(entry.adapterIndex, entry.id);
            }
        });

        pill.setOnClickListener(v -> {
            if (mListener != null) {
                mListener.onSectionActivated(entry.adapterIndex, entry.id);
            }
        });

        pill.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_BACK
                    && mListener != null) {
                mListener.onBackRequested();
                return true;
            }
            return false;
        });

        entry.pill = pill;
        entry.stripe = stripe;
        entry.icon = icon;
        entry.label = label;
        applyComposition(pill, content, icon, label, mExpanded);
        bindEntry(entry);
        return pill;
    }

    private void bindEntry(Entry entry) {
        if (entry.icon != null) {
            if (entry.iconUrl != null) {
                Glide.with(getContext())
                        .load(entry.iconUrl)
                        .apply(ViewUtil.glideOptions().error(mDefaultIcon))
                        .into(entry.icon);
            } else {
                Drawable icon = entry.iconResId > 0
                        ? ContextCompat.getDrawable(getContext(), entry.iconResId)
                        : mDefaultIcon;
                entry.icon.setImageDrawable(icon);
            }
        }

        if (entry.label != null) {
            entry.label.setText(entry.title);
        }
    }

    private void setExpanded(boolean expanded) {
        if (mExpanded == expanded) {
            return;
        }

        mExpanded = expanded;

        for (Entry entry : mEntries) {
            if (entry.pill == null) {
                continue;
            }

            LinearLayout content = (LinearLayout) entry.pill.getChildAt(0);
            applyComposition(entry.pill, content, entry.icon, entry.label, expanded);
        }

        // Surfaces depend on the expanded state.
        restyle();

        if (mListener != null) {
            mListener.onHoverStateChanged(expanded);
        }
    }

    private void applyComposition(FrameLayout pill, LinearLayout content, ImageView icon,
            TextView label, boolean expanded) {
        if (expanded) {
            // Dense: tighter padding, smaller icon/label, slimmer pill.
            content.setOrientation(LinearLayout.HORIZONTAL);
            content.setGravity(Gravity.CENTER);
            content.setPaddingRelative(dp(10), dp(5), dp(10), dp(5));
            pill.setLayoutParams(new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));

            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(28), dp(28)));

            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            label.setMaxWidth(dp(200));
            label.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams labelParams = (LinearLayout.LayoutParams) label.getLayoutParams();
            labelParams.topMargin = 0;
            labelParams.setMarginStart(dp(8));
            labelParams.gravity = Gravity.CENTER_VERTICAL;
            label.setLayoutParams(labelParams);
        } else {
            content.setOrientation(LinearLayout.VERTICAL);
            content.setGravity(Gravity.CENTER);
            content.setPaddingRelative(dp(4), dp(10), dp(4), dp(10));
            pill.setLayoutParams(new LayoutParams(dp(72), dp(72)));

            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(26), dp(26)));

            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            label.setMaxWidth(dp(64));
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams labelParams = (LinearLayout.LayoutParams) label.getLayoutParams();
            labelParams.topMargin = dp(6);
            labelParams.setMarginStart(0);
            labelParams.gravity = Gravity.CENTER_HORIZONTAL;
            label.setLayoutParams(labelParams);
        }
    }

    private void restyle() {
        // Hover = the bright rounded sheet where focus sits (plus the lift).
        // Active = the live section, marked by the accent stripe and accent
        // label on a quiet glass pill — readable at rest AND still distinct
        // when the hover covers it.
        FrameLayout focused = findFocusedPill();

        for (Entry entry : mEntries) {
            if (entry.pill == null) {
                continue;
            }

            boolean isActive = entry.id == mSelectedId;
            entry.stripe.setVisibility(isActive ? VISIBLE : GONE);

            if (entry.pill == focused) {
                entry.pill.setBackground(mFocusedBg);
                entry.pill.setAlpha(1f);
                entry.label.setTextColor(isActive ? mAccentColor : mPrimaryColor);
            } else if (isActive) {
                entry.pill.setBackground(null);
                entry.pill.setAlpha(1f);
                entry.label.setTextColor(mAccentColor);
            } else {
                entry.pill.setBackground(null);
                entry.pill.setAlpha(mUnselectedAlpha);
                entry.label.setTextColor(mPrimaryColor);
            }
        }
    }

    private FrameLayout findFocusedPill() {
        for (Entry entry : mEntries) {
            if (entry.pill != null && entry.pill.hasFocus()) {
                return entry.pill;
            }
        }

        return null;
    }

    private int dp(int value) {
        float scale = getResources().getDisplayMetrics().density;
        return (int) (value * scale + 0.5f);
    }
}
