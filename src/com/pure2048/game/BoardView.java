package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.pure2048.core.Game;
import com.pure2048.core.MoveResult;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The board. Everything is drawn on a single hardware accelerated canvas:
 * no layout inflation per tile, no per-tile animators, no allocations in
 * {@link #onDraw} apart from the score floats the player creates.
 *
 * <p>Animation: tiles slide for 90 ms and then merged/spawned tiles pop for
 * 80 ms. A new gesture interrupts the running animation, so fast players never
 * have to wait for the animation to finish.
 */
public final class BoardView extends View {

    public interface Listener {
        void onSwipe(int direction);
    }

    private static final long SLIDE_MS = 90L;
    private static final long POP_MS = 80L;
    private static final float ANIM_MS = (float) (SLIDE_MS + POP_MS);
    private static final float SLIDE_END = SLIDE_MS / ANIM_MS;
    private static final float APPEAR_MS = 200f;
    private static final float FLOAT_MS = 620f;

    private static final String[] LABELS = new String[31];

    static {
        for (int i = 1; i <= 30; i++) {
            LABELS[i] = Integer.toString(1 << i);
        }
    }

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint floatPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();
    private final RectF boardRect = new RectF();
    private final RectF tileRect = new RectF();
    private final RectF fromRect = new RectF();
    private final RectF toRect = new RectF();
    private final List<ScoreFloat> scoreFloats = new ArrayList<ScoreFloat>();

    private Palette palette;
    private Listener listener;

    private int size = 4;
    private int[] cells = new int[16];

    private float boardLeft;
    private float boardTop;
    private float boardWidth;
    private float boardRadius;
    private float pad;
    private float gap;
    private float cell;
    private float tileRadius;
    private float touchSlop;

    private float downX;
    private float downY;
    private boolean dragging;
    private boolean consumed;

    private Anim anim;
    private long appearAt;

    public BoardView(Context context) {
        this(context, null);
    }

    public BoardView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public BoardView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        setClickable(true);
        setFocusable(true);
        textPaint.setTypeface(Ui.medium());
        textPaint.setTextAlign(Paint.Align.CENTER);
        floatPaint.setTypeface(Ui.medium());
        floatPaint.setTextAlign(Paint.Align.CENTER);
        touchSlop = Math.max(ViewConfiguration.get(context).getScaledTouchSlop(),
                Ui.dp(context, 10f));
    }

    // ------------------------------------------------------------------- API

    public void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setBoardSize(int newSize) {
        this.size = newSize;
        this.cells = new int[newSize * newSize];
        this.anim = null;
        this.appearAt = 0L;
        requestLayout();
        invalidate();
    }

    /** Replaces the board without animation (undo, size switch, first draw). */
    public void setBoard(int[] newCells) {
        this.cells = newCells.clone();
        this.anim = null;
        this.appearAt = 0L;
        invalidate();
    }

    /** Replaces the board and pops every tile in (new game). */
    public void setBoardAnimated(int[] newCells) {
        this.cells = newCells.clone();
        this.anim = null;
        this.appearAt = SystemClock.uptimeMillis();
        invalidate();
    }

    public void animateMove(MoveResult result, int[] post, Runnable onSettled) {
        this.cells = post.clone();
        this.anim = new Anim(result, SystemClock.uptimeMillis(), onSettled);
        this.appearAt = 0L;
        invalidate();
    }

    /** Jumps to the end of the running animation; the settled callback still runs. */
    public void finishAnimationNow() {
        Anim running = anim;
        if (running == null) {
            return;
        }
        anim = null;
        invalidate();
        if (running.onSettled != null) {
            post(running.onSettled);
        }
    }

    public boolean isAnimating() {
        return anim != null;
    }

    /** Floating "+16" above a merge. */
    public void showScoreFloat(long gained, int cellIndex) {
        if (gained <= 0 || palette == null || cellIndex < 0) {
            return;
        }
        computeGeometry();
        cellRect(cellIndex, tileRect);
        scoreFloats.add(new ScoreFloat("+" + gained, tileRect.centerX(),
                tileRect.top + tileRect.height() * 0.30f, SystemClock.uptimeMillis()));
        invalidate();
    }

    // -------------------------------------------------------------- measuring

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

    private void computeGeometry() {
        int width = getWidth();
        int height = getHeight();
        float side = Math.min(width, height);
        if (side <= 0f) {
            return;
        }
        float offsetX = (width - side) * 0.5f;
        float offsetY = (height - side) * 0.5f;
        float margin = side * 0.012f;
        boardLeft = offsetX + margin;
        boardTop = offsetY + margin;
        boardWidth = side - margin * 2f;
        boardRadius = side * 0.035f;
        pad = side * 0.030f;
        gap = side * 0.021f;
        cell = (boardWidth - pad * 2f - gap * (size - 1)) / size;
        tileRadius = cell * 0.11f;
        boardRect.set(boardLeft, boardTop, boardLeft + boardWidth, boardTop + boardWidth);
    }

    private void cellRect(int index, RectF out) {
        int row = index / size;
        int col = index % size;
        float x = boardLeft + pad + col * (cell + gap);
        float y = boardTop + pad + row * (cell + gap);
        out.set(x, y, x + cell, y + cell);
    }

    // ------------------------------------------------------------------ draw

    @Override
    protected void onDraw(Canvas canvas) {
        if (palette == null || size <= 0 || cells.length != size * size) {
            return;
        }
        computeGeometry();
        if (cell <= 0f) {
            return;
        }
        long now = SystemClock.uptimeMillis();

        fillPaint.setColor(palette.boardBg);
        canvas.drawRoundRect(boardRect, boardRadius, boardRadius, fillPaint);

        fillPaint.setColor(palette.cellBg);
        int total = size * size;
        for (int i = 0; i < total; i++) {
            cellRect(i, tileRect);
            canvas.drawRoundRect(tileRect, tileRadius, tileRadius, fillPaint);
        }

        boolean keepDrawing = false;
        if (anim != null) {
            float progress = (now - anim.start) / ANIM_MS;
            if (progress >= 1f) {
                Anim done = anim;
                anim = null;
                drawCommitted(canvas, now);
                if (done.onSettled != null) {
                    post(done.onSettled);
                }
            } else if (progress < SLIDE_END) {
                drawSlide(canvas, easeOut(progress / SLIDE_END));
                keepDrawing = true;
            } else {
                drawPop(canvas, (progress - SLIDE_END) / (1f - SLIDE_END));
                keepDrawing = true;
            }
        } else {
            drawCommitted(canvas, now);
        }

        keepDrawing |= drawScoreFloats(canvas, now);
        if (keepDrawing) {
            postInvalidateOnAnimation();
        }
    }

    private void drawCommitted(Canvas canvas, long now) {
        float scale = 1f;
        if (appearAt > 0L) {
            float t = (now - appearAt) / APPEAR_MS;
            if (t >= 1f) {
                appearAt = 0L;
            } else {
                scale = 0.55f + 0.45f * easeOutBack(t);
            }
        }
        for (int i = 0; i < cells.length; i++) {
            int value = cells[i];
            if (value == 0) {
                continue;
            }
            cellRect(i, tileRect);
            drawTile(canvas, tileRect.centerX(), tileRect.centerY(), cell, value, scale);
        }
    }

    private void drawSlide(Canvas canvas, float t) {
        MoveResult result = anim.result;
        for (int i = 0; i < result.count; i++) {
            cellRect(result.src[i], fromRect);
            cellRect(result.dst[i], toRect);
            float x = fromRect.centerX() + (toRect.centerX() - fromRect.centerX()) * t;
            float y = fromRect.centerY() + (toRect.centerY() - fromRect.centerY()) * t;
            drawTile(canvas, x, y, cell, result.values[i], 1f);
        }
    }

    private void drawPop(Canvas canvas, float q) {
        MoveResult result = anim.result;
        for (int i = 0; i < cells.length; i++) {
            int value = cells[i];
            if (value == 0) {
                continue;
            }
            float scale = 1f;
            if (i == result.spawnCell) {
                scale = 0.35f + 0.65f * easeOutBack(q);
            } else if (result.isMergedDestination(i)) {
                scale = 1f + 0.15f * (float) Math.sin(Math.PI * q);
            }
            cellRect(i, tileRect);
            drawTile(canvas, tileRect.centerX(), tileRect.centerY(), cell, value, scale);
        }
    }

    private void drawTile(Canvas canvas, float centerX, float centerY, float cellSize,
                          int value, float scale) {
        float half = cellSize * scale * 0.5f;
        tileRect.set(centerX - half, centerY - half, centerX + half, centerY + half);
        fillPaint.setColor(palette.tileColor(value));
        float radius = tileRadius * Math.max(scale, 0.5f);
        canvas.drawRoundRect(tileRect, radius, radius, fillPaint);

        String label = labelFor(value);
        float textSize = fitTextSize(label, cellSize * Math.min(scale, 1.02f));
        textPaint.setTextSize(textSize);
        textPaint.setColor(palette.tileTextColor(value));
        textPaint.getFontMetrics(fontMetrics);
        float baseline = centerY - (fontMetrics.ascent + fontMetrics.descent) * 0.5f;
        canvas.drawText(label, centerX, baseline, textPaint);
    }

    private float fitTextSize(String label, float tileSize) {
        int digits = label.length();
        float base;
        if (digits <= 2) {
            base = tileSize * 0.46f;
        } else if (digits == 3) {
            base = tileSize * 0.37f;
        } else if (digits == 4) {
            base = tileSize * 0.30f;
        } else if (digits == 5) {
            base = tileSize * 0.24f;
        } else {
            base = tileSize * 0.20f;
        }
        textPaint.setTextSize(base);
        float width = textPaint.measureText(label);
        float limit = tileSize * 0.86f;
        if (width > limit) {
            base *= limit / width;
        }
        return base;
    }

    private boolean drawScoreFloats(Canvas canvas, long now) {
        if (scoreFloats.isEmpty()) {
            return false;
        }
        boolean alive = false;
        float rise = Ui.dp(getContext(), 26f);
        float textSize = Ui.dp(getContext(), 16f);
        Iterator<ScoreFloat> iterator = scoreFloats.iterator();
        while (iterator.hasNext()) {
            ScoreFloat item = iterator.next();
            float t = (now - item.start) / FLOAT_MS;
            if (t >= 1f) {
                iterator.remove();
                continue;
            }
            alive = true;
            int alpha = (int) (255f * (1f - t) * (1f - t));
            floatPaint.setTextSize(textSize);
            floatPaint.setColor(palette.scoreFloat);
            floatPaint.setAlpha(Math.max(0, Math.min(255, alpha)));
            canvas.drawText(item.text, item.x, item.y - rise * t, floatPaint);
        }
        return alive;
    }

    private static String labelFor(int value) {
        int log = Integer.numberOfTrailingZeros(value);
        if (log > 0 && log < LABELS.length && LABELS[log] != null) {
            return LABELS[log];
        }
        return Integer.toString(value);
    }

    private static float easeOut(float t) {
        float inv = 1f - t;
        return 1f - inv * inv;
    }

    private static float easeOutBack(float t) {
        if (t <= 0f) {
            return 0f;
        }
        if (t >= 1f) {
            return 1f;
        }
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    // ----------------------------------------------------------------- touch

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                dragging = true;
                consumed = false;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging || consumed) {
                    return true;
                }
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (Math.abs(dx) < touchSlop && Math.abs(dy) < touchSlop) {
                    return true;
                }
                consumed = true;
                dispatchSwipe(dx, dy);
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging && !consumed) {
                    float upDx = event.getX() - downX;
                    float upDy = event.getY() - downY;
                    if (Math.max(Math.abs(upDx), Math.abs(upDy)) > touchSlop * 0.8f) {
                        dispatchSwipe(upDx, upDy);
                    } else {
                        performClick();
                    }
                }
                dragging = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void dispatchSwipe(float dx, float dy) {
        if (listener == null) {
            return;
        }
        int direction;
        if (Math.abs(dx) > Math.abs(dy)) {
            direction = dx > 0f ? Game.RIGHT : Game.LEFT;
        } else {
            direction = dy > 0f ? Game.DOWN : Game.UP;
        }
        listener.onSwipe(direction);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    // ----------------------------------------------------------- inner types

    private static final class Anim {
        final MoveResult result;
        final long start;
        final Runnable onSettled;

        Anim(MoveResult result, long start, Runnable onSettled) {
            this.result = result;
            this.start = start;
            this.onSettled = onSettled;
        }
    }

    private static final class ScoreFloat {
        final String text;
        final float x;
        final float y;
        final long start;

        ScoreFloat(String text, float x, float y, long start) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.start = start;
        }
    }
}
