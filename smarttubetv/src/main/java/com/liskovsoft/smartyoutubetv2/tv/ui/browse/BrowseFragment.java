package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.Choreographer;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.leanback.app.BrowseSupportFragment;
import androidx.leanback.widget.BrowseFrameLayout;
import androidx.leanback.app.HeadersSupportFragment;
import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.HeaderItem;
import androidx.leanback.widget.ListRowPresenter;
import androidx.leanback.widget.PageRow;
import androidx.leanback.widget.Presenter;
import androidx.leanback.widget.PresenterSelector;
import androidx.leanback.widget.TitleHelper;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.ErrorFragmentData;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SplashPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView;
import com.liskovsoft.smartyoutubetv2.common.misc.CrashRestorer;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.IconHeaderItemPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.dialog.ErrorDialogFragment;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.headers.ExtendedHeadersSupportFragment;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.misc.ProgressBarManager;
import com.liskovsoft.smartyoutubetv2.tv.util.EvertubeBackground;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass.EvertubeRailView;

import java.util.HashMap;
import java.util.Map;

/*
 * Main class to show BrowseFragment with header and rows of videos
 */
public class BrowseFragment extends BrowseSupportFragment implements BrowseView {
    private static final String TAG = BrowseFragment.class.getSimpleName();
    private ArrayObjectAdapter mSectionRowAdapter;
    private BrowsePresenter mBrowsePresenter;
    private Map<Integer, BrowseSection> mSections;
    private BrowseSectionFragmentFactory mSectionFragmentFactory;
    private Handler mHandler;
    private ProgressBarManager mProgressBarManager;
    private boolean mIsFragmentCreated;
    private boolean mFocusOnContent;
    private CrashRestorer mCrashRestorer;

    // evertube: own glass navigation rail — collapsed (icon over label) is the
    // resting look; only the pointer sweeps it open. Leanback's headers stay
    // disabled in this scheme, so nothing fights the rail over margins.
    private static final int RAIL_ANIM_MS = 220;
    private EvertubeRailView mRail;
    private View mScaleFrame;
    private Choreographer.FrameCallback mSweepFrame;
    private int mSweepGeneration;
    private int mRailExpandedWidth;
    private int mRailCollapsedWidth;
    private int mRailShift;
    private int mRowsCollapsedMargin;
    private boolean mRailReady;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(null);

        if (getContext() == null) {
            return;
        }
        
        mCrashRestorer = new CrashRestorer(getContext(), savedInstanceState);
        mIsFragmentCreated = true;

        mSections = new HashMap<>();
        mHandler = new Handler();
        mBrowsePresenter = BrowsePresenter.instance(getContext());
        mBrowsePresenter.setView(this);
        mProgressBarManager = new ProgressBarManager();

        setupAdapter();
        setupFragmentFactory();
        setupUi();

        enableMainFragmentScaling(false);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        // Called when the activity is paused
        mCrashRestorer.persistHeaderIndex(outState, getSelectedPosition());
        mCrashRestorer.persistVideo(outState, mBrowsePresenter.getCurrentVideo());
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View root = super.onCreateView(inflater, container, savedInstanceState);

        mProgressBarManager.setRootView((ViewGroup) root);
        setupRail(root);
        applyBackground(root);

