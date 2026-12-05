package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.Klotski;

/** Canvas board for Klotski: drag a block to slide it one or more cells. */
public final class KlotskiView extends View {

    interface Listener {
        void onMoved();
    }

    private static final int[] BLOCK_COLORS = {
            0xFFC0503F, // 曹操
            0xFF8A6A4E, 0xFF8A6A4E, // 张飞, 马超
            0xFF6FA86F, 0xFF6FA86F, // 赵云, 黄忠
            0xFF5B8DB8, // 关羽
            0xFF9E8D7C, 0xFF9E8D7C, 0xFF9E8D7C, 0xFF9E8D7C // 兵
    };

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();

    private Klotski game;
    private Palette palette;
    private Listener listener;
    private float cell;
    private float left;
    private float top;

    private int dragId = -1;
    private float downX;
    private float downY;

    public KlotskiView(Context context) {
        this(context, null);
    }

    public KlotskiView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Ui.medium());
    }

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setGame(Klotski game) {
        this.game = game;
        invalidate();
    }

    private void computeGeometry() {
        float w = getWidth();
        float h = getHeight();
        cell = Math.min(w / Klotski.COLS, h / Klotski.ROWS) * 0.94f;
        left = (w - cell * Klotski.COLS) / 2f;
        top = (h - cell * Klotski.ROWS) / 2f;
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
        computeGeometry();
        rect.set(left, top, left + cell * Klotski.COLS, top + cell * Klotski.ROWS);
        fill.setColor(palette.boardBg);
        canvas.drawRoundRect(rect, cell * 0.18f, cell * 0.18f, fill);

        for (Klotski.Block block : game.blocks()) {
            rect.set(left + block.x() * cell, top + block.y() * cell,
                    left + (block.x() + block.w) * cell, top + (block.y() + block.h) * cell);
            rect.inset(cell * 0.035f, cell * 0.035f);
            fill.setColor(BLOCK_COLORS[Math.min(block.id, BLOCK_COLORS.length - 1)]);
            float radius = cell * 0.12f;
            canvas.drawRoundRect(rect, radius, radius, fill);
            if (block.id == dragId) {
                stroke.setColor(0x66FFFFFF);
                stroke.setStrokeWidth(cell * 0.04f);
                canvas.drawRoundRect(rect, radius, radius, stroke);
            }
            drawLabel(canvas, block);
        }
    }

    private void drawLabel(Canvas canvas, Klotski.Block block) {
        if (block.w == 1 && block.h == 1) {
            return;
        }
        text.setColor(0xFFF9F6F2);
        if (block.w == 1 && block.h == 2) {
            text.setTextSize(cell * 0.3f);
            Paint.FontMetrics metrics = text.getFontMetrics();
            float step = (metrics.descent - metrics.ascent) * 1.05f;
            float cx = left + (block.x() + 0.5f) * cell;
            float cy = top + (block.y() + 0.5f) * cell;
            String name = block.name;
            if (name.length() >= 2) {
                canvas.drawText(name.substring(0, 1), cx, cy - step * 0.1f, text);
                canvas.drawText(name.substring(1, 2), cx, cy + step * 0.95f, text);
            } else {
                canvas.drawText(name, cx, cy, text);
            }
            return;
        }
        text.setTextSize(block.w == 2 && block.h == 2 ? cell * 0.34f : cell * 0.26f);
        Paint.FontMetrics metrics = text.getFontMetrics();
        float cx = left + (block.x() + block.w / 2f) * cell;
        float cy = top + (block.y() + block.h / 2f) * cell - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(block.name, cx, cy, text);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null || game.isSolved()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                computeGeometry();
                downX = event.getX();
                downY = event.getY();
                dragId = blockAt(downX, downY);
                invalidate();
                return dragId >= 0;
            case MotionEvent.ACTION_UP:
                if (dragId >= 0) {
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    applyDrag(dragId, dx, dy);
                }
                dragId = -1;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragId = -1;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private int blockAt(float x, float y) {
        for (int i = game.blocks().size() - 1; i >= 0; i--) {
            Klotski.Block block = game.blocks().get(i);
            float bx = left + block.x() * cell;
            float by = top + block.y() * cell;
            if (x >= bx && x <= bx + block.w * cell && y >= by && y <= by + block.h * cell) {
                return block.id;
            }
        }
        return -1;
    }

    private void applyDrag(int id, float dx, float dy) {
        if (Math.max(Math.abs(dx), Math.abs(dy)) < cell * 0.35f) {
            return;
        }
        int stepX = 0;
        int stepY = 0;
        if (Math.abs(dx) > Math.abs(dy)) {
            stepX = dx > 0 ? 1 : -1;
        } else {
            stepY = dy > 0 ? 1 : -1;
        }
        int cells = Math.max(1, Math.round(Math.max(Math.abs(dx), Math.abs(dy)) / cell));
        boolean moved = false;
        for (int i = 0; i < cells; i++) {
            if (!game.move(id, stepX, stepY)) {
                break;
            }
            moved = true;
        }
        if (moved) {
            invalidate();
            if (listener != null) {
                listener.onMoved();
            }
        }
    }
}
