package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.BallDrop;

import java.util.ArrayList;
import java.util.List;

/** Ring tower for "Happy balls": spin the current ring, drop through the gap. */
public final class BallView extends View {

    interface Listener {
        void onAdvance(int score);

        void onGameOver(int score);
    }

    private static final class FloatText {
        float x;
        float y;
        float life;
        String text;
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();
    private final RectF shadowRect = new RectF();
    private final List<FloatText> floats = new ArrayList<FloatText>();

    private BallDrop game;
    private Palette palette;
    private Listener listener;

    private float smoothIndex;
    private float dragX;
    private boolean dragging;
    private boolean overNotified;
    private long overAt;
    private long deathAt;
    private int lastIndex;
    private int lastScore;
    private float velocity;
    private long lastFrame;

    public BallView(Context context) {
        this(context, null);
    }

    public BallView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.medium());
        band.setStyle(Paint.Style.STROKE);
        band.setStrokeCap(Paint.Cap.BUTT);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2f);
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
        this.lastScore = game.score();
        this.velocity = 0f;
        this.overAt = 0L;
        this.deathAt = 0L;
        this.floats.clear();
        this.lastFrame = SystemClock.uptimeMillis();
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
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;

        // Rotation inertia after a flick.
        if (!dragging && !game.isOver() && Math.abs(velocity) > 0.04f) {
            game.rotate(velocity * dt);
            velocity *= Math.pow(0.86f, dt * 60f);
            if (game.index() != lastIndex) {
                velocity = 0f;
            }
        }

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

        int total = game.layers().size();
        for (int i = 0; i < total; i++) {
            float y = ballLineY + (i - smoothIndex) * spacing;
            if (y - radiusY > h + 20f || y + radiusY < -20f) {
                continue;
            }
            drawRing(canvas, game.layers().get(i), cx, y, radiusX, radiusY, bandWidth,
                    i == game.index(), now);
        }

        float currentY = ballLineY + (game.index() - smoothIndex) * spacing;
        float ballCenterY = currentY - radiusY - ballRadius * 0.85f;
        float bob = (float) Math.sin(now / 260.0) * Ui.dp(getContext(), 1.6f);
        ballCenterY += bob;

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

        if (game.gapAligned() && !game.isOver()) {
            fill.setShader(new RadialGradient(cx, currentY - radiusY, radiusX * 0.55f,
                    0x55FFC15E, 0x00FFC15E, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, currentY - radiusY, radiusX * 0.55f, fill);
            fill.setShader(null);
        }

        drawBall(canvas, cx, ballCenterY, ballRadius);

        updateAndDrawFloats(canvas, dt);

        if (game.isOver()) {
            if (deathAt == 0L) {
                deathAt = now;
            }
            float alpha = Math.max(0f, 1f - (now - deathAt) / 420f);
            if (alpha > 0f) {
                fill.setColor(0xFFE05A3F);
                fill.setAlpha((int) (80 * alpha));
                canvas.drawRect(0, 0, w, h, fill);
                fill.setAlpha(255);
            }
        }

        if (Math.abs(game.index() - smoothIndex) > 0.004f || dragging || game.isOver()
                || Math.abs(velocity) > 0.04f || !floats.isEmpty()) {
            postInvalidateOnAnimation();
        }
    }

    private void drawRing(Canvas canvas, BallDrop.Layer layer, float cx, float y,
                          float radiusX, float radiusY, float bandWidth,
                          boolean active, long now) {
        rect.set(cx - radiusX, y - radiusY, cx + radiusX, y + radiusY);
        float gapCenter = layer.gapCenterDegrees();
        float gapWidth = layer.gapWidthDegrees();
        float start = gapCenter + gapWidth / 2f;
        float sweep = 360f - gapWidth;

        int base = palette.dark ? 0xFF4A443C : 0xFF8E7F70;
        int top = active ? (palette.dark ? 0xFF6B6157 : 0xFFA8968A) : base;
        int side = shade(top, palette.dark ? 0.62f : 0.78f);

        // Underside (thickness).
        band.setStrokeWidth(bandWidth * 1.05f);
        band.setColor(side);
        canvas.save();
        canvas.translate(0, bandWidth * 0.55f);
        canvas.drawArc(rect, start, sweep, false, band);
        canvas.restore();

        // Top face.
        band.setStrokeWidth(bandWidth);
        band.setColor(top);
        canvas.drawArc(rect, start, sweep, false, band);

        // Soft highlight on the top edge.
        stroke.setStrokeWidth(Math.max(1.5f, bandWidth * 0.16f));
        stroke.setColor(0x33FFFFFF);
        canvas.drawArc(rect, start, sweep, false, stroke);

        // Orange danger segments.
        if (active) {
            band.setStrokeWidth(bandWidth * 0.92f);
            int pulse = (int) (208 + 40 * Math.sin(now / 220.0));
            band.setColor(android.graphics.Color.argb(255, 224, pulse, 63));
            for (int sector = 0; sector < BallDrop.SECTORS; sector++) {
                if (!layer.orangeAt(sector)) {
                    continue;
                }
                float angle = layer.rotationDegrees() - 180f
                        + (sector + 0.5f) * (360f / BallDrop.SECTORS);
                canvas.drawArc(rect, angle - 14f, 28f, false, band);
            }
        }
    }

    private void drawBall(Canvas canvas, float cx, float cy, float radius) {
        // Contact shadow on the ring.
        fill.setColor(0x33000000);
        shadowRect.set(cx - radius * 1.15f, cy + radius * 0.55f,
                cx + radius * 1.15f, cy + radius * 1.25f);
        canvas.drawOval(shadowRect, fill);

        fill.setShader(new RadialGradient(cx - radius * 0.35f, cy - radius * 0.4f,
                radius * 1.8f, 0xFFFFD9A8, 0xFFE8873F, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius, fill);
        fill.setShader(null);

        fill.setColor(0x88FFFFFF);
        canvas.drawCircle(cx - radius * 0.32f, cy - radius * 0.38f, radius * 0.26f, fill);
    }

    private void spawnFloat(float x, float y, String label) {
        FloatText item = new FloatText();
        item.x = x;
        item.y = y;
        item.life = 0.9f;
        item.text = label;
        floats.add(item);
    }

    private void updateAndDrawFloats(Canvas canvas, float dt) {
        for (int i = floats.size() - 1; i >= 0; i--) {
            FloatText item = floats.get(i);
            item.life -= dt;
            if (item.life <= 0f) {
                floats.remove(i);
                continue;
            }
            item.y -= Ui.dp(getContext(), 30f) * dt;
            float alpha = Math.max(0f, Math.min(1f, item.life / 0.9f));
            text.setColor(palette.accent);
            text.setAlpha((int) (255 * alpha));
            text.setTextSize(Ui.dp(getContext(), 18f));
            canvas.drawText(item.text, item.x, item.y, text);
        }
        text.setAlpha(255);
    }

    private static int shade(int color, float factor) {
        int r = (int) (android.graphics.Color.red(color) * factor);
        int g = (int) (android.graphics.Color.green(color) * factor);
        int b = (int) (android.graphics.Color.blue(color) * factor);
        return android.graphics.Color.rgb(r, g, b);
    }

    private void onAdvanced() {
        if (game.score() > lastScore) {
            int delta = game.score() - lastScore;
            spawnFloat(getWidth() / 2f, getHeight() * 0.20f, "+" + delta);
            lastScore = game.score();
            if (listener != null) {
                listener.onAdvance(game.score());
            }
        }
        lastIndex = game.index();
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
                velocity = 0f;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging || game.isOver()) {
                    return true;
                }
                float dx = event.getX() - dragX;
                dragX = event.getX();
                float radiusX = getWidth() * 0.40f;
                float delta = dx / radiusX * 1.5f;
                game.rotate(delta);
                velocity = Math.max(-14f, Math.min(14f, delta * 22f));
                if (game.index() != lastIndex) {
                    onAdvanced();
                    velocity = 0f;
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                if (game.index() != lastIndex) {
                    onAdvanced();
                }
                if (game.isOver()) {
                    invalidate();
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }
}
