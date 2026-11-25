package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.util.Random;

/**
 * evertube animated "Liquid Glass" backdrop.
 *
 * <p>A deep indigo-violet environment lit by soft studio light: a base ramp, a
 * dark shadow mass, three violet/indigo light pools, three brushed specular
 * strips, a travelling sheen, a top light film and a vignette. Every element
 * drifts on its own slow, mutually incommensurate period, so the surface keeps
 * reorganising instead of visibly looping.</p>
 *
 * <p>Performance: soft light is pre-rendered once into small sprites and then
 * composited as ordinary textured quads, which is far cheaper on a TV GPU than
 * evaluating large gradient shaders across a 1080p surface every frame. The
 * static parts of the field (base ramp plus shadow mass) are baked into one
 * low-resolution bitmap, and a static grain tile dithers the result so the wide
 * gradients cannot band. Nothing allocates per frame.</p>
 *
 * <p>The view sits at the bottom of the window decor, behind all content, and
 * never takes touch or focus.</p>
 */
public class AmbientBackdrop extends View implements Choreographer.FrameCallback {
    public static final String TAG = "evertube_ambient_backdrop";

    // --- Violet Liquid Glass palette ---------------------------------------
    private static final int INDIGO = 0xFF2A2350;
    private static final int VIOLET = 0xFF8B5CF6;
    private static final int DEEP_VIOLET = 0xFF4F46E5;
    private static final int LAVENDER = 0xFFA78BFA;
    private static final int LILAC = 0xFFC4B5FD;
    private static final int SOFT_WHITE = 0xFFEDE7FF;

    private static final double TAU = Math.PI * 2.0;

    /** Soft motion is perfectly smooth at 30fps and costs half of 60fps. */
    private static final long FRAME_MS = 125L;
    /**
     * Animated backdrop is disabled by default. Measured on a 32-bit TV GPU:
     * animated field = 150ms median frame time (100% janky), lightened = 69ms,
     * still frame = 7ms. Flip to true on hardware that can afford it.
     */
    private static final boolean ANIMATE = false;
    /** Output buffer divisor: 3 shades 1/9 of the pixels, then one upscale blit. */
    private static final int DOWNSCALE = 3;

    private Bitmap mField;
    private Canvas mFieldCanvas;
    private int mFieldWidth;
    private int mFieldHeight;
    private final Paint mFieldPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect mDstRect = new Rect();
    /** Static bake resolution: soft light survives a heavy upscale. */
    private static final int BAKE_WIDTH = 320;
    private static final int SPRITE_SIZE = 128;
    private static final int STRIP_SIZE = 256;

    /** One drifting, soft elliptical light. Geometry is in window fractions. */
    private static final class Light {
        final float x, y, ax, ay;
        final float periodX, periodY;
        final float radiusX, radiusY;
        final int alpha;

        Light(float x, float y, float ax, float ay, float periodX, float periodY,
              float radiusX, float radiusY, int alpha) {
            this.x = x;
            this.y = y;
            this.ax = ax;
            this.ay = ay;
            this.periodX = periodX;
            this.periodY = periodY;
            this.radiusX = radiusX;
            this.radiusY = radiusY;
            this.alpha = alpha;
        }
    }

    /** A brushed-metal specular: a wide soft strip at a shallow angle. */
    private static final class Specular {
        final float angle, width, alpha, drift, driftPeriod, alphaBase, alphaPeriod, phase;

        Specular(float angle, float width, float alpha, float drift, float driftPeriod,
                 float alphaBase, float alphaPeriod, float phase) {
            this.angle = angle;
            this.width = width;
            this.alpha = alpha;
            this.drift = drift;
            this.driftPeriod = driftPeriod;
            this.alphaBase = alphaBase;
            this.alphaPeriod = alphaPeriod;
            this.phase = phase;
        }
    }

    private static final Light KEY_LIGHT = new Light(0.20f, 0.16f, 0.09f, 0.05f,
            23f, 31f, 0.46f, 0.21f, 34);
    private static final Light BODY_LIGHT = new Light(0.58f, 0.50f, 0.07f, 0.06f,
            41f, 27f, 0.46f, 0.34f, 30);
    private static final Light RIGHT_GLINT = new Light(0.88f, 0.34f, 0.03f, 0.05f,
            19f, 34f, 0.26f, 0.34f, 22);

