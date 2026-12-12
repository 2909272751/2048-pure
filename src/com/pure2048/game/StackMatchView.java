package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.StackMatch;
import com.pure2048.games.TileKinds;

import java.util.List;

/** Board for the stack-match puzzle: layered tiles plus the 7-slot tray. */
public final class StackMatchView extends View {

    interface Listener {
        void onTap(StackMatch.TapResult result);

        void onGameOver();
    }

    private static final float TILE_DP = 34f;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();

    private StackMatch game;
    private Palette palette;
    private Listener listener;

    private float cell;
    private float originX;
    private float originY;
    private float trayY;

    public StackMatchView(Context context) {
        this(context, null);
    }

    public StackMatchView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        text.setTextAlign(Paint.Align.CENTER);
    }

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setGame(StackMatch game) {
        this.game = game;
        invalidate();
    }

    private float dp(float value) {
        return Ui.dp(getContext(), value);
    }

    private void computeGeometry() {
        float w = getWidth();
        float h = getHeight();
        float boardH = h * 0.80f;
        // 8 columns across, with a little room for the layer offsets.
        cell = Math.min((w - dp(16f)) / 8.4f, boardH / 8.4f);
        originX = (w - cell * 7.4f) / 2f;
        originY = dp(12f);
        trayY = h - dp(78f);
    }

    private float tileX(StackMatch.Tile tile) {
        return originX + tile.col * cell + tile.offsetX() * (cell / 22f);
    }

    private float tileY(StackMatch.Tile tile) {
        // Higher layers are drawn slightly upward, like a real pile.
        return originY + (7 - tile.row) * cell * 0.86f - tile.layer * cell * 0.10f
                + tile.offsetY() * (cell / 22f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (game == null || palette == null) {
            return;
        }
        computeGeometry();
        List<StackMatch.Tile> tiles = game.tiles();

        // Draw from the bottom layer up so higher tiles overlap lower ones.
        for (int layer = 0; layer < 8; layer++) {
            for (StackMatch.Tile tile : tiles) {
                if (tile.layer != layer || tile.isCleared()) {
                    continue;
                }
                drawTile(canvas, tile, game.isCovered(tile));
            }
        }
        drawTray(canvas);
    }

    private void drawTile(Canvas canvas, StackMatch.Tile tile, boolean covered) {
        float x = tileX(tile);
        float y = tileY(tile);
        float size = cell * 0.92f;

        rect.set(x - size / 2f + dp(1.5f), y - size / 2f + dp(2.5f),
                x + size / 2f + dp(1.5f), y + size / 2f + dp(2.5f));
        fill.setColor(0x22000000);
        canvas.drawRoundRect(rect, size * 0.24f, size * 0.24f, fill);

        fill.setColor(0xFFFBF4E6);
        rect.set(x - size / 2f, y - size / 2f, x + size / 2f, y + size / 2f);
        canvas.drawRoundRect(rect, size * 0.24f, size * 0.24f, fill);

        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(dp(1f), size * 0.045f));
        stroke.setColor(covered ? 0x33000000 : TileKinds.color(tile.kind));
        stroke.setAlpha(covered ? 90 : 255);
        canvas.drawRoundRect(rect, size * 0.24f, size * 0.24f, stroke);
        stroke.setAlpha(255);

        text.setTypeface(Ui.black());
        text.setTextSize(size * 0.52f);
        text.setColor(TileKinds.color(tile.kind));
        text.setAlpha(covered ? 110 : 255);
        Paint.FontMetrics metrics = text.getFontMetrics();
        canvas.drawText(TileKinds.glyph(tile.kind), x,
                y - (metrics.ascent + metrics.descent) / 2f, text);
        text.setAlpha(255);
    }

    private void drawTray(Canvas canvas) {
        float w = getWidth();
        float slot = Math.min((w - dp(28f)) / StackMatch.TRAY_CAPACITY, cell * 0.90f);
        float totalW = slot * StackMatch.TRAY_CAPACITY;
        float startX = (w - totalW) / 2f;
        float h = slot;

        fill.setColor(palette.dark ? 0xFF2C2823 : 0xFFEADDC8);
        rect.set(startX - dp(4f), trayY - h * 0.12f, startX + totalW + dp(4f), trayY + h * 1.12f);
        canvas.drawRoundRect(rect, dp(12f), dp(12f), fill);

        List<StackMatch.Tile> tray = game.tray();
        stroke.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < StackMatch.TRAY_CAPACITY; i++) {
            float cx = startX + slot * (i + 0.5f);
            float cy = trayY + h * 0.5f;
            if (i < tray.size()) {
                StackMatch.Tile tile = tray.get(i);
                fill.setColor(0xFFFBF4E6);
                rect.set(cx - slot * 0.42f, cy - slot * 0.42f, cx + slot * 0.42f, cy + slot * 0.42f);
                canvas.drawRoundRect(rect, slot * 0.22f, slot * 0.22f, fill);
                text.setTypeface(Ui.black());
                text.setTextSize(slot * 0.5f);
                text.setColor(TileKinds.color(tile.kind));
                Paint.FontMetrics metrics = text.getFontMetrics();
                canvas.drawText(TileKinds.glyph(tile.kind), cx,
                        cy - (metrics.ascent + metrics.descent) / 2f, text);
            } else {
                stroke.setStrokeWidth(dp(1f));
                stroke.setColor(palette.dark ? 0x33FFFFFF : 0x22000000);
                rect.set(cx - slot * 0.40f, cy - slot * 0.40f, cx + slot * 0.40f, cy + slot * 0.40f);
                canvas.drawRoundRect(rect, slot * 0.22f, slot * 0.22f, stroke);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null || game.isOver() || event.getActionMasked() != MotionEvent.ACTION_UP) {
            return event.getActionMasked() == MotionEvent.ACTION_DOWN;
        }
        computeGeometry();
        float x = event.getX();
        float y = event.getY();
        // Pick the topmost tile whose rect contains the touch point.
        StackMatch.Tile best = null;
        int bestLayer = -1;
        for (StackMatch.Tile tile : game.tiles()) {
            if (tile.isCleared()) {
                continue;
            }
            float tx = tileX(tile);
            float ty = tileY(tile);
            float half = cell * 0.46f;
            if (x >= tx - half && x <= tx + half && y >= ty - half && y <= ty + half) {
                if (tile.layer >= bestLayer) {
                    bestLayer = tile.layer;
                    best = tile;
                }
            }
        }
        if (best == null) {
            return true;
        }
        StackMatch.TapResult result = game.tap(best);
        invalidate();
        if (result.picked && listener != null) {
            listener.onTap(result);
            if (game.isOver()) {
                post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener != null) {
                            listener.onGameOver();
                        }
                    }
                });
            }
        }
        return true;
    }
}
