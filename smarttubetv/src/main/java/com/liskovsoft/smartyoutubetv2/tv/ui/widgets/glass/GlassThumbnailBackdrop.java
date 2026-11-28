package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Loading backdrop for the player: the video's own thumbnail stays sharp and
 * readable, wearing only a 20%-opacity frost layer (glassmorphism done the
 * normal way), with the liquid-glass comet spinner on top while the stream is
 * being opened.
 *
 * The frost layer is a real blur: the thumbnail is downscaled, a stack blur
 * (gaussian approximation) smooths it, and that soft layer is drawn over the
 * sharp one at fixed low opacity — never pixelated, because the blur lives on
 * a small bitmap and the sharp one carries the detail.
 *
 * The thumbnail is fetched and decoded manually (plain HTTP + BitmapFactory on
 * a background thread) instead of through an image loader: the whole pipeline
 * is three URLs deep with per-attempt logging, so a failure can never be
 * silent.
 */
public class GlassThumbnailBackdrop extends FrameLayout {
    private static final String TAG = GlassThumbnailBackdrop.class.getSimpleName();
    private static final int BASE_COLOR = Color.parseColor("#060A16");
    private static final long FADE_MS = 260L;
    /** Decode target: anything wider is sampled down before decode. */
    private static final int DECODE_WIDTH = 720;
    /** Width of the frost buffer — enough that the upscale stays smooth. */
    private static final int BLUR_WIDTH = 240;
    /** How much of the frost layer shows over the sharp thumbnail. */
    private static final float FROST_ALPHA = 0.2f;

    private final Paint mBitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint mFrostPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint mScrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBasePaint = new Paint();
    private final Rect mDst = new Rect();
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();

    private Bitmap mSharp;
    private Bitmap mFrost;
    private String mLoadedUrl;
    private Shader mScrim;
    private int mScrimHeight;
    private View mSpinner;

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

    /** Adds the spinner once the view is inside the window. */
    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();

        if (mSpinner == null) {
            float density = getResources().getDisplayMetrics().density;

            // Liquid glass spinner: comet arc over a faint glass ring.
            // NOTE: no setVisible() here — at creation the window is not
            // attached yet (GONE), which froze the comet forever on
            // API < 24. The drawable auto-starts; showLoadingBackdrop
            // restarts it explicitly when the backdrop shows.
            View spinner = new View(getContext());
            GlassSpinnerDrawable drawable = new GlassSpinnerDrawable(64f, density);
            spinner.setBackground(drawable);
            mSpinner = spinner;

            // Frosted glass puck: the droplet of thick glass holding the arc.
            FrameLayout puck = new FrameLayout(getContext());
            puck.setBackgroundResource(R.drawable.glass_spinner_disc);
            int pad = (int) (density * 26f);
            puck.setPadding(pad, pad, pad, pad);
            puck.addView(spinner, new FrameLayout.LayoutParams(
                    (int) (density * 64f), (int) (density * 64f)));
            addView(puck, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }
    }

    /**
     * Loads and bakes the frost layer. The urls are tried in order until one
     * decodes; every attempt is logged.
     */
    public void setImageUrls(String... urls) {
        if (urls == null || urls.length == 0) {
            return;
        }
        StringBuilder signature = new StringBuilder();
        for (String u : urls) {
            signature.append(u == null ? "null" : u).append('|');
        }
        if (signature.toString().equals(mLoadedUrl)) {
            return;
        }
        mLoadedUrl = signature.toString();
        invalidate();

        mExecutor.execute(() -> {
            for (String url : urls) {
                if (url == null) {
                    continue;
                }
                Bitmap bitmap = downloadAndDecode(url);
                if (bitmap == null) {
                    Log.e(TAG, "Thumbnail decode failed: " + url);
                    continue;
                }
                Log.d(TAG, "Thumbnail loaded, baking the frost: " + url);
                Bitmap finalBitmap = bitmap;
                mMainHandler.post(() -> bake(finalBitmap));
                return; // first success wins
            }
            Log.e(TAG, "All thumbnail urls failed");
        });
    }

