package com.pure2048.game;

/**
 * Colours are resolved at runtime instead of through themed resources so the
 * user can force light or dark independently of the system setting.
 */
public final class Palette {

    public final boolean dark;

    public final int bg;
    public final int text;
    public final int textDim;
    public final int boardBg;
    public final int cellBg;
    public final int chipBg;
    public final int chipLabel;
    public final int chipValue;
    public final int cardBg;
    public final int scrim;
    public final int buttonBg;
    public final int buttonText;
    public final int buttonAltBg;
    public final int buttonAltText;
    public final int accent;
    public final int ripple;
    public final int divider;
    public final int scoreFloat;

    private Palette(boolean dark, int bg, int text, int textDim, int boardBg, int cellBg,
                    int chipBg, int chipLabel, int chipValue, int cardBg, int scrim,
                    int buttonBg, int buttonText, int buttonAltBg, int buttonAltText,
                    int accent, int ripple, int divider, int scoreFloat) {
        this.dark = dark;
        this.bg = bg;
        this.text = text;
        this.textDim = textDim;
        this.boardBg = boardBg;
        this.cellBg = cellBg;
        this.chipBg = chipBg;
        this.chipLabel = chipLabel;
        this.chipValue = chipValue;
        this.cardBg = cardBg;
        this.scrim = scrim;
        this.buttonBg = buttonBg;
        this.buttonText = buttonText;
        this.buttonAltBg = buttonAltBg;
        this.buttonAltText = buttonAltText;
        this.accent = accent;
        this.ripple = ripple;
        this.divider = divider;
        this.scoreFloat = scoreFloat;
    }

    public static Palette of(boolean dark) {
        return dark ? dark() : light();
    }

    public static Palette light() {
        return new Palette(false,
                0xFFFAF8EF, // bg
                0xFF3D3730, // text
                0xFF8C8279, // textDim
                0xFFBBADA0, // boardBg
                0xFFCDC1B4, // cellBg
                0xFFA8968A, // chipBg
                0xFFF5EEE5, // chipLabel
                0xFFFFFFFF, // chipValue
                0xFFFFFAF0, // cardBg
                0xF5FAF8EF, // scrim
                0xFF8F7A66, // buttonBg
                0xFFF9F6F2, // buttonText
                0xFFE7DDD0, // buttonAltBg
                0xFF6F655C, // buttonAltText
                0xFFF2B179, // accent
                0x33FFFFFF, // ripple
                0x1A000000, // divider
                0xFFC08048);// scoreFloat
    }

    public static Palette dark() {
        return new Palette(true,
                0xFF171614,
                0xFFF2EAE0,
                0xFF9A8F83,
                0xFF24201C,
                0xFF2C2823,
                0xFF2B2723,
                0xFF9C9184,
                0xFFF2EAE0,
                0xFF23201C,
                0xF5171614,
                0xFFE0AE72,
                0xFF2A2015,
                0xFF332E29,
                0xFFD8CDBF,
                0xFFE8B27C,
                0x33FFFFFF,
                0x26FFFFFF,
                0xFFE9C08E);
    }

    /** Background of a tile with the given face value. */
    public int tileColor(int value) {
        if (!dark) {
            switch (value) {
                case 2: return 0xFFEEE4DA;
                case 4: return 0xFFEDE0C8;
                case 8: return 0xFFF2B179;
                case 16: return 0xFFF59563;
                case 32: return 0xFFF67C5F;
                case 64: return 0xFFF65E3B;
                case 128: return 0xFFEDCF72;
                case 256: return 0xFFEDCC61;
                case 512: return 0xFFEDC850;
                case 1024: return 0xFFEDC53F;
                case 2048: return 0xFFEDC22E;
                default: return 0xFF3C3A32;
            }
        }
        switch (value) {
            case 2: return 0xFF4A443C;
            case 4: return 0xFF5B5249;
            case 8: return 0xFFB9773F;
            case 16: return 0xFFB96138;
            case 32: return 0xFFAE4C34;
            case 64: return 0xFF9E3626;
            case 128: return 0xFFB0913F;
            case 256: return 0xFFB58F32;
            case 512: return 0xFFB28B26;
            case 1024: return 0xFFAC851C;
            case 2048: return 0xFFA67D12;
            default: return 0xFF4A4238;
        }
    }

    /** Text colour that keeps enough contrast on top of {@link #tileColor(int)}. */
    public int tileTextColor(int value) {
        if (dark) {
            return value <= 4 ? 0xFFE9DFD2 : 0xFFFFF7EC;
        }
        return value <= 4 ? 0xFF776E65 : 0xFFF9F6F2;
    }
}

