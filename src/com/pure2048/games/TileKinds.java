package com.pure2048.games;

/**
 * Tile faces for the stack-match game. Each kind has a stable index, a display
 * glyph and a colour; the view turns these into Canvas drawings so the game
 * ships no image assets.
 */
public final class TileKinds {

    private TileKinds() {
    }

    public static final int COUNT = 12;

    /** Simple text glyphs — readable at small sizes and font-independent. */
    private static final String[] GLYPHS = {
            "\u2665", "\u2666", "\u2663", "\u2660",
            "\u2605", "\u25C6", "\u25CF", "\u25B2",
            "\u2726", "\u273F", "\u25A0", "\u2716"
    };

    private static final int[] COLORS = {
            0xFFE05A47, 0xFFE8873F, 0xFFE8B33F, 0xFF7FB069,
            0xFF4FA3A5, 0xFF5B8DB8, 0xFF8A7FC0, 0xFFC05A96,
            0xFFB08968, 0xFF6FA86F, 0xFFC0503F, 0xFF5A6E8A
    };

    public static String glyph(int kind) {
        return GLYPHS[Math.floorMod(kind, GLYPHS.length)];
    }

    public static int color(int kind) {
        return COLORS[Math.floorMod(kind, COLORS.length)];
    }
}
