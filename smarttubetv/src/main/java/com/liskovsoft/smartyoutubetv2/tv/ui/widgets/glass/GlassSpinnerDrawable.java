package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.glass;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.Choreographer;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Liquid glass loading spinner: a hairline glass ring with a short comet
 * sweeping around it — white head, violet tail dissolving into nothing.
 *
 * Rotation advances by REAL elapsed time per vsync (Choreographer), not by a
 * ValueAnimator: devices with "animations off" (animator_duration_scale = 0)
 * collapse every ValueAnimator duration to zero, which froze the comet in
 * place. A time-based tick cannot be affected by that setting. One arc per
 * frame, only while visible.
 */
public class GlassSpinnerDrawable extends Drawable {
    private static final float CYCLE_MS = 900f;
    private static final int VIOLET = 0xFF8B5CF6;
    private static final int WHITE = 0xF2FFFFFF;

    private final Paint mTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float mRotation;
    private long mLastTick;
    private SweepGradient mGradient;
    private boolean mRunning;
    private boolean mVisible = true;
    private boolean mTickPosted;

    private final Choreographer.FrameCallback mFrameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!mRunning) {
                mTickPosted = false;
                return;
            }
            long now = SystemClock.uptimeMillis();
            mRotation = (mRotation + (now - mLastTick) / CYCLE_MS * 360f) % 360f;
            mLastTick = now;
            invalidateSelf();
            Choreographer.getInstance().postFrameCallback(mFrameCallback);
        }
    };

    public GlassSpinnerDrawable(float sizeDp, float density) {
        float stroke = sizeDp * 0.055f;

        mTrackPaint.setStyle(Paint.Style.STROKE);
        mTrackPaint.setStrokeWidth(stroke);
        mTrackPaint.setStrokeCap(Paint.Cap.ROUND);
        mTrackPaint.setColor(0x0FFFFFFF);

        mArcPaint.setStyle(Paint.Style.STROKE);
        mArcPaint.setStrokeWidth(stroke);
        mArcPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    private void ensureTick() {
        if (mRunning && !mTickPosted) {
            mTickPosted = true;
            mLastTick = SystemClock.uptimeMillis();
            Choreographer.getInstance().postFrameCallback(mFrameCallback);
        }
    }

    private void start() {
        mRunning = true;
        ensureTick();
    }

    private void stop() {
        mRunning = false;
        if (mTickPosted) {
            Choreographer.getInstance().removeFrameCallback(mFrameCallback);
            mTickPosted = false;
        }
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        float cx = b.exactCenterX();
        float cy = b.exactCenterY();
        float radius = Math.min(cx, cy) - mArcPaint.getStrokeWidth() * 1.5f;

        if (mGradient == null) {
            // Comet: white head dissolving into a violet trail. Fixed in view
            // space, so the head stays ahead while the arc rotates through it.
            mGradient = new SweepGradient(cx, cy,
                    new int[]{0x008B5CF6, 0x738B5CF6, VIOLET, WHITE, WHITE, 0x3D8B5CF6, 0x008B5CF6},
                    new float[]{0f, 0.4f, 0.62f, 0.8f, 0.92f, 0.985f, 1f});
            mArcPaint.setShader(mGradient);
        }

        // Track: the quiet glass ring.
        canvas.drawCircle(cx, cy, radius, mTrackPaint);

        // Arc: constant 90° comet, one smooth turn per cycle.
        canvas.save();
        canvas.rotate(mRotation, cx, cy);
        canvas.drawArc(cx - radius, cy - radius, cx + radius, cy + radius,
                -90f, 90f, false, mArcPaint);
        canvas.restore();

        // Keep ticking even if nobody called setVisible (old Views don't
        // propagate it to backgrounds attached before the first layout).
        if (mVisible) {
            start();
        }
    }

    private void setVisibleInternal(boolean visible) {
        mVisible = visible;
        if (visible) {
            start();
        } else {
            stop();
        }
    }

    @Override
    public boolean setVisible(boolean visible, boolean restart) {
        // Toggle the tick; never depend on this being called — a frozen comet
        // is worse than a few wasted frames on an invisible view.
        setVisibleInternal(visible);
        return super.setVisible(visible, restart);
    }

    @Override
    public void setAlpha(int alpha) {
        mArcPaint.setAlpha(alpha);
        mTrackPaint.setAlpha(alpha * 15 / 255);
        invalidateSelf();
    }

    @Override
    public int getAlpha() {
        return mArcPaint.getAlpha();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        mArcPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
