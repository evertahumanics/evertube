package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.view.animation.LinearInterpolator;

/**
 * kuTube animated mesh-gradient backdrop.
 *
 * A navy base with five tinted blobs orbiting on their own elliptical paths at
 * different integer speeds, so the field keeps reshuffling instead of
 * ping-ponging. Speeds are integers, therefore the loop is seamless.
 *
 * Rendering notes (this device is an armv7 TV with a weak GPU):
 * - The field is drawn into a downscaled bitmap and upscaled once per frame, so
 *   five large radial shaders cost 1/9 of the fill rate. The gradients are soft,
 *   so the upscale is invisible.
 * - Redraws are capped at ~20fps and skipped when nothing changed enough.
 * - Attached to the window decor only for browse-like screens; playback does not
 *   install it at all (the video surface covers it anyway).
 */
public class KutubeAmbientView extends View {
    public static final String TAG = "kutube_ambient";

    private static final int BASE_COLOR = Color.parseColor("#060A16");
    private static final long DURATION_MS = 28_000L;
    private static final long FRAME_INTERVAL_MS = 50L;
    /** Backdrop buffer divisor: 3 means 1/9 of the pixels are shaded. */
    private static final int DOWNSCALE = 3;

    /** One drifting colour blob. All geometry is expressed in view fractions. */
    private static final class Blob {
        final int color;
        final float baseX, baseY;
        final float ampX, ampY;
        final int speedX, speedY;
        final float phaseX, phaseY;
        final float radius;

        Blob(int color, float baseX, float baseY, float ampX, float ampY,
             int speedX, int speedY, float phaseX, float phaseY, float radius) {
            this.color = color;
            this.baseX = baseX;
            this.baseY = baseY;
            this.ampX = ampX;
            this.ampY = ampY;
            this.speedX = speedX;
            this.speedY = speedY;
            this.phaseX = phaseX;
            this.phaseY = phaseY;
            this.radius = radius;
        }
    }

    // Blue / violet / indigo family only: the brief asks for blue-purple ambient
    // light, not a rainbow.
    private static final Blob[] BLOBS = new Blob[]{
            new Blob(0x404B8DF7, 0.22f, 0.26f, 0.20f, 0.13f, 1, 1, 0.00f, 0.30f, 0.46f),
            new Blob(0x388B5CF6, 0.78f, 0.20f, 0.17f, 0.11f, 1, 2, 0.35f, 0.10f, 0.40f),
            new Blob(0x384F46E5, 0.62f, 0.74f, 0.22f, 0.12f, 2, 1, 0.60f, 0.75f, 0.44f),
            new Blob(0x2EA78BFA, 0.16f, 0.80f, 0.16f, 0.12f, 1, 2, 0.85f, 0.45f, 0.36f),
            new Blob(0x332563EB, 0.50f, 0.50f, 0.28f, 0.18f, 1, 1, 0.45f, 0.20f, 0.52f),
    };

    private final Paint mBasePaint = new Paint();
    private final Paint mBlobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBlitPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix mShaderMatrix = new Matrix();
    private final Rect mDstRect = new Rect();
    private final float[] mRadiusPx = new float[BLOBS.length];
    private final RadialGradient[] mGradients = new RadialGradient[BLOBS.length];

    private Bitmap mField;
    private Canvas mFieldCanvas;
    private int mFieldWidth;
    private int mFieldHeight;
    private int mGradientWidth;

    private float mProgress;
    private long mLastFrameMs;
    private ValueAnimator mAnimator;

    public KutubeAmbientView(Context context) {
        super(context);
        mBasePaint.setColor(BASE_COLOR);
        mBasePaint.setStyle(Paint.Style.FILL);
        setWillNotDraw(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        prepareField(w, h);
    }

    private void prepareField(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }

        mFieldWidth = Math.max(1, w / DOWNSCALE);
        mFieldHeight = Math.max(1, h / DOWNSCALE);
        mField = Bitmap.createBitmap(mFieldWidth, mFieldHeight, Bitmap.Config.ARGB_8888);
        mFieldCanvas = new Canvas(mField);
        mDstRect.set(0, 0, w, h);

        buildGradients(mFieldWidth);
    }

    private void buildGradients(int width) {
        if (width <= 0 || mGradientWidth == width) {
            return;
        }
        mGradientWidth = width;

        for (int i = 0; i < BLOBS.length; i++) {
            Blob blob = BLOBS[i];
            mRadiusPx[i] = width * blob.radius;
            mGradients[i] = new RadialGradient(0, 0, mRadiusPx[i],
                    new int[]{blob.color, Color.TRANSPARENT}, null, Shader.TileMode.CLAMP);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }

        if (mField == null || mFieldCanvas == null || mFieldWidth <= 0) {
            canvas.drawRect(0, 0, w, h, mBasePaint);
            return;
        }

        renderField();
        canvas.drawBitmap(mField, null, mDstRect, mBlitPaint);
    }

    /** Paints the whole field into the downscaled buffer. */
    private void renderField() {
        Canvas field = mFieldCanvas;
        field.drawColor(BASE_COLOR);

        double tau = Math.PI * 2;
        double t = mProgress;

        for (int i = 0; i < BLOBS.length; i++) {
            Blob blob = BLOBS[i];
            RadialGradient gradient = mGradients[i];
            if (gradient == null) {
                continue;
            }

            float cx = mFieldWidth * (blob.baseX + blob.ampX
                    * (float) Math.sin(tau * blob.speedX * t + blob.phaseX * tau));
            float cy = mFieldHeight * (blob.baseY + blob.ampY
                    * (float) Math.cos(tau * blob.speedY * t + blob.phaseY * tau));

            mBlobPaint.setShader(gradient);
            mShaderMatrix.setTranslate(cx, cy);
            gradient.setLocalMatrix(mShaderMatrix);
            field.drawCircle(cx, cy, mRadiusPx[i], mBlobPaint);
        }

        mBlobPaint.setShader(null);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            start();
        } else {
            stop();
        }
    }

    public void start() {
        if (mAnimator != null && mAnimator.isRunning()) {
            return;
        }

        mAnimator = ValueAnimator.ofFloat(0f, 1f);
        mAnimator.setDuration(DURATION_MS);
        mAnimator.setRepeatCount(ValueAnimator.INFINITE);
        mAnimator.setRepeatMode(ValueAnimator.RESTART);
        mAnimator.setInterpolator(new LinearInterpolator());
        mAnimator.addUpdateListener(animation -> {
            long now = AnimationUtils.currentAnimationTimeMillis();
            if (now - mLastFrameMs < FRAME_INTERVAL_MS) {
                return;
            }
            mLastFrameMs = now;
            mProgress = (float) animation.getAnimatedValue();
            invalidate();
        });
        mAnimator.start();
    }

    public void stop() {
        if (mAnimator != null) {
            mAnimator.cancel();
            mAnimator.removeAllUpdateListeners();
            mAnimator = null;
        }
    }
}