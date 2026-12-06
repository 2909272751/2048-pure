package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.NumberPuzzle;

/** Canvas board for the sliding number puzzle with a short slide animation. */
public final class NumberPuzzleView extends View {

    interface Listener {
        void onMoved();

        void onSolved();
    }

    private static final long ANIM_MS = 95L;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();

    private NumberPuzzle game;
    private Palette palette;
    private Listener listener;

    private int[] previous = new int[0];
    private long animStart;
    private boolean animating;

    private float downX;
    private float downY;
    private boolean tracking;
    private float touchSlop;

    public NumberPuzzleView(Context context) {
        this(context, null);
    }

    public NumberPuzzleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.medium());
        stroke.setStyle(Paint.Style.STROKE);
        touchSlop = Math.max(12f * getResources().getDisplayMetrics().density,
                ViewConfigurationCompat.get(context));
    }

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setGame(NumberPuzzle game) {
        this.game = game;
        this.previous = game == null ? new int[0] : game.cellsCopy();
        this.animating = false;
        requestLayout();
        invalidate();
    }

    private void animateFrom(int[] previousCells) {
        previous = previousCells;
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
        int n = game.size();
        int count = n * n;
        float w = getWidth();
        float h = getHeight();
        float pad = Ui.dp(getContext(), 6f);
        float cell = Math.min((w - pad * 2) / n, (h - pad * 2) / n);
        float left = (w - cell * n) / 2f;
        float top = (h - cell * n) / 2f;

        float t = 1f;
        if (animating) {
            t = Math.min(1f, (SystemClock.uptimeMillis() - animStart) / (float) ANIM_MS);
            if (t >= 1f) {
                animating = false;
            }
        }
        float eased = t * t * (3f - 2f * t);

        rect.set(left, top, left + cell * n, top + cell * n);
        fill.setColor(palette.boardBg);
        canvas.drawRoundRect(rect, cell * 0.2f, cell * 0.2f, fill);
        rect.inset(cell * 0.06f, cell * 0.06f);
        fill.setColor(blend(palette.boardBg, palette.text, 0.05f));
        canvas.drawRoundRect(rect, cell * 0.16f, cell * 0.16f, fill);

        for (int index = 0; index < count; index++) {
            int value = game.cell(index);
            if (value == 0) {
                continue;
            }
            float targetCol = index % n;
            float targetRow = index / n;
            float col = targetCol;
            float row = targetRow;
            if (animating) {
                int was = indexOf(previous, value);
                if (was >= 0) {
                    float fromCol = was % n;
                    float fromRow = was / n;
                    col = fromCol + (targetCol - fromCol) * eased;
                    row = fromRow + (targetRow - fromRow) * eased;
                }
            }
            rect.set(left + col * cell + cell * 0.045f,
                    top + row * cell + cell * 0.045f,
                    left + (col + 1) * cell - cell * 0.045f,
                    top + (row + 1) * cell - cell * 0.045f);
            float radius = cell * 0.14f;
            fill.setColor(tileColor(value, count));
            canvas.drawRoundRect(rect, radius, radius, fill);

            text.setColor(0xFF3A342C);
            text.setTextSize(cell * (value >= 10 ? 0.34f : 0.40f));
            Paint.FontMetrics metrics = text.getFontMetrics();
            float baseline = rect.centerY() - (metrics.ascent + metrics.descent) / 2f;
            canvas.drawText(String.valueOf(value), rect.centerX(), baseline, text);
        }

        if (animating) {
            postInvalidateOnAnimation();
        }
    }

    private int tileColor(int value, int count) {
        float ratio = value / (float) Math.max(1, count - 1);
        int start = 0xFFF6E7D2;
        int end = 0xFFE2A879;
        int r = (int) (android.graphics.Color.red(start) * (1 - ratio) + android.graphics.Color.red(end) * ratio);
        int g = (int) (android.graphics.Color.green(start) * (1 - ratio) + android.graphics.Color.green(end) * ratio);
        int b = (int) (android.graphics.Color.blue(start) * (1 - ratio) + android.graphics.Color.blue(end) * ratio);
        return android.graphics.Color.rgb(r, g, b);
    }

    private static int indexOf(int[] cells, int value) {
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == value) {
                return i;
            }
        }
        return -1;
    }

    private static int blend(int base, int overlay, float t) {
        int r = (int) (android.graphics.Color.red(base) * (1 - t) + android.graphics.Color.red(overlay) * t);
        int g = (int) (android.graphics.Color.green(base) * (1 - t) + android.graphics.Color.green(overlay) * t);
        int b = (int) (android.graphics.Color.blue(base) * (1 - t) + android.graphics.Color.blue(overlay) * t);
        return android.graphics.Color.rgb(r, g, b);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null || game.isSolved()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                tracking = true;
                return true;
            case MotionEvent.ACTION_UP:
                if (!tracking) {
                    return false;
                }
                tracking = false;
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (Math.max(Math.abs(dx), Math.abs(dy)) > touchSlop) {
                    int direction;
                    if (Math.abs(dx) > Math.abs(dy)) {
                        direction = dx > 0 ? NumberPuzzle.RIGHT : NumberPuzzle.LEFT;
                    } else {
                        direction = dy > 0 ? NumberPuzzle.DOWN : NumberPuzzle.UP;
                    }
                    if (game.canSlide(direction)) {
                        int[] previousCells = game.cellsCopy();
                        if (game.slide(direction)) {
                            animateFrom(previousCells);
                            onChanged();
                        }
                    }
                    return true;
                }
                int index = cellAt(event.getX(), event.getY());
                if (index >= 0) {
                    int[] previousCells = game.cellsCopy();
                    if (game.tapTile(index)) {
                        animateFrom(previousCells);
                        onChanged();
                    }
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                tracking = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void onChanged() {
        if (listener != null) {
            listener.onMoved();
            if (game.isSolved()) {
                listener.onSolved();
            }
        }
    }

    private int cellAt(float x, float y) {
        int n = game.size();
        float w = getWidth();
        float h = getHeight();
        float pad = Ui.dp(getContext(), 6f);
        float cell = Math.min((w - pad * 2) / n, (h - pad * 2) / n);
        float left = (w - cell * n) / 2f;
        float top = (h - cell * n) / 2f;
        int col = (int) ((x - left) / cell);
        int row = (int) ((y - top) / cell);
        if (col < 0 || row < 0 || col >= n || row >= n) {
            return -1;
        }
        return row * n + col;
    }

    private static final class ViewConfigurationCompat {
        static float get(Context context) {
            return android.view.ViewConfiguration.get(context).getScaledTouchSlop();
        }
    }
}
