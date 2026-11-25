package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.request.RequestOptions;

/**
 * Loading backdrop for the player: the video's own thumbnail, blurred into a
 * soft liquid-glass field, shown until the first frames arrive.
 *
 * The blur is produced without any extra dependency: the bitmap is baked into a
 * tiny offscreen bitmap (two bilinear passes) and that is upscaled with
 * filtering at draw time, which reads as a heavy frosted blur. It is a static
 * bitmap, so painting costs a single filtered blit.
 */
public class GlassThumbnailBackdrop extends View {
    private static final int BASE_COLOR = Color.parseColor("#060A16");
    private static final long FADE_MS = 260L;
    /** Target width of the baked blur buffer; height follows the view ratio. */
    private static final int BLUR_WIDTH = 40;

    private final Paint mBitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint mScrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBasePaint = new Paint();
    private final Rect mDst = new Rect();

    private Bitmap mBlurred;
    private float mAlpha;
    private String mLoadedUrl;
    private Shader mScrim;
    private int mScrimHeight;

    public GlassThumbnailBackdrop(Context context) {
        super(context);
        init();
    }

    public GlassThumbnailBackdrop(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        mBasePaint.setColor(BASE_COLOR);
        setWillNotDraw(false);
        // Darkening veil: keeps controls readable over an arbitrary thumbnail.
        mScrimPaint.setColor(Color.parseColor("#73060A16"));
    }

    /** Loads and bakes the blurred field for the given thumbnail url. */
    public void setImageUrl(String url) {
        if (url == null || url.equals(mLoadedUrl)) {
            return;
        }

        mLoadedUrl = url;
        mAlpha = 0f;
        invalidate();

        Glide.with(getContext())
                .asBitmap()
                .load(url)
                .apply(RequestOptions.diskCacheStrategyOf(DiskCacheStrategy.ALL))
                .listener(new RequestListener<Bitmap>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                                Target<Bitmap> target, boolean isFirstResource) {
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(Bitmap resource, Object model, Target<Bitmap> target,
                                                   DataSource dataSource, boolean isFirstResource) {
                        bake(resource);
                        return true;
                    }
                })
                .submit();
    }

    private void bake(Bitmap source) {
        int w = Math.max(1, BLUR_WIDTH);
        int h = Math.max(1, Math.round(w * (float) source.getHeight() / source.getWidth()));

        Bitmap small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(small);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        Rect src = new Rect(0, 0, source.getWidth(), source.getHeight());
        canvas.drawBitmap(source, src, new Rect(0, 0, w, h), paint);

        mBlurred = small;

        ValueAnimator fade = ValueAnimator.ofFloat(0f, 1f);
        fade.setDuration(FADE_MS);
        fade.addUpdateListener(a -> {
            mAlpha = (float) a.getAnimatedValue();
            invalidate();
        });
        fade.start();
    }

    /** Fades the field away once the video is actually showing frames. */
    public void fadeOut() {
        if (mAlpha <= 0f) {
            setVisibility(GONE);
            return;
        }

        ValueAnimator fade = ValueAnimator.ofFloat(mAlpha, 0f);
        fade.setDuration(220L);
        fade.addUpdateListener(a -> {
            mAlpha = (float) a.getAnimatedValue();
            invalidate();
            if (mAlpha <= 0f) {
                setVisibility(GONE);
            }
        });
        fade.start();
    }

    /** Clears the field (called when playback takes over). */
    public void clear() {
        mLoadedUrl = null;
        mBlurred = null;
        mAlpha = 0f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        canvas.drawRect(0, 0, w, h, mBasePaint);

        if (mBlurred == null || mAlpha <= 0f) {
            return;
        }

        mDst.set(0, 0, w, h);
        mBitmapPaint.setAlpha((int) (mAlpha * 255));
        canvas.drawBitmap(mBlurred, null, mDst, mBitmapPaint);

        // Vertical scrim: darker at the edges, so the spinner and OSD stay legible.
        if (mScrim == null || mScrimHeight != h) {
            mScrim = new LinearGradient(0, 0, 0, h,
                    new int[]{0xB3060A16, 0x73060A16, 0xCC060A16},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            mScrimPaint.setShader(mScrim);
            mScrimHeight = h;
        }

        mScrimPaint.setAlpha((int) (mAlpha * 210));
        canvas.drawRect(0, 0, w, h, mScrimPaint);
    }
}