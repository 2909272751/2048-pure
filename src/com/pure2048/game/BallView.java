package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.BallDrop;

/** Ring tower for "Happy balls": swipe sideways to spin the ring under the ball. */
public final class BallView extends View {

    interface Listener {
        void onAdvance(int score);

        void onGameOver(int score);
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orange = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private BallDrop game;
    private Palette palette;
    private Listener listener;

    private float smoothIndex;
    private float dragX;
    private boolean dragging;
    private boolean overNotified;
    private long overAt;
    private int lastIndex;

    public BallView(Context context) {
        this(context, null);
    }

    public BallView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        band.setStyle(Paint.Style.STROKE);
        band.setStrokeCap(Paint.Cap.BUTT);
        orange.setStyle(Paint.Style.STROKE);
        orange.setStrokeCap(Paint.Cap.BUTT);
    }

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setGame(BallDrop game) {
        this.game = game;
        this.smoothIndex = game.index();
        this.overNotified = false;
        this.dragging = false;
        this.lastIndex = game.index();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (game == null || palette == null) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        long now = SystemClock.uptimeMillis();

        float cx = w / 2f;
        float ballLineY = h * 0.20f;
        float spacing = h * 0.155f;
        float radiusX = w * 0.40f;
        float radiusY = radiusX * 0.32f;
        float ballRadius = w * 0.046f;
        float bandWidth = Math.max(10f, h * 0.011f);

        smoothIndex += (game.index() - smoothIndex) * 0.26f;
        if (Math.abs(game.index() - smoothIndex) < 0.004f) {
            smoothIndex = game.index();
        }

        int bodyColor = palette.dark ? 0xFF4A443C : 0xFF8E7F70;
        int activeColor = palette.dark ? 0xFF6B6157 : 0xFFA8968A;
        int orangeColor = 0xFFE07A3F;
        band.setStrokeWidth(bandWidth);
        orange.setStrokeWidth(bandWidth);

        int total = game.layers().size();
        for (int i = 0; i < total; i++) {
            float y = ballLineY + (i - smoothIndex) * spacing;
            if (y - radiusY > h + 20f || y + radiusY < -20f) {
                continue;
            }
            BallDrop.Layer layer = game.layers().get(i);
            rect.set(cx - radiusX, y - radiusY, cx + radiusX, y + radiusY);

            float gapCenter = layer.gapCenterDegrees();
            float gapWidth = layer.gapWidthDegrees();
            band.setColor(i == game.index() ? activeColor : bodyColor);
            canvas.drawArc(rect, gapCenter + gapWidth / 2f, 360f - gapWidth, false, band);

            orange.setColor(orangeColor);
            for (int sector = 0; sector < BallDrop.SECTORS; sector++) {
                if (!layer.orangeAt(sector)) {
                    continue;
                }
                float angle = layer.rotationDegrees() - 180f
                        + (sector + 0.5f) * (360f / BallDrop.SECTORS);
                canvas.drawArc(rect, angle - 14f, 28f, false, orange);
            }
        }

        float currentY = ballLineY + (game.index() - smoothIndex) * spacing;
        float ballCenterY = currentY - radiusY - ballRadius * 0.85f;
        if (game.isOver()) {
            if (overAt == 0L) {
                overAt = now;
            }
            float t = Math.min(1f, (now - overAt) / 500f);
            ballCenterY += h * 0.10f * t * t;
            if (t >= 1f && !overNotified) {
                overNotified = true;
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener != null) {
                            listener.onGameOver(game.score());
                        }
                    }
                });
            }
        } else {
            overAt = 0L;
        }

        fill.setColor(0x33000000);
        canvas.drawOval(new RectF(cx - ballRadius * 1.1f, ballCenterY + ballRadius * 0.6f,
                cx + ballRadius * 1.1f, ballCenterY + ballRadius * 1.2f), fill);
        fill.setColor(0xFFF2B179);
        canvas.drawCircle(cx, ballCenterY, ballRadius, fill);
        fill.setColor(0x66FFFFFF);
        canvas.drawCircle(cx - ballRadius * 0.3f, ballCenterY - ballRadius * 0.32f,
                ballRadius * 0.28f, fill);

        if (Math.abs(game.index() - smoothIndex) > 0.004f || dragging || game.isOver()) {
            postInvalidateOnAnimation();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (game.isOver()) {
                    return false;
                }
                dragX = event.getX();
                dragging = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging || game.isOver()) {
                    return true;
                }
                float dx = event.getX() - dragX;
                dragX = event.getX();
                float radiusX = getWidth() * 0.40f;
                game.rotate(dx / radiusX * 1.5f);
                if (game.index() != lastIndex) {
                    lastIndex = game.index();
                    if (listener != null) {
                        listener.onAdvance(game.score());
                    }
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                if (game.isOver() && !overNotified) {
                    invalidate();
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }
}
