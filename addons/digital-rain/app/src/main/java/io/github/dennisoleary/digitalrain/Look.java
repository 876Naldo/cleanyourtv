package io.github.dennisoleary.digitalrain;

import android.content.Context;
import android.content.SharedPreferences;

/** What the rain looks like, read from the settings screen's choices. The screensaver and the preview share it. */
final class Look {

    static final class Palette {
        final String name;
        final int background;
        final int head;
        final int[] trails;

        Palette(String name, int background, int head, int... trails) {
            this.name = name;
            this.background = background;
            this.head = head;
            this.trails = trails;
        }
    }

    static final Palette[] PALETTES = {
            new Palette("Matrix", 0xFF000000, 0xFFD8FFD8, 0xFF00FF41),
            new Palette("Catppuccin", 0xFF1E1E2E, 0xFFCDD6F4, 0xFFCBA6F7, 0xFF89B4FA, 0xFF94E2D5, 0xFFF5C2E7, 0xFFA6E3A1),
            new Palette("Gruvbox", 0xFF282828, 0xFFEBDBB2, 0xFFB8BB26, 0xFFFABD2F, 0xFFFE8019, 0xFF8EC07C),
            new Palette("Nord", 0xFF2E3440, 0xFFECEFF4, 0xFF88C0D0, 0xFF81A1C1, 0xFF5E81AC, 0xFF8FBCBB),
            new Palette("Dracula", 0xFF282A36, 0xFFF8F8F2, 0xFFBD93F9, 0xFFFF79C6, 0xFF50FA7B, 0xFF8BE9FD),
            new Palette("Tokyo Night", 0xFF1A1B26, 0xFFC0CAF5, 0xFF7AA2F7, 0xFFBB9AF7, 0xFF7DCFFF, 0xFF9ECE6A),
            new Palette("Rosé Pine", 0xFF191724, 0xFFE0DEF4, 0xFFEBBCBA, 0xFFC4A7E7, 0xFF9CCFD8, 0xFFF6C177),
            new Palette("Solarized", 0xFF002B36, 0xFFEEE8D5, 0xFF859900, 0xFF2AA198, 0xFF268BD2, 0xFFB58900),
            new Palette("Everforest", 0xFF2D353B, 0xFFD3C6AA, 0xFFA7C080, 0xFF83C092, 0xFF7FBBB3, 0xFFDBBC7F),
            new Palette("Amber terminal", 0xFF000000, 0xFFFFE7B3, 0xFFFFB000),
            new Palette("Red alert", 0xFF000000, 0xFFFFD6D6, 0xFFFF2A2A),
    };

    static final String[] SPEEDS = {"Slow", "Normal", "Fast"};
    static final float[] SPEED_SCALES = {0.6f, 1f, 1.6f};
    static final String[] DENSITIES = {"Sparse", "Normal", "Dense"};
    static final String[] SIZES = {"Small", "Medium", "Large"};
    static final float[] SIZE_DP = {9f, 12f, 16f};

    final Palette palette;
    final float speedScale;
    final int dropsPerColumn;
    final float cellDp;

    private Look(Palette palette, float speedScale, int dropsPerColumn, float cellDp) {
        this.palette = palette;
        this.speedScale = speedScale;
        this.dropsPerColumn = dropsPerColumn;
        this.cellDp = cellDp;
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("look", Context.MODE_PRIVATE);
    }

    static Look read(Context context) {
        SharedPreferences p = prefs(context);
        return new Look(PALETTES[clamp(p.getInt("palette", 0), PALETTES.length)],
                SPEED_SCALES[clamp(p.getInt("speed", 1), SPEED_SCALES.length)],
                clamp(p.getInt("density", 1), DENSITIES.length) + 1,
                SIZE_DP[clamp(p.getInt("size", 1), SIZE_DP.length)]);
    }

    static int clamp(int value, int count) {
        return Math.max(0, Math.min(count - 1, value));
    }
}
