package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.Game24;

/** Four card tiles for the 24-point puzzle; tap two of them to pick the operands. */
public final class Game24View extends View {

    interface Listener {
        void onSelectionChanged(int firstSlot, int secondSlot);
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();

    private Game24 game;
    private Palette palette;
    private Listener listener;
    private int firstSlot = -1;
    private int secondSlot = -1;
    private final RectF[] bounds = new RectF[4];

    public Game24View(Context context) {
        this(context, null);
    }

    public Game24View(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        text.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 4; i++) {
            bounds[i] = new RectF();
        }
    }

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setGame(Game24 game) {
        this.game = game;
        clearSelection();
    }

    void clearSelection() {
        firstSlot = -1;
        secondSlot = -1;
        invalidate();
        if (listener != null) {
            listener.onSelectionChanged(-1, -1);
        }
    }

    int firstSlot() {
        return firstSlot;
    }

    int secondSlot() {
        return secondSlot;
    }

    private float dp(float value) {
        return Ui.dp(getContext(), value);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (game == null || palette == null) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        float gap = dp(12f);
        float tileW = (w - dp(24f) - gap) / 2f;
        float tileH = Math.min(tileW * 0.86f, (h - dp(24f) - gap) / 2f);
        float totalW = tileW * 2 + gap;
        float totalH = tileH * 2 + gap;
        float originX = (w - totalW) / 2f;
        float originY = (h - totalH) / 2f;

        for (int i = 0; i < 4; i++) {
            float left = originX + (i % 2) * (tileW + gap);
            float top = originY + (i / 2) * (tileH + gap);
            bounds[i].set(left, top, left + tileW, top + tileH);
            drawTile(canvas, i, bounds[i]);
        }
    }

    private void drawTile(Canvas canvas, int slot, RectF box) {
        boolean alive = game.isAlive(slot);
        boolean picked = slot == firstSlot || slot == secondSlot;

        rect.set(box.left + dp(1f), box.top + dp(3f), box.right + dp(1f), box.bottom + dp(3f));
        fill.setColor(0x14000000);
        canvas.drawRoundRect(rect, dp(12f), dp(12f), fill);

        rect.set(box);
        fill.setColor(!alive ? (palette.dark ? 0xFF2A2622 : 0xFFE7E1D5)
                : (picked ? 0xFFFFF0C2 : 0xFFFFFFFF));
        canvas.drawRoundRect(rect, dp(12f), dp(12f), fill);

        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(picked ? 2.5f : 1.2f));
        stroke.setColor(picked ? palette.accent : 0xFFCFC7B8);
        canvas.drawRoundRect(rect, dp(12f), dp(12f), stroke);
        stroke.setStyle(Paint.Style.FILL);

        if (!alive) {
            // Keep a faint rank so the player can still read what was consumed.
            text.setTypeface(Ui.black());
            text.setTextSize(box.height() * 0.30f);
            text.setColor(palette.textDim);
            text.setAlpha(90);
            canvas.drawText(Game24.rankLabel(game.ranks()[slot]),
                    box.centerX(), box.centerY() + box.height() * 0.10f, text);
            text.setAlpha(255);
            return;
        }

        text.setTypeface(Ui.black());
        text.setTextSize(box.height() * 0.38f);
        text.setColor(palette.text);
        String value = game.valueText(slot);
        canvas.drawText(value, box.centerX(),
                box.centerY() - box.height() * 0.02f, text);

        // Show the expression once it has been built up.
        String expr = game.exprText(slot);
        if (expr.length() > 2 && expr.contains(" ")) {
            text.setTextSize(box.height() * 0.15f);
            text.setColor(palette.textDim);
            canvas.drawText(expr, box.centerX(),
                    box.centerY() + box.height() * 0.30f, text);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null || event.getActionMasked() != MotionEvent.ACTION_UP) {
            return true;
        }
        float x = event.getX();
        float y = event.getY();
        for (int i = 0; i < 4; i++) {
            if (!game.isAlive(i) || !bounds[i].contains(x, y)) {
                continue;
            }
            if (i == firstSlot) {
                firstSlot = -1;
            } else if (i == secondSlot) {
                secondSlot = -1;
            } else if (firstSlot < 0) {
                firstSlot = i;
            } else if (secondSlot < 0) {
                secondSlot = i;
            } else {
                firstSlot = i;
                secondSlot = -1;
            }
            invalidate();
            if (listener != null) {
                listener.onSelectionChanged(firstSlot, secondSlot);
            }
            return true;
        }
        return true;
    }
}
