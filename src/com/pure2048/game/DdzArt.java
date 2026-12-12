package com.pure2048.game;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Shared artwork for the Doudizhu table and its result panel: the felt
 * palette, table chrome glyphs, and the procedural player avatars.
 *
 * <p>Keeping these in one place is what makes the settlement screen look like
 * the same game as the table rather than a separate dialog.
 */
final class DdzArt {

    // Felt table: the bright tournament green of the official client.
    static final int FELT_LIGHT = 0xFF2B9663;
    static final int FELT_MID = 0xFF1B7A4E;
    static final int FELT_DEEP = 0xFF115E3B;
    static final int FELT_EDGE = 0xFF0B4A2E;

    // Gold trim and text.
    static final int GOLD = 0xFFEFC96E;
    static final int GOLD_DEEP = 0xFFC99A3B;
    static final int GOLD_PALE = 0xFFFFE4A3;
    static final int CREAM = 0xFFF7EBD2;
    static final int CREAM_DIM = 0xB8F7EBD2;

    // Card faces.
    static final int INK = 0xFF25282E;
    static final int RED_INK = 0xFFCF3A2E;
    static final int FACE = 0xFFFFFDF6;
    static final int FACE_SELECT = 0xFFFFF2CF;
    static final int FACE_EDGE = 0xFFD8D0BF;
    static final int CARD_BACK_LIGHT = 0xFFB33A45;
    static final int CARD_BACK_DARK = 0xFF7C2029;

    // Role badges.
    static final int LANDLORD_RED = 0xFFC8402F;
    static final int FARMER_BLUE = 0xFF3F7CAE;
    static final int WIN_GREEN = 0xFF5FBF83;

    private static final int[] SHIRT = {0xFF3F6FA8, 0xFF8C5C3E, 0xFF4F7D5A};
    private static final int[] SKIN = {0xFFF3CBA5, 0xFFE6B48D, 0xFFF7D6B3};
    private static final int[] HAIR = {0xFF2C2723, 0xFF1F2329, 0xFF5A3B26};

    private DdzArt() {
    }

    /** Friendly procedural portrait: shirt disc, face, hair, smile. */
    static void avatar(Canvas canvas, Paint fill, Paint stroke, float cx, float cy, float r,
                       int seat, boolean landlord, boolean you) {
        int index = Math.max(0, Math.min(2, seat % 3));
        // Shirt disc with a soft top highlight.
        fill.setColor(SHIRT[index]);
        canvas.drawCircle(cx, cy, r, fill);
        fill.setColor(0xFF000000);
        fill.setAlpha(36);
        canvas.drawCircle(cx + r * 0.16f, cy + r * 0.20f, r * 0.78f, fill);
        fill.setAlpha(255);

        float headR = r * 0.58f;
        float headY = cy - r * 0.06f;
        fill.setColor(SKIN[index]);
        canvas.drawCircle(cx, headY, headR, fill);

        // Hair cap: the top half of the head, slightly wider.
        fill.setColor(HAIR[index]);
        RectF hairRect = new RectF(cx - headR * 0.94f, headY - headR * 0.98f,
                cx + headR * 0.94f, headY + headR * 0.10f);
        canvas.drawArc(hairRect, 180f, 180f, true, fill);
        // A short fringe so the hair does not read as a flat cap.
        canvas.drawCircle(cx - headR * 0.30f, headY - headR * 0.42f, headR * 0.22f, fill);
        canvas.drawCircle(cx + headR * 0.30f, headY - headR * 0.40f, headR * 0.20f, fill);

        // Eyes and a smile.
        fill.setColor(0xFF2A2A2A);
        canvas.drawCircle(cx - headR * 0.36f, headY + headR * 0.10f, headR * 0.09f, fill);
        canvas.drawCircle(cx + headR * 0.36f, headY + headR * 0.10f, headR * 0.09f, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, r * 0.055f));
        stroke.setColor(0xFF7A3A2E);
        RectF smile = new RectF(cx - headR * 0.30f, headY + headR * 0.16f,
                cx + headR * 0.30f, headY + headR * 0.56f);
        canvas.drawArc(smile, 18f, 144f, false, stroke);
        stroke.setStyle(Paint.Style.FILL);

        // A pale rim keeps the avatar crisp on the dark felt.
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(r * 0.07f);
        stroke.setColor(0x55FFFFFF);
        canvas.drawCircle(cx, cy, r - r * 0.03f, stroke);
        if (you) {
            stroke.setStrokeWidth(r * 0.10f);
            stroke.setColor(GOLD);
            canvas.drawCircle(cx, cy, r - r * 0.02f, stroke);
        }
        stroke.setStyle(Paint.Style.FILL);

        if (landlord) {
            drawCrown(canvas, fill, cx, cy - r * 1.02f, r * 0.62f);
        }
    }

    /** Small five-point crown sitting on an avatar. */
    static void drawCrown(Canvas canvas, Paint fill, float cx, float baseY, float halfWidth) {
        float h = halfWidth * 0.72f;
        Path path = new Path();
        path.moveTo(cx - halfWidth, baseY);
        path.lineTo(cx - halfWidth, baseY - h * 0.45f);
        path.lineTo(cx - halfWidth * 0.5f, baseY - h * 0.12f);
        path.lineTo(cx, baseY - h);
        path.lineTo(cx + halfWidth * 0.5f, baseY - h * 0.12f);
        path.lineTo(cx + halfWidth, baseY - h * 0.45f);
        path.lineTo(cx + halfWidth, baseY);
        path.close();
        fill.setColor(GOLD);
        canvas.drawPath(path, fill);
        fill.setColor(0xFFFFF3D0);
        canvas.drawCircle(cx, baseY - h * 0.45f, halfWidth * 0.14f, fill);
        fill.setColor(LANDLORD_RED);
        canvas.drawCircle(cx, baseY - h * 0.45f, halfWidth * 0.07f, fill);
    }

    /** Rounded pill behind short status text. */
    static void pill(Canvas canvas, Paint fill, RectF box, int color, float radius) {
        fill.setColor(color);
        canvas.drawRoundRect(box, radius, radius, fill);
    }

    /** Clamp helper used by layout code in both views. */
    static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }
}