        return root;
    }

    @Override
    public void onActivityCreated(Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        // Re-apply after leanback finished its setup: the headers child
        // fragment view exists by now, the rows margin needs our value again.
        setupRail(getView());
        hideGhostHeaders();
        applyRailSweep(false, false);

        setupEventListeners();

        prepareEntranceTransition();

        mBrowsePresenter.onViewInitialized();

        // Restore state after crash
        mCrashRestorer.restoreHeader((idx, video) -> {
            selectSection(idx, true);
            selectSectionItem(video);
        });
        mCrashRestorer.restorePlayback();
    }

    @Override
    public HeadersSupportFragment onCreateHeadersSupportFragment() {
        return new ExtendedHeadersSupportFragment();
    }

    private void setupEventListeners() {
        getHeadersSupportFragment().setOnHeaderClickedListener(
                (viewHolder, row) -> {
                    long headerId = row.getHeaderItem().getId();
                    int newPosition = indexOf(headerId);

                    if (getHeadersSupportFragment().getSelectedPosition() != newPosition) {
                        // touch screen support
                        getHeadersSupportFragment().setSelectedPosition(newPosition);
                    } else {
                        // update section when clicked or pressed
                        mBrowsePresenter.onSectionFocused((int) headerId);
                        startHeadersTransitionSafe(false);
                    }
                }
        );

        ((ExtendedHeadersSupportFragment) getHeadersSupportFragment()).setOnHeaderLongPressedListener(
                (viewHolder, row) -> {
                    long headerId = row.getHeaderItem().getId();

                    mBrowsePresenter.onSectionLongPressed((int) headerId);
                }
        );

        setOnSearchClickedListener(view -> SearchPresenter.instance(getContext()).startSearch(null));
    }

    private void setupFragmentFactory() {
        mSectionFragmentFactory = new BrowseSectionFragmentFactory(
                (row) -> {
                    focusOnContentIfNeeded();
                    mBrowsePresenter.onSectionFocused(getSelectedHeaderId());
                }
        );

        getMainFragmentRegistry().registerFragment(PageRow.class, mSectionFragmentFactory);
    }

    private int indexOf(long headerId) {
        for (int i = 0; i < mSectionRowAdapter.size(); i++) {
            PageRow row = (PageRow) mSectionRowAdapter.get(i);
            HeaderItem header = row.getHeaderItem();
            if (header.getId() == headerId) {
                return i;
            }
        }

        return 0;
    }

    private void setupAdapter() {
        // Map category results from the database to ListRow objects.
        // This Adapter is used to render the MainFragment sidebar labels.
        mSectionRowAdapter = new ArrayObjectAdapter(new ListRowPresenter());
        setAdapter(mSectionRowAdapter);
    }

    private void setupUi() {
        if (getContext() == null) {
            return;
        }

        setHeadersState(HEADERS_ENABLED);
        setHeadersTransitionOnBackEnabled(true);

        // evertube: with the glass scheme the own rail is the visible sidebar;
        // freeze leanback's headers engine in the shown state.
        if (isGlassScheme()) {
            setHeadersAlwaysShown(true);
        }

        int brandColorRes = Helpers.getThemeAttr(getContext(), R.attr.brandColor);
        int brandAccentColorRes = Helpers.getThemeAttr(getContext(), R.attr.brandAccentColor);

        updateBadge();

        // This title replaces badge in case one is null
        //setTitle(getString(R.string.browse_title));

        // Set fastLane (or headers) background color
        setBrandColor(ContextCompat.getColor(getContext(), brandColorRes));

        // Set search icon color.
        setSearchAffordanceColor(ContextCompat.getColor(getContext(), brandAccentColorRes));

        setHeaderPresenterSelector(new PresenterSelector() {
            private final Map<Integer, Presenter> mPresenterMap = new HashMap<>();

            @Override
            public Presenter getPresenter(Object o) {
                Presenter presenter = mPresenterMap.get(o.hashCode());

                if (presenter == null) {
                    presenter = new IconHeaderItemPresenter(getHeaderResId(o), getIconUrl(o));
                    mPresenterMap.put(o.hashCode(), presenter);
                }

                return presenter;
            }

            private int getHeaderResId(Object o) {
                if (o instanceof PageRow) {
                    return ((SectionHeaderItem) ((PageRow) o).getHeaderItem()).getResId();
                }

                return -1;
            }

            private String getIconUrl(Object o) {
                if (o instanceof PageRow) {
                    return ((SectionHeaderItem) ((PageRow) o).getHeaderItem()).getIconUrl();
                }

                return null;
            }
        });
    }

    private int getSelectedHeaderId() {
        int position = getSelectedPosition();

        // Nothing is selected yet while the first rows are being built (position is
        // -1 and the adapter may still be empty); indexing then threw
        // ArrayIndexOutOfBoundsException and killed the browse screen on startup.
        if (position < 0 || position >= mSectionRowAdapter.size()) {
            return -1;
        }

        Object row = mSectionRowAdapter.get(position);

        if (!(row instanceof PageRow)) {
            return -1;
        }

        return (int) ((PageRow) row).getHeaderItem().getId();
    }
    
    public void updateErrorIfEmpty(ErrorFragmentData data) {
        mHandler.postDelayed(() -> showErrorIfEmpty(data), 500); // need delay because header may be not updated
    }

    @Override
    public void showError(ErrorFragmentData data) {
        replaceMainFragment(new ErrorDialogFragment(data));
    }

    private void showErrorIfEmpty(ErrorFragmentData data) {
        if (isEmpty()) {
            replaceMainFragment(new ErrorDialogFragment(data));
        }
    }

    private void replaceMainFragment(Fragment fragment) {
        //Object mainFragment = Helpers.getField(this,"mMainFragment");
        Fragment mainFragment = getMainFragment();

        if (mainFragment != null && fragment != null && mainFragment != fragment) {
            Helpers.setField(this, "mMainFragment", fragment);

            FragmentTransaction ft = getChildFragmentManager().beginTransaction();
            ft.replace(R.id.scale_frame, fragment);
            //mFocusOnContent = !isShowingHeaders(); // Fix focus lost when error fragment shown and sidebar is hidden
            mFocusOnContent = hasFocus(); // Maintain focus
            ft.runOnCommit(this::focusOnContentIfNeeded);
            ft.commitAllowingStateLoss(); // FIX: "Can not perform this action after onSaveInstanceState"
        }
    }

    @Override
    public void addSection(int index, BrowseSection section) {
        if (section == null) {
            return;
        }

        if (mSections.get(section.getId()) != null && (index == -1 || indexOf(section.getId()) == index)) {
            return;
        }

        removeSection(section);

        mSections.put(section.getId(), section);
        createHeader(index, section);
        syncRailSections();
    }

    @Override
    public void removeSection(BrowseSection section) {
        if (section == null) {
            return;
        }

        mSections.remove(section.getId());
        removeHeader(section);
        syncRailSections();
    }

    @Override
    public void removeAllSections() {
        mSections.clear();
        mSectionRowAdapter.clear();
        syncRailSections();
    }

    @Override
    public void updateSection(VideoGroup group) {
        restoreMainFragment();

        mSectionFragmentFactory.updateCurrentFragment(group);

        fixInvisibleSearchOrb();
    }

    @Override
    public void updateSection(SettingsGroup group) {
        restoreMainFragment();

        mSectionFragmentFactory.updateCurrentFragment(group);
    }

    @Override
    public void selectSection(int index, boolean focusOnContent) {
        if (index >= 0 && mSectionRowAdapter.size() > 0) {
            mFocusOnContent = focusOnContent; // focus after header transition

            // Fix refresh current section
            if (getSelectedPosition() == index) {
                // update section manually
                // headers transition event not fired on the same index
                focusOnContentIfNeeded();
                mBrowsePresenter.onSectionFocused(getSelectedHeaderId());
            }

            // Need select again if current header is removed previously (can't check for it right now)
            // Fallback to the last section if index above size
            int clamped = index < mSectionRowAdapter.size() ? index : mSectionRowAdapter.size() - 1;
            Log.d(TAG, "selectSection: " + clamped + " focusOnContent=" + focusOnContent);
            setSelectedPosition(clamped, false);

            // evertube: keep the own rail highlight on the selected section.
            if (mRailReady && clamped >= 0 && clamped < mSectionRowAdapter.size()) {
                mRail.setSelectedSection(((SectionHeaderItem) ((PageRow) mSectionRowAdapter.get(clamped)).getHeaderItem()).getId());
            }
        }
    }

    @Override
    public void focusOnContent() {
        startHeadersTransitionSafe(false);
        if (getMainFragment() != null && getMainFragment().getView() != null) {
            getMainFragment().getView().requestFocus();
        }
    }

    /**
     * Usually called after header transition or fragment transaction
     */
    private void focusOnContentIfNeeded() {
        if (mFocusOnContent) {
            focusOnContent();
            mFocusOnContent = false;
        }
    }

    private boolean hasFocus() {
        if (getMainFragment() == null || getMainFragment().getView() == null) {
            return false;
        }

        return getMainFragment().getView().hasFocus();
    }

    @Override
    public void selectSectionItem(int index) {
        if (index >= 0) {
            mSectionFragmentFactory.setCurrentFragmentItemIndex(index);
        }
    }

    @Override
    public void selectSectionItem(Video item) {
        if (item != null) {
            mSectionFragmentFactory.selectCurrentFragmentItem(item);
        }
    }

    /**
     * Fix: IllegalStateException: "Can not perform this action after onSaveInstanceState"
     */
    private void startHeadersTransitionSafe(boolean withHeaders) {
        // Fix: IllegalStateException: "Can not perform this action after onSaveInstanceState"
        if (!Utils.checkActivity(getActivity())) {
            return;
        }

        try {
            startHeadersTransition(withHeaders);
        } catch (IllegalStateException e) {
            // NOP
        }
    }

    /**
     * Restore after the error fragment
     */
    private void restoreMainFragment() {
        Fragment currentFragment = mSectionFragmentFactory.getCurrentFragment();

        if (currentFragment != null) {
            replaceMainFragment(currentFragment);
        }
    }

    private void createHeader(int index, BrowseSection header) {
        HeaderItem headerItem = new SectionHeaderItem(header);

        PageRow pageRow = new PageRow(headerItem);
        if (index == -1 || mSectionRowAdapter.size() < index) {
            mSectionRowAdapter.add(pageRow); // add to the end
        } else {
            mSectionRowAdapter.add(index, pageRow);
        }
    }

    private void removeHeader(BrowseSection header) {
        Object foundHeader = null;

        for (Object item : mSectionRowAdapter.unmodifiableList()) {
            if (((PageRow) item).getHeaderItem().getId() == header.getId()) {
                foundHeader = item;
                break;
            }
        }

        if (foundHeader != null) {
            mSectionRowAdapter.remove(foundHeader);
        }
    }

    @Override
    public void clearSection(BrowseSection section) {
        mSectionFragmentFactory.clearCurrentFragment();
    }

    @Override
    public void onDestroyView() {
        mSectionFragmentFactory.cleanup();

        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        mBrowsePresenter.onViewDestroyed();
    }

    @Override
    public void onPause() {
        super.onPause();

        if (!mIsFragmentCreated) {
            mBrowsePresenter.onViewPaused();
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        if (!mIsFragmentCreated) {
            mBrowsePresenter.onViewResumed();
        }

        mIsFragmentCreated = false;
    }

    private boolean isGlassScheme() {
        Context context = getContext();
        return context != null && MainUIData.instance(context).getColorScheme().isGlass;
    }

    /** evertube: paints the user-picked background image over the theme's one
     * (glass scheme only — other schemes keep their own solid colors). */
    private void applyBackground(View root) {
        if (root == null || !isGlassScheme()) {
            return;
        }

        Drawable background = EvertubeBackground.resolve(
                getContext(), MainUIData.instance(getContext()).getBackgroundImage());

        if (background != null) {
            root.setBackground(background);
        }
    }

    @Override
    public void updateBackgroundImage() {
        if (getView() != null) {
            applyBackground(getView());
        }
    }

    /**
     * evertube: builds the own glass navigation rail and plants it left of the
     * rows. Collapsed (icon over label) is the resting look; only the pointer
     * sweeps it open (icon beside label) and the rows dock follows in
     * lock-step. Section selection is driven through
     * {@link #selectSection(int, boolean)}.
     */
    private void setupRail(View root) {
        if (mRailReady) {
            return;
        }

        Context context = getContext();

        if (context == null || root == null || !isGlassScheme()) {
            return;
        }

        mScaleFrame = root.findViewById(R.id.scale_frame);
        View browseFrame = root.findViewById(R.id.browse_frame);

        if (mScaleFrame == null || browseFrame == null) {
            return;
        }

        Resources res = context.getResources();
        mRailExpandedWidth = res.getDimensionPixelSize(R.dimen.lb_browse_headers_width);
        mRailCollapsedWidth = res.getDimensionPixelSize(R.dimen.evertube_rail_collapsed_width);

        // The glass theme pins the rows dock at the collapsed margin, and
        // leanback keeps writing exactly that value on every section swap. The
        // expanded "push" is therefore done with a translation — a property
        // leanback never touches — so nobody ever fights over the layout.
        TypedArray ta = context.obtainStyledAttributes(R.styleable.LeanbackTheme);
        mRowsCollapsedMargin = (int) ta.getDimension(
                R.styleable.LeanbackTheme_browseRowsMarginStart,
                res.getDimensionPixelSize(R.dimen.lb_browse_rows_margin_start));
        ta.recycle();
        mRailShift = mRailExpandedWidth - mRailCollapsedWidth;

        mRail = new EvertubeRailView(context);
        mRail.setListener(new EvertubeRailView.Listener() {
            @Override
            public void onSectionFocused(int adapterIndex, long sectionId) {
                // Highlight only — the content switches on activation (OK/click).
                Log.d(TAG, "Rail: focused section idx=" + adapterIndex + " id=" + sectionId);
            }

            @Override
            public void onSectionActivated(int adapterIndex, long sectionId) {
                Log.d(TAG, "Rail: activated section idx=" + adapterIndex + " id=" + sectionId);
                selectSection(adapterIndex, true);
            }

            @Override
            public void onBackRequested() {
                Log.d(TAG, "Rail: back requested");
                focusOnContent();
            }

            @Override
            public void onHoverStateChanged(boolean expanded) {
                Log.d(TAG, "Rail: hover expanded=" + expanded);
                applyRailSweep(expanded, true);
            }
        });

        // Keep the entries clear of the title dock (search/account orbs).
        mRail.setPaddingRelative(0, res.getDimensionPixelSize(R.dimen.evertube_rail_padding_top), 0, 0);
        FrameLayout.LayoutParams railParams = new FrameLayout.LayoutParams(
                mRailCollapsedWidth, FrameLayout.LayoutParams.MATCH_PARENT);
        railParams.gravity = Gravity.START;
        mRail.setLayoutParams(railParams);
        ((ViewGroup) browseFrame).addView(mRail);

        // evertube: leanback's headers drive the section machinery (the app is
        // built around PageRow + enabled headers), so they stay enabled but are
        // rendered invisible — the own rail is the visible surface.
        hideGhostHeaders();

        // Park the rows dock at the collapsed margin once; leanback keeps
        // writing the same value, so the margin is never contended.
        setRowsMargin(mRowsCollapsedMargin);

        // evertube: leanback's focus search pins LEFT on the rows while its
        // (now invisible) headers are "shown", and routes DOWN from the title
        // into the ghost grid — neither can ever render. Let the default
        // search handle those two moves so they reach the own rail instead.
        BrowseFrameLayout browseFrameLayout = (BrowseFrameLayout) root.findViewById(R.id.browse_frame);
        final BrowseFrameLayout.OnFocusSearchListener leanbackSearch =
                browseFrameLayout.getOnFocusSearchListener();
        browseFrameLayout.setOnFocusSearchListener((focused, direction) -> {
            View titleView = getTitleView();

            if (direction == View.FOCUS_LEFT && (mRail == null || !mRail.hasFocusInside())) {
                // Stepping into the rail always lands on the CURRENT section's
                // entry — never on whichever pill happens to be nearest.
                if (mSectionRowAdapter.size() > 0 && getSelectedPosition() >= 0) {
                    View current = mRail.getPillFor(getSelectedHeaderId());
                    if (current != null) {
                        return current;
                    }
                }
                return null; // default search (nothing selected yet)
            }

            if (direction == View.FOCUS_DOWN && titleView != null && titleView.hasFocus()) {
                return null; // default search → rail / rows, not the ghost
            }

            // Leanback's own listener pins DOWN/UP while its headers are
            // "shown" (always, here) — bypass it so focus walks the pills.
            if (mRail != null && mRail.hasFocusInside()
                    && (direction == View.FOCUS_DOWN || direction == View.FOCUS_UP)) {
                return null;
            }

            return leanbackSearch != null ? leanbackSearch.onFocusSearch(focused, direction) : null;
        });

        mRailReady = true;
        applyRailSweep(false, false);
        syncRailSections();
    }

    private void hideGhostHeaders() {
        // INVISIBLE keeps the section machinery alive (selection updates are
        // programmatic) while pulling the whole ghost subtree out of painting
        // and out of the focus search — the own rail is the only focusable
        // surface on the left.
        View dock = getView() != null ? getView().findViewById(R.id.browse_headers_dock) : null;
        if (dock != null) {
            dock.setAlpha(0f);
            dock.setVisibility(View.INVISIBLE);
            dock.setClickable(false);
        }

        HeadersSupportFragment headersFragment = getHeadersSupportFragment();
        if (headersFragment != null && headersFragment.getView() != null) {
            headersFragment.getView().setVisibility(View.INVISIBLE);
        }
    }

    private void applyRailSweep(boolean expanded, boolean animate) {
        if (!mRailReady || mRail == null || mScaleFrame == null) {
            return;
        }

        int targetWidth = expanded ? mRailExpandedWidth : mRailCollapsedWidth;
        float targetShift = expanded ? mRailShift : 0f;

        // Supersede any running sweep (generation bump invalidates its frames).
        mSweepGeneration++;
        if (mSweepFrame != null) {
            Choreographer.getInstance().removeFrameCallback(mSweepFrame);
            mSweepFrame = null;
        }

        int fromWidth = mRail.getLayoutParams().width;
        float fromShift = mScaleFrame.getTranslationX();

        if (!animate || (fromWidth == targetWidth && fromShift == targetShift)) {
            setRailWidth(targetWidth);
            mScaleFrame.setTranslationX(targetShift);
            return;
        }

        // Drive the sweep manually per frame — a ValueAnimator here would be
        // skipped entirely on devices with animation scale 0.
        final int gen = mSweepGeneration;
        final int startWidth = fromWidth;
        final float startShift = fromShift;
        final long startTime = SystemClock.uptimeMillis();
        final Choreographer choreographer = Choreographer.getInstance();

        mSweepFrame = frame -> {
            if (gen != mSweepGeneration) {
                return; // superseded by a newer sweep
            }

            float fraction = Math.min(1f,
                    (SystemClock.uptimeMillis() - startTime) / (float) RAIL_ANIM_MS);
            fraction = 1f - (1f - fraction) * (1f - fraction); // ease-out

            setRailWidth(Math.round(startWidth + (targetWidth - startWidth) * fraction));
            mScaleFrame.setTranslationX(startShift + (targetShift - startShift) * fraction);

            if (fraction < 1f) {
                choreographer.postFrameCallback(mSweepFrame);
            } else {
                mSweepFrame = null;
            }
        };

        choreographer.postFrameCallback(mSweepFrame);
    }

    private void setRailWidth(int width) {
        if (mRail == null || mRail.getLayoutParams().width == width) {
            return;
        }

        mRail.getLayoutParams().width = width;
        mRail.setLayoutParams(mRail.getLayoutParams());
    }

    private void setRowsMargin(int marginStart) {
        if (mScaleFrame == null) {
            return;
        }

        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) mScaleFrame.getLayoutParams();

        if (lp.getMarginStart() == marginStart) {
            return;
        }

        lp.setMarginStart(marginStart);
        mScaleFrame.setLayoutParams(lp);
    }

    /** Feeds the rail with the current sections and syncs the highlight. */
    private void syncRailSections() {
        if (!mRailReady || mRail == null) {
            return;
        }

        mRail.clearEntries();

        for (int i = 0; i < mSectionRowAdapter.size(); i++) {
            Object row = mSectionRowAdapter.get(i);

            if (row instanceof PageRow) {
                SectionHeaderItem header = (SectionHeaderItem) ((PageRow) row).getHeaderItem();
                mRail.addEntry(i, header.getId(), header.getName(), header.getResId(), header.getIconUrl());
            }
        }

        // getSelectedHeaderId() indexes the adapter, so both the adapter and
        // the selection must be live before consulting it.
        if (mSectionRowAdapter.size() > 0 && getSelectedPosition() >= 0) {
            mRail.setSelectedSection(getSelectedHeaderId());
        }
    }

    /**
     * Fix suddenly invisible search orb<br/>
     * Could happen on topmost category when the page partially scrolled<br/>
     * More info: {@link TitleHelper}
     */
    private void fixInvisibleSearchOrb() {
        if (isShowingTitle() && getTitleView() != null && getTitleView().getVisibility() != View.VISIBLE) {
            getTitleView().setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void showProgressBar(boolean show) {
        Runnable callback;

        if (show) {
            callback = mProgressBarManager::show;
        } else {
            callback = mProgressBarManager::hide;
        }

        // Essential. Need to run on the main thread.
        new Handler(Looper.getMainLooper()).post(callback);
    }

    @Override
    public boolean isProgressBarShowing() {
        return mProgressBarManager.isShowing();
    }

    @Override
    public boolean isEmpty() {
        return mSectionFragmentFactory == null || mSectionFragmentFactory.isEmpty();
    }

    @Override
    public void updateBadge() {
        if (getContext() == null) {
            return;
        }

        SplashPresenter splashPresenter = SplashPresenter.instance(getContext());

        if (splashPresenter == null) {
            return;
        }

        int appLogoRes = Helpers.getThemeAttr(getContext(), R.attr.appLogo);

        Drawable bridgeIcon = Utils.getDrawable(getContext(), splashPresenter.getBridgePackageName(), "app_icon");

        // Top right corner logo
        setBadgeDrawable(bridgeIcon != null ? bridgeIcon : appLogoRes > 0 ? ContextCompat.getDrawable(getContext(), appLogoRes) : null);
    }
}