    private static final Specular[] SPECULARS = new Specular[]{
            new Specular(-11f, 0.120f, 62, 0.16f, 29f, 0.55f, 23f, 0.10f),
            new Specular(-16f, 0.050f, 46, 0.12f, 41f, 0.45f, 31f, 0.60f),
            new Specular(-7f, 0.220f, 26, 0.20f, 53f, 0.35f, 19f, 0.90f),
    };

    private static final float SHEEN_PERIOD = 26f;
    private static final float TOP_PERIOD = 43f;

    // Smoothstep(1 - r) falloff for every soft light.
    private static final float[] RADIAL_POS = {0f, 0.18f, 0.34f, 0.50f, 0.66f, 0.80f, 0.90f, 1f};
    private static final float[] RADIAL_ALPHA = {1f, 0.91f, 0.73f, 0.50f, 0.27f, 0.10f, 0.03f, 0f};
    // Specular profile across the strip: soft leading edge, longer tail.
    private static final float[] STRIP_POS = {0f, 0.18f, 0.42f, 0.70f, 1f};
    private static final float[] STRIP_ALPHA = {0f, 0.42f, 1f, 0.36f, 0f};
    // Sheen profile across its travel: bright leading edge, long trailing falloff.
    private static final float[] SHEEN_POS = {0f, 0.25f, 0.5f, 0.75f, 1f};
    private static final float[] SHEEN_ALPHA = {0f, 0.30f, 0.66f, 1f, 0f};
    // Vignette ramp.
    private static final float[] VIGNETTE_POS = {0f, 0.45f, 0.72f, 1f};
    private static final float[] VIGNETTE_ALPHA = {0f, 0.02f, 0.30f, 1f};

    private static final int[] BASE_COLORS = {
            0xFF05040C, 0xFF0B0918, 0xFF17112E, 0xFF0A0717, 0xFF05040C};
    private static final float[] BASE_POS = {0f, 0.26f, 0.52f, 0.74f, 1f};

    private final Paint mPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF mRect = new RectF();

    private final Bitmap mKeySprite;
    private final Bitmap mBodySprite;
    private final Bitmap mGlintSprite;
    private final Bitmap mStripSprite;
    private final Bitmap mSheenSprite;
    private final Bitmap mTopLightSprite;

    private Bitmap mUnderlay;
    private int mUnderlayWidth;
    private int mUnderlayHeight;
    private Bitmap mOverlay;
    private int mOverlayWidth;
    private int mOverlayHeight;

    private long mElapsedNanos;
    private long mLastFrameNanos;
    private long mNextFrameNanos;
    private boolean mRunning;
    private boolean mAttached;

    public AmbientBackdrop(Context context) {
        this(context, null);
    }

    public AmbientBackdrop(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        mKeySprite = makeRadialSprite(VIOLET);
        mBodySprite = makeRadialSprite(INDIGO);
        mGlintSprite = makeRadialSprite(DEEP_VIOLET);
        mStripSprite = makeStripSprite(LILAC);
        mSheenSprite = makeHorizontalStrip(LAVENDER, SHEEN_POS, SHEEN_ALPHA);
        mTopLightSprite = makeRadialSprite(SOFT_WHITE);
    }

    // ------------------------------------------------------------------ sprites
    private static Bitmap makeRadialSprite(int color) {
        return makeRadialSprite(color, RADIAL_POS, RADIAL_ALPHA);
    }

