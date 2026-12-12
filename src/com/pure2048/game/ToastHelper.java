package com.pure2048.game;

import android.content.Context;
import android.view.Gravity;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Floating notice used by the card games. A stock Toast on a dark felt table
 * is nearly invisible, so these draw a dark capsule with a gold rim instead.
 */
final class ToastHelper {

    private ToastHelper() {
    }

    /** Short notice anchored near the bottom centre. */
    static void show(Context context, String title, String message) {
        if (context == null) {
            return;
        }
        String body = title;
        if (message != null && !message.isEmpty()) {
            body = title + "\n" + message;
        }
        Toast toast = new Toast(context);
        TextView view = new TextView(context);
        view.setText(body);
        view.setTextSize(13f);
        view.setTextColor(DdzArt.CREAM);
        view.setGravity(Gravity.CENTER);
        view.setLineSpacing(Ui.dp(context, 3f), 1f);
        view.setPadding(Ui.dpi(context, 18f), Ui.dpi(context, 11f),
                Ui.dpi(context, 18f), Ui.dpi(context, 11f));
        view.setBackground(Ui.rounded(0xF2082218, Ui.dp(context, 14f),
                0x80EFC96E, Ui.dp(context, 1f)));
        toast.setView(view);
        toast.setDuration(Toast.LENGTH_SHORT);
        toast.setGravity(Gravity.BOTTOM, 0, Ui.dpi(context, 96f));
        toast.show();
    }
}
