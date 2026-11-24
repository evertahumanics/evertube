package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.view.animation.LinearInterpolator;

/**
 * kuTube animated ambient backdrop.
 *
 * Native port of the Compose reference: navy base plus a blue and a purple
 * radial bloom whose centres drift back and forth (14s, linear, reverse).
 *
 * Must be attached to the window's decor view, not inside the content: the
 * browse fragment paints over the content area, which is why this was invisible
 * when it lived in fragment_main. As a decor child it sits above the window
 * background and below the fragment, exactly where the backdrop belongs.
 *
 * Gradients are built once and moved with a matrix; redraws are throttled by
 * time (~25fps) because 60fps full-screen fills are wasteful on this SoC.
 */
public class KutubeAmbientView extends View {
    public static final String TAG = "kutube_ambient";

    private static final int BASE_COLOR = Color.parseColor("#060A16");
    private static final int BLUE_BLOOM = Color.parseColor("#803B82F6");
    private static final int PURPLE_BLOOM = Color.parseColor("#804B2D83");
    private static final long DURATION_MS = 14_000L;
    private static final long FRAME_INTERVAL_MS = 40L;

    private final Paint mBasePaint = new Paint();
    private final Paint mBloomPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix mShaderMatrix = new Matrix();
    private final Paint mMarkerPaint = new Paint();

    private RadialGradient mBlueGradient;
    private RadialGradient mPurpleGradient;
    private float mBlueRadius;
    private float mPurpleRadius;

    private float mProgress;
    private long mLastFrameMs;
    private ValueAnimator mAnimator;

    public KutubeAmbientView(Context context) {
        super(context);
        init();
    }

    private void init() {
        mBasePaint.setColor(BASE_COLOR);
        mBasePaint.setStyle(Paint.Style.FILL);
        mMarkerPaint.setColor(Color.MAGENTA);
        setWillNotDraw(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) {
            return;
        }
        mBlueRadius = w * 0.42f;
        mPurpleRadius = w * 0.38f;
        mBlueGradient = new RadialGradient(0, 0, mBlueRadius,
                new int[]{BLUE_BLOOM, Color.TRANSPARENT}, null, Shader.TileMode.CLAMP);
        mPurpleGradient = new RadialGradient(0, 0, mPurpleRadius,
                new int[]{PURPLE_BLOOM, Color.TRANSPARENT}, null, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }

        canvas.drawRect(0, 0, w, h, mBasePaint);

        if (mBlueGradient == null || mPurpleGradient == null) {
            return;
        }

        float p = mProgress;

        float blueX = w * (0.12f + 0.46f * p);
        float blueY = h * (0.16f + 0.14f * p);
        mBloomPaint.setShader(mBlueGradient);
        mShaderMatrix.setTranslate(blueX, blueY);
        mBlueGradient.setLocalMatrix(mShaderMatrix);
        canvas.drawCircle(blueX, blueY, mBlueRadius, mBloomPaint);

        float purpleX = w * (0.88f - 0.44f * p);
        float purpleY = h * (0.78f - 0.16f * p);
        mBloomPaint.setShader(mPurpleGradient);
        mShaderMatrix.setTranslate(purpleX, purpleY);
        mPurpleGradient.setLocalMatrix(mShaderMatrix);
        canvas.drawCircle(purpleX, purpleY, mPurpleRadius, mBloomPaint);

        mBloomPaint.setShader(null);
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
        mAnimator.setRepeatMode(ValueAnimator.REVERSE);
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