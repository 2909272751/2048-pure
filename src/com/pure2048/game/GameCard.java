package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A single entry on the home screen: icon, name, progress and a chevron. */
final class GameCard extends View {

    static final int GAME_2048 = 0;
    static final int SOKOBAN = 1;
    static final int NUMBER = 5;
    static final int STACK = 6;
    static final int DDZ = 7;
    static final int G24 = 8;
    static final int BJ21 = 9;

    private static final float CARD_RADIUS_DP = 20f;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();
    private final Palette palette;
    private final int type;
    private final int accent;
    private String title;
    private String subtitle;

    GameCard(Context context, Palette palette, int type, String title, String subtitle, int accent) {
        super(context);
        this.palette = palette;
        this.type = type;
        this.title = title;
        this.subtitle = subtitle;
        this.accent = accent;
        setClickable(true);
        setFocusable(true);
        text.setTypeface(Ui.medium());
        setContentDescription(title);
    }

    void setSubtitle(String subtitle) {
        this.subtitle = subtitle;
        setContentDescription(subtitle == null || subtitle.isEmpty()
                ? title
                : title + "，" + subtitle);
        invalidate();
    }

    void setTitle(String title) {
        this.title = title;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float radius = Ui.dp(getContext(), CARD_RADIUS_DP);
        float pad = Ui.dp(getContext(), 12f);

        fill.setColor(blend(palette.cardBg, accent, palette.dark ? 0.14f : 0.08f));
        rect.set(0, 0, w, h);
        canvas.drawRoundRect(rect, radius, radius, fill);

        float iconCx = pad + Ui.dp(getContext(), 22f);
        float iconCy = h / 2f;
        float iconR = Ui.dp(getContext(), 22f);
        fill.setColor(blend(palette.cardBg, accent, 0.22f));
        canvas.drawCircle(iconCx, iconCy, iconR, fill);
        drawIcon(canvas, iconCx, iconCy, iconR);

        float titleX = iconCx + iconR + Ui.dp(getContext(), 10f);
        float titleSize = Ui.dp(getContext(), 15f);
        text.setTextSize(titleSize);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(palette.text);
        text.setTypeface(Ui.medium());
        String shownTitle = fit(title, w - titleX - Ui.dp(getContext(), 22f));
        canvas.drawText(shownTitle, titleX, iconCy - Ui.dp(getContext(), 3f), text);

        float subSize = Ui.dp(getContext(), 11f);
        text.setTextSize(subSize);
        text.setColor(palette.textDim);
        text.setTypeface(Ui.medium());
        String shown = fit(subtitle, w - titleX - Ui.dp(getContext(), 26f));
        canvas.drawText(shown, titleX, iconCy + Ui.dp(getContext(), 18f), text);

        text.setTextSize(Ui.dp(getContext(), 22f));
        text.setColor(blend(palette.textDim, accent, 0.5f));
        text.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("\u203a", w - pad, iconCy + Ui.dp(getContext(), 7f), text);
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent event) {
        switch (event.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                return true;
            case android.view.MotionEvent.ACTION_UP:
                if (event.getX() >= 0 && event.getX() <= getWidth()
                        && event.getY() >= 0 && event.getY() <= getHeight()) {
                    performClick();
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private String fit(String value, float maxWidth) {
        if (value == null) {
            return "";
        }
        if (text.measureText(value) <= maxWidth) {
            return value;
        }
        String cut = value;
        while (cut.length() > 1 && text.measureText(cut + "\u2026") > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "\u2026";
    }

    private void drawIcon(Canvas canvas, float cx, float cy, float r) {
        float unit = r * 0.9f;
        switch (type) {
            case GAME_2048: {
                text.setTextAlign(Paint.Align.CENTER);
                text.setTextSize(r * 0.62f);
                text.setColor(accent);
                text.setTypeface(Ui.black());
                canvas.drawText("2048", cx, cy + r * 0.22f, text);
                text.setTypeface(Ui.medium());
                break;
            }
            case SOKOBAN: {
                float s = unit * 0.62f;
                fill.setColor(accent);
                rect.set(cx - s, cy - s, cx + s * 0.15f, cy + s * 0.15f);
                canvas.drawRoundRect(rect, s * 0.22f, s * 0.22f, fill);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeWidth(r * 0.11f);
                stroke.setColor(accent);
                canvas.drawCircle(cx + s * 0.45f, cy + s * 0.45f, s * 0.55f, stroke);
                break;
            }
            case BJ21: {
                float cw = r * 0.32f;
                float ch = cw * 1.42f;
                for (int i = 1; i >= 0; i--) {
                    float left = cx - cw * 0.55f + i * cw * 0.42f;
                    float top = cy - ch * 0.55f + i * ch * 0.12f;
                    rect.set(left, top, left + cw, top + ch);
                    fill.setColor(i == 0 ? 0xFFFFFFFF : 0xFFFBF4E6);
                    canvas.drawRoundRect(rect, cw * 0.18f, cw * 0.18f, fill);
                    stroke.setStyle(Paint.Style.STROKE);
                    stroke.setStrokeWidth(r * 0.05f);
                    stroke.setColor(0xFF2A2A2A);
                    canvas.drawRoundRect(rect, cw * 0.18f, cw * 0.18f, stroke);
                }
                fill.setColor(accent);
                canvas.drawCircle(cx + cw * 0.62f, cy + ch * 0.36f, r * 0.13f, fill);
                break;
            }
            case G24: {
                float t = r * 0.30f;
                for (int i = 0; i < 4; i++) {
                    float x = cx + (i % 2 == 0 ? -t * 1.05f : t * 0.05f);
                    float y = cy + (i / 2 == 0 ? -t * 1.05f : t * 0.05f);
                    rect.set(x, y, x + t, y + t);
                    fill.setColor(0xFFFFFFFF);
                    canvas.drawRoundRect(rect, t * 0.2f, t * 0.2f, fill);
                    stroke.setStyle(Paint.Style.STROKE);
                    stroke.setStrokeWidth(r * 0.05f);
                    stroke.setColor(0xFF2A2A2A);
                    canvas.drawRoundRect(rect, t * 0.2f, t * 0.2f, stroke);
                }
                text.setColor(accent);
                text.setTextSize(r * 0.30f);
                text.setTypeface(Ui.black());
                canvas.drawText("24", cx, cy + r * 0.11f, text);
                break;
            }
            case DDZ: {
                float cw = r * 0.34f;
                float ch = cw * 1.4f;
                int[] cols = {0xFFFCF8EF, 0xFFFCF8EF, 0xFFFCF8EF};
                for (int i = 0; i < 3; i++) {
                    rect.set(cx - cw * 1.1f + i * cw * 0.72f, cy - ch * 0.5f + i * ch * 0.16f,
                            cx - cw * 1.1f + i * cw * 0.72f + cw,
                            cy - ch * 0.5f + i * ch * 0.16f + ch);
                    fill.setColor(cols[i]);
                    canvas.drawRoundRect(rect, cw * 0.2f, cw * 0.2f, fill);
                    stroke.setStyle(Paint.Style.STROKE);
                    stroke.setStrokeWidth(r * 0.05f);
                    stroke.setColor(0xFF2A2A2A);
                    canvas.drawRoundRect(rect, cw * 0.2f, cw * 0.2f, stroke);
                }
                fill.setColor(0xFFD0402F);
                canvas.drawCircle(cx + cw * 0.62f, cy + ch * 0.34f, r * 0.16f, fill);
                break;
            }
            case STACK: {
                float s = r * 0.30f;
                int[] cols = {0xFFE05A47, 0xFF5B8DB8, 0xFF7FB069};
                for (int i = 0; i < 3; i++) {
                    rect.set(cx - s * 1.15f + i * s * 0.78f, cy - s * 0.9f + i * s * 0.30f,
                            cx - s * 1.15f + i * s * 0.78f + s * 1.5f,
                            cy - s * 0.9f + i * s * 0.30f + s * 1.5f);
                    fill.setColor(cols[i]);
                    canvas.drawRoundRect(rect, s * 0.32f, s * 0.32f, fill);
                }
                break;
            }
            case NUMBER: {
                float tile = r * 0.26f;
                float gap = r * 0.07f;
                float total = tile * 3 + gap * 2;
                float x0 = cx - total / 2f;
                float y0 = cy - total / 2f;
                for (int row = 0; row < 3; row++) {
                    for (int col = 0; col < 3; col++) {
                        if (row == 2 && col == 2) {
                            continue;
                        }
                        rect.set(x0 + col * (tile + gap), y0 + row * (tile + gap),
                                x0 + col * (tile + gap) + tile,
                                y0 + row * (tile + gap) + tile);
                        fill.setColor(row == 0 && col == 0 ? accent : blend(accent, 0xFFFFFFFF, 0.55f));
                        canvas.drawRoundRect(rect, tile * 0.25f, tile * 0.25f, fill);
                    }
                }
                break;
            }        }
    }

    private static int blend(int base, int overlay, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int r = (int) (Color.red(base) * (1 - clamped) + Color.red(overlay) * clamped);
        int g = (int) (Color.green(base) * (1 - clamped) + Color.green(overlay) * clamped);
        int b = (int) (Color.blue(base) * (1 - clamped) + Color.blue(overlay) * clamped);
        return Color.rgb(r, g, b);
    }
}