    /** Soft elliptical light baked into a square sprite, smoothstep falloff. */
    private static Bitmap makeRadialSprite(int color, float[] positions, float[] alphas) {
        int size = SPRITE_SIZE;
        int[] pixels = new int[size * size];
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        float half = size * 0.5f;
        for (int y = 0; y < size; y++) {
            float dy = (y + 0.5f - half) / half;
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5f - half) / half;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float a = d >= 1f ? 0f : interpolate(positions, alphas, d);
                pixels[y * size + x] = Color.argb(Math.round(a * 255f), r, g, b);
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size);
        return bitmap;
    }

    private static Bitmap makeStripSprite(int color) {
        return makeStripSprite(color, STRIP_POS, STRIP_ALPHA);
    }

    /** One-dimensional gradient profile baked into a wide strip (varies along x). */
    private static Bitmap makeHorizontalStrip(int color, float[] positions, float[] alphas) {
        int size = STRIP_SIZE;
        int height = 8;
        int[] pixels = new int[size * height];
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);

        for (int x = 0; x < size; x++) {
            float v = (x + 0.5f) / size;
            float a = interpolate(positions, alphas, v);
            int argb = Color.argb(Math.round(a * 255f), r, g, b);
            for (int y = 0; y < height; y++) {
                pixels[y * size + x] = argb;
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(size, height, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, size, 0, 0, size, height);
        return bitmap;
    }

    /** One-dimensional gradient profile baked into a tall strip (varies along y). */
    private static Bitmap makeStripSprite(int color, float[] positions, float[] alphas) {
        int size = STRIP_SIZE;
        int width = 8;
        int[] pixels = new int[size * width];
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);

        for (int y = 0; y < size; y++) {
            float v = (y + 0.5f) / size;
            float a = interpolate(positions, alphas, v);
            int argb = Color.argb(Math.round(a * 255f), r, g, b);
            for (int x = 0; x < width; x++) {
                pixels[y * width + x] = argb;
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(width, size, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, width, 0, 0, width, size);
        return bitmap;
    }

    private static float interpolate(float[] positions, float[] values, float t) {
        if (t <= positions[0]) {
            return values[0];
        }
        for (int i = 1; i < positions.length; i++) {
            if (t <= positions[i]) {
                float span = positions[i] - positions[i - 1];
                float f = span <= 0f ? 0f : (t - positions[i - 1]) / span;
                return values[i - 1] + (values[i] - values[i - 1]) * f;
            }
        }
        return values[values.length - 1];
    }

    /** Static dither tile: breaks 8-bit banding on the wide, slow gradients. */
    private static Bitmap makeGrainTile() {
        int size = 128;
        Bitmap noise = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[size * size];
        Random random = new Random(0x7A177171L);
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = Color.argb(random.nextInt(7), 255, 255, 255);
        }
        noise.setPixels(pixels, 0, size, 0, 0, size, size);
        return noise;
    }

    // ------------------------------------------------------------------ attach
    /**
     * Puts a backdrop at the bottom of the window decor, or returns the one that
     * is already there. Safe to call on every onStart.
     */
    public static AmbientBackdrop attachTo(Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && activity.isDestroyed()) {
            return null;
        }
        if (!(activity.getWindow().getDecorView() instanceof ViewGroup)) {
            return null;
        }

        ViewGroup root = (ViewGroup) activity.getWindow().getDecorView();
        View existing = root.findViewWithTag(TAG);
        if (existing instanceof AmbientBackdrop) {
            return (AmbientBackdrop) existing;
        }

        AmbientBackdrop backdrop = new AmbientBackdrop(activity);
        backdrop.setTag(TAG);
        root.addView(backdrop, 0, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        return backdrop;
    }

    // ------------------------------------------------------------------ drawing
    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        bakeUnderlay(w, h);
        bakeOverlay(w, h);
    }

    /**
     * Bakes the base ramp and the shadow mass into one small bitmap. Both are
     * static, so recomputing them every frame would be wasted work.
     */
    private void bakeUnderlay(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int scale = Math.max(2, Math.round(w / (float) BAKE_WIDTH));
        int bw = Math.max(32, w / scale);
        int bh = Math.max(32, h / scale);
        if (mUnderlay != null && bw == mUnderlayWidth && bh == mUnderlayHeight) {
            return;
        }
        Bitmap bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float maxDim = Math.max(bw, bh);

        Paint paint = new Paint(Paint.DITHER_FLAG);
        int save = canvas.save();
        canvas.scale(bw, bh);
        paint.setShader(new LinearGradient(0f, -0.12f, 1f, 1f,
                BASE_COLORS, BASE_POS, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, 1f, 1f, paint);
        canvas.restoreToCount(save);

        paint.setShader(new RadialGradient(0f, 0f, 1f, tint(RADIAL_POS, RADIAL_ALPHA, Color.BLACK),
                RADIAL_POS, Shader.TileMode.CLAMP));
        paint.setAlpha(56);
        save = canvas.save();
        canvas.translate(bw * 0.80f, bh * 0.78f);
        canvas.scale(maxDim * 0.62f, maxDim * 0.46f);
        canvas.drawRect(-1f, -1f, 1f, 1f, paint);
        canvas.restoreToCount(save);

        mUnderlay = bitmap;
        mUnderlayWidth = bw;
        mUnderlayHeight = bh;
    }

    /**
     * Bakes the vignette and the dither grain into one full-resolution overlay.
     * Two static passes become one, and the grain keeps its native pixel size so
     * it still dithers the gradients instead of turning into blur.
     */
    private void bakeOverlay(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        // Cap the bake at 1080p so a 4K surface does not hold a 33MB bitmap; the
        // grain then lands on 2x2 blocks, which still dithers perfectly well.
        int downscale = Math.max(1, Math.round(w / 1920f));
        int ow = Math.max(64, w / downscale);
        int oh = Math.max(64, h / downscale);
        if (mOverlay != null && ow == mOverlayWidth && oh == mOverlayHeight) {
            return;
        }

        Bitmap bitmap = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float maxDim = Math.max(ow, oh);

        Paint paint = new Paint(Paint.DITHER_FLAG);
        paint.setShader(new RadialGradient(0f, 0f, 1f,
                tint(VIGNETTE_POS, VIGNETTE_ALPHA, Color.BLACK),
                VIGNETTE_POS, Shader.TileMode.CLAMP));
        paint.setAlpha(158);
        float r = maxDim * 0.74f;
        int save = canvas.save();
        canvas.translate(ow * 0.5f, oh * 0.46f);
        canvas.scale(r, r);
        canvas.drawRect(-1f, -1f, 1f, 1f, paint);
        canvas.restoreToCount(save);

        Paint grain = new Paint();
        grain.setShader(new BitmapShader(makeGrainTile(),
                Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        canvas.drawRect(0f, 0f, ow, oh, grain);

        mOverlay = bitmap;
        mOverlayWidth = ow;
        mOverlayHeight = oh;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (mUnderlay == null) {
            bakeUnderlay(w, h);
        }
        if (mUnderlay == null) {
            return;
        }

        if (mOverlay == null) {
            bakeOverlay(w, h);
        }
        if (mOverlay == null) {
            return;
        }

        // Compose the field in a downscaled buffer, then blit it once. Drawing the
        // ten overlapping sprites straight to a 1920x1080 surface saturates this
        // GPU; the field is soft, so the upscale is invisible.
        int fw = Math.max(1, w / DOWNSCALE);
        int fh = Math.max(1, h / DOWNSCALE);

        if (mField == null || mFieldWidth != fw || mFieldHeight != fh) {
            mField = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
            mFieldCanvas = new Canvas(mField);
            mFieldWidth = fw;
            mFieldHeight = fh;
        }

        renderField(mFieldCanvas, fw, fh, mElapsedNanos / 1_000_000_000f);
        mPaint.setAlpha(255);
        mRect.set(0f, 0f, fw, fh);
        mFieldCanvas.drawBitmap(mOverlay, null, mRect, mPaint);

        mDstRect.set(0, 0, w, h);
        canvas.drawBitmap(mField, null, mDstRect, mFieldPaint);
    }

    private void renderField(Canvas canvas, int w, int h, float time) {
        float maxDim = Math.max(w, h);

        mPaint.setAlpha(255);
        mRect.set(0f, 0f, w, h);
        canvas.drawBitmap(mUnderlay, null, mRect, mPaint);

        drawLight(canvas, KEY_LIGHT, mKeySprite, w, h, maxDim, time);
        drawLight(canvas, BODY_LIGHT, mBodySprite, w, h, maxDim, time);
        drawLight(canvas, RIGHT_GLINT, mGlintSprite, w, h, maxDim, time);

        drawSpeculars(canvas, w, h, maxDim, time);
        drawSheen(canvas, w, h, time);
        drawTopLight(canvas, w, h, time);
    }

    private void drawLight(Canvas canvas, Light light, Bitmap sprite,
                           int w, int h, float maxDim, float time) {
        float cx = w * (light.x + light.ax * sin(time, light.periodX, 0.13f));
        float cy = h * (light.y + light.ay * cos(time, light.periodY, 0.61f));
        float rx = maxDim * light.radiusX * (1f + 0.05f * sin(time, 17f, 0.33f));
        float ry = maxDim * light.radiusY;

        mPaint.setAlpha(light.alpha);
        mRect.set(cx - rx, cy - ry, cx + rx, cy + ry);
        canvas.drawBitmap(sprite, null, mRect, mPaint);
    }

    private void drawSpeculars(Canvas canvas, int w, int h, float maxDim, float time) {
        for (Specular s : SPECULARS) {
            float angle = s.angle + 1.5f * sin(time, 67f, s.phase);
            float cy = h * (0.5f + s.drift * sin(time, s.driftPeriod, s.phase));
            float pulse = s.alphaBase + (1f - s.alphaBase)
                    * (0.5f + 0.5f * sin(time, s.alphaPeriod, s.phase));
            float halfLength = maxDim * 1.2f;

            mPaint.setAlpha(Math.round(s.alpha * pulse));
            int save = canvas.save();
            canvas.translate(w * 0.5f, cy);
            canvas.rotate(angle);
            mRect.set(-halfLength, -h * s.width * 0.5f,
                    halfLength, h * s.width * 0.5f);
            canvas.drawBitmap(mStripSprite, null, mRect, mPaint);
            canvas.restoreToCount(save);
        }
    }

    private void drawSheen(Canvas canvas, int w, int h, float time) {
        float progress = (time / SHEEN_PERIOD) % 1f;
        float envelope = (float) Math.pow(Math.sin(Math.PI * progress), 1.25);
        float cx = w * (-0.45f + 1.9f * progress);

        mPaint.setAlpha(Math.round(34f * envelope));
        mRect.set(cx - w * 0.46f, 0f, cx + w * 0.46f, h);
        canvas.drawBitmap(mSheenSprite, null, mRect, mPaint);
    }

    private void drawTopLight(Canvas canvas, int w, int h, float time) {
        float cx = w * (0.44f + 0.18f * sin(time, TOP_PERIOD, 0f));
        float envelope = 0.55f + 0.45f * (float) Math.sin(TAU * time / 59f + 1f);
        float rx = w * 0.78f;
        float ry = h * 0.32f;

        mPaint.setAlpha(Math.round(11f * envelope));
        mRect.set(cx - rx, h * 0.04f - ry, cx + rx, h * 0.04f + ry);
        canvas.drawBitmap(mTopLightSprite, null, mRect, mPaint);
    }

    private static int[] tint(float[] positions, float[] alphas, int color) {
        int[] colors = new int[positions.length];
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        for (int i = 0; i < positions.length; i++) {
            colors[i] = Color.argb(Math.round(alphas[i] * 255f), r, g, b);
        }
        return colors;
    }

    private static float sin(float time, float period, float phase) {
        return (float) Math.sin(TAU * time / period + TAU * phase);
    }

    private static float cos(float time, float period, float phase) {
        return (float) Math.cos(TAU * time / period + TAU * phase);
    }

    // ------------------------------------------------------------------ clock
    @Override
    public void doFrame(long frameTimeNanos) {
        if (!mRunning) {
            return;
        }
        if (mLastFrameNanos != 0L) {
            mElapsedNanos += frameTimeNanos - mLastFrameNanos;
        }
        mLastFrameNanos = frameTimeNanos;

        if (frameTimeNanos >= mNextFrameNanos) {
            // Schedule against a fixed cadence instead of the last draw, so vsync
            // jitter cannot silently halve the frame rate.
            mNextFrameNanos = frameTimeNanos + FRAME_MS * 1_000_000L;
            invalidate();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mAttached = true;
        start();
    }

    @Override
    protected void onDetachedFromWindow() {
        mAttached = false;
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && mAttached) {
            start();
        } else {
            stop();
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && mAttached && getWindowVisibility() == VISIBLE) {
            start();
        } else if (visibility != VISIBLE) {
            stop();
        }
    }

    private void start() {
        if (mRunning || getWindowVisibility() != VISIBLE) {
            return;
        }
        if (!animationsEnabled()) {
            // Honour the system "remove animations" setting with a still frame.
            invalidate();
            return;
        }
        mRunning = true;
        mLastFrameNanos = 0L;
        mNextFrameNanos = 0L;
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void stop() {
        if (!mRunning) {
            return;
        }
        mRunning = false;
        mLastFrameNanos = 0L;
        Choreographer.getInstance().removeFrameCallback(this);
    }

    private boolean animationsEnabled() {
        if (!ANIMATE) {
            // Bake one frame and stop: no per-frame blits at all.
            return false;
        }
        try {
            return Settings.Global.getFloat(getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
        } catch (Exception e) {
            return true;
        }
    }
}