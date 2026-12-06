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

import com.pure2048.games.JumpGame;

import java.util.ArrayList;
import java.util.List;

/** Polished side view "jump jump": charge, hop, perfect combos and particles. */
public final class JumpView extends View {

    interface Listener {
        void onJumpResult(boolean perfect, boolean landed, int score, int combo);

        void onGameOver(int score);
    }

    private static final long CHARGE_MS = 1100L;
    private static final long JUMP_MS = 360L;
    private static final long FALL_MS = 550L;

    private static final int[] BLOCK_ACCENTS = {0xFFF2B179, 0xFF9EC5E8, 0xFF9FD8CB, 0xFFE8B4A0};

    private static final class Particle {
        float x;
        float y;
        float vx;
        float vy;
        float life;
        float maxLife;
        int color;
    }

    private static final class FloatText {
        float x;
        float y;
        float life;
        String text;
        int color;
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();
    private final List<Particle> particles = new ArrayList<Particle>();
    private final List<FloatText> floats = new ArrayList<FloatText>();

    private JumpGame game;
    private Palette palette;
    private Listener listener;

    private float cameraX;
    private boolean charging;
    private long chargeStart;
    private boolean animating;
    private boolean falling;
    private long animStart;
    private long fallStart;
    private float animFrom;
    private float animTo;
    private boolean animOver;
    private boolean overNotified;
    private float chargeValue;
    private long lastFrame;

    public JumpView(Context context) {
        this(context, null);
    }

