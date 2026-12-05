package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.JumpGame;

/** Side view "jump jump": hold to charge, release to hop. */
public final class JumpView extends View {

    interface Listener {
        void onJumpResult(boolean perfect, boolean landed, int score);

        void onGameOver(int score);
    }

    private static final long CHARGE_MS = 1100L;
    private static final long JUMP_MS = 360L;
    private static final long FALL_MS = 550L;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();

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

    public JumpView(Context context) {
        this(context, null);
    }

    public JumpView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        text.setTextAlign(Paint.Align.CENTER);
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
        this.cameraX = game.playerX() * worldScale() - getWidth() * 0.32f;
        this.animating = false;
        this.falling = false;
        this.overNotified = false;
        this.charging = false;
        invalidate();
    }

    private float worldScale() {
        return getResources().getDisplayMetrics().density;
    }

    private float baseline() {
        return getHeight() * 0.64f;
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

        int top = palette.dark ? 0xFF221F1B : 0xFFF6F1E7;
        int bottom = palette.bg;
        fill.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, fill);
        fill.setShader(null);

        if (game.isOver() && !falling && !animating) {
            falling = true;
            fallStart = now;
        }

        float target = game.playerX() * scale - w * 0.32f;
        cameraX += (target - cameraX) * 0.18f;

        float baseline = baseline();
        float blockHeight = dx(30f);
        int blockColor = palette.dark ? 0xFF3A3531 : 0xFFB7A99C;
        int blockTop = palette.dark ? 0xFF5B5249 : 0xFFD8CCBC;
        int shadow = palette.dark ? 0x33000000 : 0x1A000000;

        for (JumpGame.Platform platform : game.platforms()) {
            float left = platform.left() * scale - cameraX;
            float right = platform.right() * scale - cameraX;
            if (right < -dx(24f) || left > w + dx(24f)) {
                continue;
            }
            fill.setColor(shadow);
            rect.set(left + dx(4f), baseline + dx(6f), right + dx(4f), baseline + blockHeight);
            canvas.drawRoundRect(rect, dx(8f), dx(8f), fill);
            fill.setColor(blockColor);
            rect.set(left, baseline, right, baseline + blockHeight);
            canvas.drawRoundRect(rect, dx(8f), dx(8f), fill);
            fill.setColor(blockTop);
            rect.set(left, baseline, right, baseline + dx(9f));
            canvas.drawRoundRect(rect, dx(8f), dx(8f), fill);
        }

        float playerX;
        float lift = 0f;
        float fallDrop = 0f;
        if (animating) {
            float t = Math.min(1f, (now - animStart) / (float) JUMP_MS);
            float worldX = animFrom + (animTo - animFrom) * t;
            playerX = worldX * scale - cameraX;
            lift = (float) Math.sin(Math.PI * t) * dx(130f);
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
            fallDrop = dx(260f) * t * t;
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

        float playerWidth = dx(26f);
        float playerHeight = dx(42f);
        float playerBottom = baseline - lift + fallDrop;
        float playerTop = playerBottom - playerHeight;

        fill.setColor(shadow);
        canvas.drawOval(new RectF(playerX - playerWidth * 0.75f, baseline - dx(4f),
                playerX + playerWidth * 0.75f, baseline + dx(6f)), fill);

        rect.set(playerX - playerWidth / 2f, playerTop, playerX + playerWidth / 2f, playerBottom);
        fill.setColor(0xFF5B8DB8);
        canvas.drawRoundRect(rect, playerWidth * 0.34f, playerWidth * 0.34f, fill);
        fill.setColor(0xFF7FA8CB);
        canvas.drawCircle(playerX, playerTop + playerWidth * 0.28f, playerWidth * 0.32f, fill);

        if (charging) {
            chargeValue = Math.min(1f, (SystemClock.uptimeMillis() - chargeStart) / (float) CHARGE_MS);
            float barWidth = dx(56f);
            rect.set(playerX - barWidth / 2f, playerTop - dx(24f),
                    playerX + barWidth / 2f, playerTop - dx(16f));
            fill.setColor(shadow);
            canvas.drawRoundRect(rect, dx(4f), dx(4f), fill);
            rect.set(playerX - barWidth / 2f, playerTop - dx(24f),
                    playerX - barWidth / 2f + barWidth * chargeValue, playerTop - dx(16f));
            fill.setColor(palette.accent);
            canvas.drawRoundRect(rect, dx(4f), dx(4f), fill);
        }

        if (animating || falling || charging || Math.abs(target - cameraX) > 1f) {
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
                    if (listener != null) {
                        listener.onJumpResult(result.perfect, result.landed, game.score());
                    }
                    invalidate();
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }
}
