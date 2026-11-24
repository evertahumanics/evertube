package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;
import android.animation.ValueAnimator;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

/**
 * kuTube ambient backdrop.
 *
 * Native equivalent of the Compose sample: a navy base with a blue and a purple
 * radial bloom whose centres drift back and forth (14s, linear, reverse).
 *
 * Instead of rebuilding the shaders every frame (expensive on a weak TV SoC),
 * each gradient is created once at the origin and moved with a local matrix.
 * Animation stops when the window is hidden and is skipped entirely when the
 * system animator scale is 0 (reduce-motion).
 */
public class KutubeAmbientView extends View {
    private static final int BASE_COLOR = Color.parseColor("#080E20");
    private static final int BLUE_BLOOM = Color.parseColor("#553B82F6");
    private static final int PURPLE_BLOOM = Color.parseColor("#554B2D83");
    private static final long DURATION_MS = 14_000L;

    private final Paint mBloomPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix mShaderMatrix = new Matrix();
    private final Paint mBasePaint = new Paint();

    private RadialGradient mBlueGradient;
    private RadialGradient mPurpleGradient;

    private float mBlueRadius;
    private float mPurpleRadius;

    private float mProgress;
    private ValueAnimator mAnimator;
    private boolean mAnimationsEnabled = true;

    public KutubeAmbientView(Context context) {
        super(context);
        init();
    }

    public KutubeAmbientView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public KutubeAmbientView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        mBasePaint.setColor(BASE_COLOR);
        mBasePaint.setStyle(Paint.Style.FILL);
        setWillNotDraw(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);

        if (w <= 0 || h <= 0) {
            return;
        }

        // Radii follow the sample: 0.7 and 0.65 of the width.
        mBlueRadius = w * 0.70f;
        mPurpleRadius = w * 0.65f;

        // Centred at the origin; the matrix moves them each frame.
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

        float blueX = w * (0.20f + 0.25f * p);
        float blueY = h * 0.25f;
        mBloomPaint.setShader(mBlueGradient);
        mShaderMatrix.setTranslate(blueX, blueY);
        mBlueGradient.setLocalMatrix(mShaderMatrix);
        canvas.drawCircle(blueX, blueY, mBlueRadius, mBloomPaint);

        float purpleX = w * (0.80f - 0.20f * p);
        float purpleY = h * 0.70f;
        mBloomPaint.setShader(mPurpleGradient);
        mShaderMatrix.setTranslate(purpleX, purpleY);
        mPurpleGradient.setLocalMatrix(mShaderMatrix);
        canvas.drawCircle(purpleX, purpleY, mPurpleRadius, mBloomPaint);

        mBloomPaint.setShader(null);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateAnimationState();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimation();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateAnimationState();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateAnimationState();
    }

    private void updateAnimationState() {
        if (getWindowVisibility() == VISIBLE && getVisibility() == VISIBLE && isAttachedToWindow()) {
            startAnimation();
        } else {
            stopAnimation();
        }
    }

    private boolean areSystemAnimationsDisabled() {
        // Honour reduce-motion: keep the backdrop but never move it.
        if (Build.VERSION.SDK_INT >= 17) {
            try {
                float scale = Settings.Global.getFloat(getContext().getContentResolver(),
                        Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
                return scale == 0f;
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }

    private void startAnimation() {
        if (mAnimator != null && mAnimator.isRunning()) {
            return;
        }

        if (areSystemAnimationsDisabled()) {
            mAnimationsEnabled = false;
            mProgress = 0.35f;
            invalidate();
            return;
        }

        mAnimationsEnabled = true;
        mAnimator = ValueAnimator.ofFloat(0f, 1f);
        mAnimator.setDuration(DURATION_MS);
        mAnimator.setRepeatCount(ValueAnimator.INFINITE);
        mAnimator.setRepeatMode(ValueAnimator.REVERSE);
        mAnimator.setInterpolator(new LinearInterpolator());
        mAnimator.addUpdateListener(animation -> {
            float next = (float) animation.getAnimatedValue();
            // Throttle: a drift this slow does not need 60 redraws per second.
            if (Math.abs(next - mProgress) < 0.0015f) {
                return;
            }
            mProgress = next;
            invalidate();
        });
        mAnimator.start();
    }

    private void stopAnimation() {
        if (mAnimator != null) {
            mAnimator.cancel();
            mAnimator.removeAllUpdateListeners();
            mAnimator = null;
        }
    }
}