    private static Bitmap downloadAndDecode(String url) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(true);

            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (BufferedInputStream in = new BufferedInputStream(conn.getInputStream())) {
                byte[] chunk = new byte[8192];
                int read;
                while ((read = in.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
            }
            byte[] data = buffer.toByteArray();

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 1;
            while (bounds.outWidth / (opts.inSampleSize * 2) >= DECODE_WIDTH) {
                opts.inSampleSize *= 2;
            }

            Bitmap decoded = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            if (decoded == null) {
                return null;
            }

            // hqdefault/sddefault letterbox the picture in a 4:3 frame; crop to
            // the 16:9 centre so the backdrop never carries the black bars.
            int dw = decoded.getWidth();
            int dh = decoded.getHeight();
            if (dh > dw * 9 / 16) {
                int cropH = dw * 9 / 16;
                Bitmap cropped = Bitmap.createBitmap(
                        decoded, 0, (dh - cropH) / 2, dw, cropH);
                if (cropped != decoded) {
                    decoded.recycle();
                }
                decoded = cropped;
            }

            return decoded;
        } catch (Throwable t) {
            Log.e(TAG, "Thumbnail fetch failed: " + url + " (" + t + ")");
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private void bake(Bitmap source) {
        // The sharp thumbnail carries the detail; the frost is a light blur of
        // the same image drawn over it at a fixed low opacity.
        mSharp = source;
        int w = BLUR_WIDTH;
        int h = Math.max(1, Math.round(w * (float) source.getHeight() / source.getWidth()));
        Bitmap scaled = Bitmap.createScaledBitmap(source, w, h, true);
        mFrost = stackBlur(scaled, Math.max(2, w / 40));

        // Fade the whole surface (thumbnail + frost + spinner) in as one.
        ValueAnimator fade = ValueAnimator.ofFloat(0f, 1f);
        fade.setDuration(FADE_MS);
        fade.addUpdateListener(a -> setAlpha((float) a.getAnimatedValue()));
        fade.start();
        invalidate();
    }

    /** Fades the whole surface away once the video shows frames. */
    public void fadeOut() {
        if (mSharp == null) {
            setVisibility(GONE);
            return;
        }

        ValueAnimator fade = ValueAnimator.ofFloat(1f, 0f);
        fade.setDuration(220L);
        fade.addUpdateListener(a -> setAlpha((float) a.getAnimatedValue()));
        fade.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                setVisibility(GONE);
                setAlpha(1f);
            }
        });
        fade.start();
    }

    /** Clears the field (called when playback takes over). */
    public void clear() {
        mLoadedUrl = null;
        mSharp = null;
        mFrost = null;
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

        // The sharp thumbnail — 720px decode, upscaled with filtering.
        if (mSharp != null) {
            mDst.set(0, 0, w, h);
            canvas.drawBitmap(mSharp, null, mDst, mBitmapPaint);

            // The frost: same image, blurred, at fixed low opacity — the
            // glassmorphic veil.
            if (mFrost != null) {
                mFrostPaint.setAlpha(Math.round(FROST_ALPHA * 255f));
                canvas.drawBitmap(mFrost, null, mDst, mFrostPaint);
            }
        }

        // Vertical scrim: darker at the edges, so the spinner and OSD stay legible.
        if (mScrim == null || mScrimHeight != h) {
            mScrim = new LinearGradient(0, 0, 0, h,
                    new int[]{0xB3060A16, 0x73060A16, 0xCC060A16},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            mScrimPaint.setShader(mScrim);
            mScrimHeight = h;
        }

        mScrimPaint.setAlpha(210);
        canvas.drawRect(0, 0, w, h, mScrimPaint);
    }

    /**
     * Stack blur — a gaussian approximation in O(w·h) per direction with a
     * sliding-window sum. Runs on the fetch thread, so the ~0.5M pixel ops
     * never touch the UI thread.
     */
    private static Bitmap stackBlur(Bitmap src, int radius) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        int div = radius * 2 + 1;

        // Horizontal pass
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int a = 0, r = 0, g = 0, bl = 0;
            for (int i = -radius; i <= radius; i++) {
                int x = Math.min(w - 1, Math.max(0, i));
                int p = px[row + x];
                a += p >>> 24;
                r += (p >> 16) & 0xFF;
                g += (p >> 8) & 0xFF;
                bl += p & 0xFF;
            }
            for (int x = 0; x < w; x++) {
                tmp[row + x] = (a / div << 24) | (r / div << 16) | (g / div << 8) | (bl / div);
                int outX = Math.max(0, x - radius);
                int inX = Math.min(w - 1, x + radius + 1);
                int pOut = px[row + outX];
                int pIn = px[row + inX];
                a += (pIn >>> 24) - (pOut >>> 24);
                r += ((pIn >> 16) & 0xFF) - ((pOut >> 16) & 0xFF);
                g += ((pIn >> 8) & 0xFF) - ((pOut >> 8) & 0xFF);
                bl += (pIn & 0xFF) - (pOut & 0xFF);
            }
        }

        // Vertical pass
        for (int x = 0; x < w; x++) {
            int a = 0, r = 0, g = 0, bl = 0;
            for (int i = -radius; i <= radius; i++) {
                int y = Math.min(h - 1, Math.max(0, i));
                int p = tmp[y * w + x];
                a += p >>> 24;
                r += (p >> 16) & 0xFF;
                g += (p >> 8) & 0xFF;
                bl += p & 0xFF;
            }
            for (int y = 0; y < h; y++) {
                px[y * w + x] = (a / div << 24) | (r / div << 16) | (g / div << 8) | (bl / div);
                int outY = Math.max(0, y - radius);
                int inY = Math.min(h - 1, y + radius + 1);
                int pOut = tmp[outY * w + x];
                int pIn = tmp[inY * w + x];
                a += (pIn >>> 24) - (pOut >>> 24);
                r += ((pIn >> 16) & 0xFF) - ((pOut >> 16) & 0xFF);
                g += ((pIn >> 8) & 0xFF) - ((pOut >> 8) & 0xFF);
                bl += (pIn & 0xFF) - (pOut & 0xFF);
            }
        }

        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }
}
