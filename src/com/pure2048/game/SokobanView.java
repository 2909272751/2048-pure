package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.Sokoban;

/** Canvas board for Sokoban, with a short slide animation per step. */
public final class SokobanView extends View {

    interface Listener {
        void onMove(int direction);
    }

    private static final long ANIM_MS = 110L;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private Sokoban game;
    private int hintBoxX = -1;
    private int hintBoxY = -1;
    private int hintToX = -1;
    private int hintToY = -1;
    private long hintAt;
    private Palette palette;
    private Listener listener;
    private float touchSlop;

    private float downX;
    private float downY;
    private boolean tracking;

    private int[] animBoxX = new int[0];
    private int[] animBoxY = new int[0];
    private int animPlayerX;
    private int animPlayerY;
    private long animStart;
    private boolean animating;

    public SokobanView(Context context) {
        this(context, null);
    }

    public SokobanView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        touchSlop = Math.max(12f * getResources().getDisplayMetrics().density,
                android.view.ViewConfiguration.get(context).getScaledTouchSlop());
        stroke.setStyle(Paint.Style.STROKE);
    }

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Highlights the box the player should push and where it will land. */
    void showHint(int boxX, int boxY, int toX, int toY) {
        this.hintBoxX = boxX;
        this.hintBoxY = boxY;
        this.hintToX = toX;
        this.hintToY = toY;
        this.hintAt = SystemClock.uptimeMillis();
        invalidate();
    }

    void clearHint() {
        hintBoxX = -1;
        hintToX = -1;
        invalidate();
    }

    void setGame(Sokoban game) {
        this.game = game;
        this.animating = false;
        requestLayout();
        invalidate();
    }

    void animateFrom(int playerX, int playerY, int[] boxX, int[] boxY) {
        clearHint();
        animPlayerX = playerX;
        animPlayerY = playerY;
        animBoxX = boxX;
        animBoxY = boxY;
        animStart = SystemClock.uptimeMillis();
        animating = true;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        int side;
        if (widthMode == MeasureSpec.UNSPECIFIED && heightMode == MeasureSpec.UNSPECIFIED) {
            side = (int) Ui.dp(getContext(), 320f);
        } else if (widthMode == MeasureSpec.UNSPECIFIED) {
            side = height;
        } else if (heightMode == MeasureSpec.UNSPECIFIED) {
            side = width;
        } else {
            side = Math.min(width, height);
        }
        setMeasuredDimension(side, side);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (game == null || palette == null) {
            return;
        }
        int cols = game.width();
        int rows = game.height();
        float w = getWidth();
        float h = getHeight();
        float pad = Ui.dp(getContext(), 6f);
        float cell = Math.min((w - pad * 2) / cols, (h - pad * 2) / rows);
        float left = (w - cell * cols) / 2f;
        float top = (h - cell * rows) / 2f;

        float progress = 1f;
        if (animating) {
            progress = Math.min(1f, (SystemClock.uptimeMillis() - animStart) / (float) ANIM_MS);
            if (progress >= 1f) {
                animating = false;
            }
        }
        float eased = progress * progress * (3f - 2f * progress);

        int wallColor = palette.dark ? 0xFF1B1815 : 0xFF9E8D7C;
        int floorColor = palette.cellBg;
        int targetColor = blend(0xFF000000, palette.accent, 0.55f);

        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                rect.set(left + x * cell, top + y * cell,
                        left + (x + 1) * cell, top + (y + 1) * cell);
                rect.inset(cell * 0.03f, cell * 0.03f);
                float radius = cell * 0.12f;
                if (game.isWall(x, y)) {
                    fill.setColor(wallColor);
                    canvas.drawRoundRect(rect, radius, radius, fill);
                } else {
                    fill.setColor(floorColor);
                    canvas.drawRoundRect(rect, radius, radius, fill);
                    if (game.isTarget(x, y)) {
                        fill.setColor(targetColor);
                        canvas.drawCircle(rect.centerX(), rect.centerY(), cell * 0.13f, fill);
                    }
                }
            }
        }

        for (int i = 0; i < game.boxCount(); i++) {
            float cellX = game.boxX(i);
            float cellY = game.boxY(i);
            if (animating && i < animBoxX.length) {
                cellX = lerp(animBoxX[i], cellX, eased);
                cellY = lerp(animBoxY[i], cellY, eased);
            }
            drawBox(canvas, left + (cellX + 0.5f) * cell, top + (cellY + 0.5f) * cell, cell,
                    game.isTarget((int) cellX, (int) cellY));
        }

        // Hint highlight: ring around the box, arrow to its destination.
        if (hintBoxX >= 0 && game != null && !game.isSolved()) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(
                    (SystemClock.uptimeMillis() - hintAt) / 180.0);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(cell * 0.07f);
            stroke.setColor(0xFF5B8DB8);
            stroke.setAlpha((int) (150 + 105 * pulse));
            rect.set(left + hintBoxX * cell + cell * 0.08f,
                    top + hintBoxY * cell + cell * 0.08f,
                    left + (hintBoxX + 1) * cell - cell * 0.08f,
                    top + (hintBoxY + 1) * cell - cell * 0.08f);
            canvas.drawRoundRect(rect, cell * 0.16f, cell * 0.16f, stroke);
            stroke.setAlpha(255);
            fill.setColor(0x555B8DB8);
            rect.set(left + hintToX * cell + cell * 0.22f,
                    top + hintToY * cell + cell * 0.22f,
                    left + (hintToX + 1) * cell - cell * 0.22f,
                    top + (hintToY + 1) * cell - cell * 0.22f);
            canvas.drawRoundRect(rect, cell * 0.14f, cell * 0.14f, fill);
        }

        float px = game.playerX();
        float py = game.playerY();
        if (animating) {
            px = lerp(animPlayerX, px, eased);
            py = lerp(animPlayerY, py, eased);
        }
        drawPlayer(canvas, left + (px + 0.5f) * cell, top + (py + 0.5f) * cell, cell);

        if (animating) {
            postInvalidateOnAnimation();
        }
    }

    private void drawBox(Canvas canvas, float cx, float cy, float cell, boolean onTarget) {
        float size = cell * 0.72f;
        rect.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
        fill.setColor(onTarget ? 0xFF6FA86F : 0xFFB08968);
        canvas.drawRoundRect(rect, cell * 0.12f, cell * 0.12f, fill);
        stroke.setColor(onTarget ? 0xFF54804F : 0xFF8A6A4E);
        stroke.setStrokeWidth(cell * 0.05f);
        rect.inset(cell * 0.1f, cell * 0.1f);
        canvas.drawRoundRect(rect, cell * 0.08f, cell * 0.08f, stroke);
    }

    private void drawPlayer(Canvas canvas, float cx, float cy, float cell) {
        fill.setColor(0xFF5B8DB8);
        canvas.drawCircle(cx, cy, cell * 0.33f, fill);
        fill.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx - cell * 0.11f, cy - cell * 0.08f, cell * 0.055f, fill);
        canvas.drawCircle(cx + cell * 0.11f, cy - cell * 0.08f, cell * 0.055f, fill);
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    private static int blend(int base, int overlay, float t) {
        int r = (int) (android.graphics.Color.red(base) * (1 - t) + android.graphics.Color.red(overlay) * t);
        int g = (int) (android.graphics.Color.green(base) * (1 - t) + android.graphics.Color.green(overlay) * t);
        int b = (int) (android.graphics.Color.blue(base) * (1 - t) + android.graphics.Color.blue(overlay) * t);
        return android.graphics.Color.rgb(r, g, b);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                tracking = true;
                return true;
            case MotionEvent.ACTION_UP:
                if (tracking) {
                    tracking = false;
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    if (Math.max(Math.abs(dx), Math.abs(dy)) > touchSlop) {
                        int direction;
                        if (Math.abs(dx) > Math.abs(dy)) {
                            direction = dx > 0 ? Sokoban.RIGHT : Sokoban.LEFT;
                        } else {
                            direction = dy > 0 ? Sokoban.DOWN : Sokoban.UP;
                        }
                        if (listener != null) {
                            listener.onMove(direction);
                        }
                        return true;
                    }
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                tracking = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