    public JumpView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.medium());
        stroke.setStyle(Paint.Style.STROKE);
    }

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setGame(JumpGame game) {
        this.game = game;
        this.cameraX = game.playerX() * worldScale() - getWidth() * 0.30f;
        this.animating = false;
        this.falling = false;
        this.overNotified = false;
        this.charging = false;
        this.particles.clear();
        this.floats.clear();
        this.lastFrame = SystemClock.uptimeMillis();
        invalidate();
    }

    private float worldScale() {
        return getResources().getDisplayMetrics().density;
    }

    private float baseline() {
        return getHeight() * 0.66f;
    }

    private float dx(float dp) {
        return Ui.dp(getContext(), dp);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (game == null || palette == null) {
            return;
        }
        final float scale = worldScale();
        final float w = getWidth();
        final float h = getHeight();
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;

        drawBackground(canvas, w, h);

        if (game.isOver() && !falling && !animating) {
            falling = true;
            fallStart = now;
        }

        float target = game.playerX() * scale - w * 0.30f;
        cameraX += (target - cameraX) * 0.20f;

        float baseline = baseline();
        int count = game.platforms().size();
        for (int i = 0; i < count; i++) {
            JumpGame.Platform platform = game.platforms().get(i);
            float left = platform.left() * scale - cameraX;
            float right = platform.right() * scale - cameraX;
            float margin = dx(30f);
            if (right < -margin || left > w + margin) {
                continue;
            }
            drawPlatform(canvas, left, right, baseline, platform.height, i);
        }

        float playerX;
        float lift = 0f;
        float fallDrop = 0f;
        if (animating) {
            float t = Math.min(1f, (now - animStart) / (float) JUMP_MS);
            float worldX = animFrom + (animTo - animFrom) * t;
            playerX = worldX * scale - cameraX;
            lift = (float) Math.sin(Math.PI * t) * dx(150f);
            if (t >= 1f) {
                animating = false;
                if (animOver) {
                    falling = true;
                    fallStart = now;
                }
            }
        } else {
            playerX = game.playerX() * scale - cameraX;
        }
        if (falling) {
            float t = Math.min(1f, (now - fallStart) / (float) FALL_MS);
            fallDrop = dx(280f) * t * t;
            if (t >= 1f && !overNotified) {
                overNotified = true;
                final int finalScore = game.score();
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener != null) {
                            listener.onGameOver(finalScore);
                        }
                    }
                });
            }
        }

        float squash = 1f;
        if (charging) {
            chargeValue = Math.min(1f, (now - chargeStart) / (float) CHARGE_MS);
            squash = 1f - 0.38f * chargeValue;
        }
        drawPlayer(canvas, playerX, baseline - lift + fallDrop, squash, now);

        if (charging) {
            drawChargeRing(canvas, playerX, baseline - lift + fallDrop);
        }

        updateAndDrawEffects(canvas, dt, now);

        if (animating || falling || charging || !particles.isEmpty() || !floats.isEmpty()
                || Math.abs(target - cameraX) > 1f) {
            postInvalidateOnAnimation();
        }
    }

    private void drawBackground(Canvas canvas, float w, float h) {
        int top = palette.dark ? 0xFF23201C : 0xFFF7F2E8;
        int bottom = palette.dark ? 0xFF15130F : 0xFFEDE4D5;
        fill.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, fill);
        fill.setShader(null);

        // Soft horizon band.
        fill.setColor(palette.dark ? 0x22000000 : 0x0F000000);
        canvas.drawRect(0, baseline() + dx(40f), w, h, fill);
    }

    private void drawPlatform(Canvas canvas, float left, float right, float baseline,
                              float heightFactor, int index) {
        float depth = dx(22f) * heightFactor;
        float radius = dx(9f);
        int accent = blend(BLOCK_ACCENTS[index % BLOCK_ACCENTS.length], palette.bg,
                palette.dark ? 0.45f : 0.12f);

        // Ground shadow.
        fill.setColor(palette.dark ? 0x44000000 : 0x1A000000);
        rect.set(left + dx(5f), baseline + depth + dx(3f), right + dx(5f), baseline + depth + dx(13f));
        canvas.drawRoundRect(rect, radius, radius, fill);

        // Body.
        fill.setShader(new LinearGradient(0, baseline, 0, baseline + depth,
                blend(accent, 0xFF000000, 0.18f), blend(accent, 0xFF000000, 0.34f),
                Shader.TileMode.CLAMP));
        rect.set(left, baseline + dx(2f), right, baseline + depth);
        canvas.drawRoundRect(rect, radius, radius, fill);
        fill.setShader(null);

        // Top face.
        fill.setShader(new LinearGradient(0, baseline - dx(7f), 0, baseline + dx(9f),
                blend(accent, 0xFFFFFFFF, 0.30f), accent, Shader.TileMode.CLAMP));
        rect.set(left, baseline - dx(7f), right, baseline + dx(9f));
        canvas.drawRoundRect(rect, radius, radius, fill);
        fill.setShader(null);
    }

    private void drawPlayer(Canvas canvas, float cx, float feet, float squash, long now) {
        float bodyW = dx(26f) * (1f + (1f - squash) * 0.45f);
        float bodyH = dx(34f) * squash;
        float baseY = feet - dx(2f);

        fill.setColor(palette.dark ? 0x55000000 : 0x22000000);
        canvas.drawOval(new RectF(cx - bodyW * 0.8f, baseY - dx(3f),
                cx + bodyW * 0.8f, baseY + dx(6f)), fill);

        // Body.
        fill.setShader(new LinearGradient(0, baseY - bodyH, 0, baseY,
                0xFF7FA8CB, 0xFF4E7FA8, Shader.TileMode.CLAMP));
        rect.set(cx - bodyW / 2f, baseY - bodyH, cx + bodyW / 2f, baseY);
        canvas.drawRoundRect(rect, bodyW * 0.34f, bodyW * 0.34f, fill);
        fill.setShader(null);

        // Head.
        float headR = bodyW * 0.34f;
        fill.setShader(new RadialGradient(cx - headR * 0.3f, baseY - bodyH - headR * 0.4f,
                headR * 1.6f, 0xFF9CC1DE, 0xFF5B8DB8, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, baseY - bodyH - headR * 0.25f, headR, fill);
        fill.setShader(null);

        // Eyes.
        fill.setColor(0xCC1C2A33);
        float eyeY = baseY - bodyH - headR * 0.45f;
        canvas.drawCircle(cx - headR * 0.32f, eyeY, Math.max(1.5f, headR * 0.11f), fill);
        canvas.drawCircle(cx + headR * 0.32f, eyeY, Math.max(1.5f, headR * 0.11f), fill);

        // Charge ring.
        if (charging) {
            float progress = Math.min(1f, (now - chargeStart) / (float) CHARGE_MS);
            stroke.setStrokeWidth(dx(3f));
            stroke.setColor(palette.accent);
            rect.set(cx - dx(26f) - dx(10f) * progress, baseY - dx(9f),
                    cx + dx(26f) + dx(10f) * progress, baseY + dx(7f));
            canvas.drawArc(rect, 200f, 140f + 80f * progress, false, stroke);
        }
    }

    private void drawChargeRing(Canvas canvas, float cx, float feet) {
        float progress = Math.min(1f, (SystemClock.uptimeMillis() - chargeStart) / (float) CHARGE_MS);
        fill.setColor(blend(palette.accent, palette.bg, 1f - progress));
        fill.setAlpha((int) (90 + 120 * progress));
        canvas.drawCircle(cx, feet - dx(2f), dx(6f) + dx(4f) * progress, fill);
        fill.setAlpha(255);
    }

    private void updateAndDrawEffects(Canvas canvas, float dt, long now) {
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle particle = particles.get(i);
            particle.life -= dt;
            if (particle.life <= 0f) {
                particles.remove(i);
                continue;
            }
            particle.x += particle.vx * dt;
            particle.y += particle.vy * dt;
            particle.vy += dx(420f) * dt;
            float alpha = Math.max(0f, particle.life / particle.maxLife);
            fill.setColor(particle.color);
            fill.setAlpha((int) (255 * alpha));
            canvas.drawCircle(particle.x, particle.y, dx(2.6f), fill);
        }
        fill.setAlpha(255);

        for (int i = floats.size() - 1; i >= 0; i--) {
            FloatText item = floats.get(i);
            item.life -= dt;
            if (item.life <= 0f) {
                floats.remove(i);
                continue;
            }
            item.y -= dx(34f) * dt;
            float alpha = Math.max(0f, Math.min(1f, item.life / 0.9f));
            text.setColor(item.color);
            text.setAlpha((int) (255 * alpha));
            text.setTextSize(dx(19f));
            canvas.drawText(item.text, item.x, item.y, text);
        }
        text.setAlpha(255);
    }

    private void spawnPerfect(float screenX, float feet, int gained, int combo) {
        for (int i = 0; i < 12; i++) {
            Particle particle = new Particle();
            particle.x = screenX;
            particle.y = feet - dx(4f);
            double angle = -Math.PI / 2 + (Math.random() - 0.5) * 2.2;
            float speed = dx(90f) + (float) Math.random() * dx(120f);
            particle.vx = (float) Math.cos(angle) * speed;
            particle.vy = (float) Math.sin(angle) * speed;
            particle.maxLife = 0.5f + (float) Math.random() * 0.35f;
            particle.life = particle.maxLife;
            particle.color = BLOCK_ACCENTS[i % BLOCK_ACCENTS.length];
            particles.add(particle);
        }
        FloatText item = new FloatText();
        item.x = screenX;
        item.y = feet - dx(58f);
        item.text = "+" + gained + (combo > 1 ? "  完美×" + combo : "");
        item.life = 0.9f;
        item.color = palette.accent;
        floats.add(item);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (game.isOver() || animating || falling) {
                    return false;
                }
                charging = true;
                chargeStart = SystemClock.uptimeMillis();
                chargeValue = 0f;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (charging) {
                    charging = false;
                    float charge = Math.min(1f, (SystemClock.uptimeMillis() - chargeStart) / (float) CHARGE_MS);
                    JumpGame.JumpResult result = game.jump(charge);
                    animating = true;
                    animOver = result.over;
                    animStart = SystemClock.uptimeMillis();
                    animFrom = result.fromX;
                    animTo = result.toX;
                    if (result.landed && result.perfect) {
                        spawnPerfect(result.toX * worldScale() - cameraX, baseline(),
                                result.gained, result.combo);
                    }
                    if (listener != null) {
                        listener.onJumpResult(result.perfect, result.landed, game.score(), result.combo);
                    }
                    invalidate();
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private static int blend(int base, int overlay, float t) {
        int r = (int) (android.graphics.Color.red(base) * (1 - t) + android.graphics.Color.red(overlay) * t);
        int g = (int) (android.graphics.Color.green(base) * (1 - t) + android.graphics.Color.green(overlay) * t);
        int b = (int) (android.graphics.Color.blue(base) * (1 - t) + android.graphics.Color.blue(overlay) * t);
        return android.graphics.Color.rgb(r, g, b);
    }
}
