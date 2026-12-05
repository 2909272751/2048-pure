package com.pure2048.game;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.TextView;

/** Small drawing helpers shared by the activity and the settings sheet. */
final class Ui {

    private Ui() {
    }

    static float dp(Context context, float value) {
        return value * context.getResources().getDisplayMetrics().density;
    }

    static int dpi(Context context, float value) {
        return Math.round(dp(context, value));
    }

    static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(color);
        drawable.setCornerRadius(radiusPx);
        return drawable;
    }

    static GradientDrawable rounded(int color, float radiusPx, int strokeColor, float strokeWidth) {
        GradientDrawable drawable = rounded(color, radiusPx);
        drawable.setStroke(Math.max(1, Math.round(strokeWidth)), strokeColor);
        return drawable;
    }

    static RippleDrawable ripple(int fill, float radiusPx, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), rounded(fill, radiusPx), null);
    }

    static RippleDrawable ripple(int fill, float radiusPx, int rippleColor,
                                 int strokeColor, float strokeWidth) {
        Drawable content = rounded(fill, radiusPx, strokeColor, strokeWidth);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    static void applyRipple(View view, int fill, float radiusPx, int rippleColor) {
        view.setBackground(ripple(fill, radiusPx, rippleColor));
    }

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    static Typeface black() {
        return Typeface.create("sans-serif-black", Typeface.NORMAL);
    }

    static void groupHeading(TextView view, Palette palette) {
        view.setTypeface(medium());
        view.setTextColor(palette.textDim);
        view.setAllCaps(false);
    }
}
