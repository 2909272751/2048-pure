package com.pure2048.game;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

/**
 * One vibration pipeline for every game, with three user selectable strengths.
 * The old 9 ms default amplitude pulse was too subtle on phones with linear
 * motors, so the default is now the strong profile.
 */
final class Haptics {

    static final int LIGHT = 0;
    static final int MERGE = 1;
    static final int HEAVY = 2;

    private static final int[][] PROFILES = {
            // duration ms, amplitude, for light / medium / strong
            {8, 60, 12, 120, 16, 190},    // LIGHT
            {14, 110, 24, 190, 36, 255},  // MERGE
            {45, 160, 65, 230, 95, 255}   // HEAVY
    };

    private Haptics() {
    }

    static void fire(Context context, Store store, int kind) {
        if (store == null || !store.haptics()) {
            return;
        }
        try {
            Vibrator vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) {
                return;
            }
            int strength = store.hapticStrength();
            int[] profile = PROFILES[Math.max(0, Math.min(PROFILES.length - 1, kind))];
            int duration = profile[strength * 2];
            int amplitude = profile[strength * 2 + 1];
            vibrate(vibrator, duration, amplitude);
        } catch (Throwable ignored) {
            // Haptics are always best effort.
        }
    }

    @SuppressWarnings("deprecation")
    private static void vibrate(Vibrator vibrator, int durationMs, int amplitude) {
        if (Build.VERSION.SDK_INT >= 26) {
            vibrateModern(vibrator, durationMs, amplitude);
        } else {
            vibrator.vibrate(durationMs);
        }
    }

    @android.annotation.TargetApi(26)
    private static void vibrateModern(Vibrator vibrator, int durationMs, int amplitude) {
        if (vibrator.hasAmplitudeControl()) {
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs, Math.max(1, amplitude)));
        } else {
            vibrator.vibrate(durationMs);
        }
    }
}
