package com.pure2048.game;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.pure2048.core.Stats;
import com.pure2048.games.SokobanLevels;
import com.pure2048.games.ddz.DdzSimpleAI;

/** Launcher screen: one card per mini game. */
public final class HomeActivity extends ThemedActivity {

    private static final int ACCENT_2048 = 0xFFF2B179;
    private static final int ACCENT_SOKOBAN = 0xFFB08968;
    private static final int ACCENT_NUMBER = 0xFFC0503F;
    private static final int ACCENT_STACK = 0xFF7FB069;
    private static final int ACCENT_DDZ = 0xFFC0503F;
    private static final int ACCENT_G24 = 0xFF5B8DB8;
    private static final int ACCENT_BJ = 0xFF7FB069;

    private Stats stats;
    private LinearLayout grid;
    private GameCard card2048;
    private GameCard cardSokoban;
    private GameCard cardNumber;
    private GameCard cardStack;
    private GameCard cardDdz;
    private GameCard cardG24;
    private GameCard cardBJ;

    @Override
    protected int layoutId() {
        return R.layout.activity_home;
    }

    @Override
    protected void onReady() {
        stats = store.loadStats();
        grid = findViewById(R.id.grid);
        ((TextView) findViewById(R.id.home_title)).setTextColor(palette.text);
        TextView settings = findViewById(R.id.settings);
        styleButton(settings, false);
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSettings();
            }
        });
        buildGrid();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (grid != null) {
            refreshCards();
        }
    }

    private void buildGrid() {
        grid.removeAllViews();
        card2048 = new GameCard(this, palette, GameCard.GAME_2048,
                getString(R.string.game_2048), "", ACCENT_2048);
        cardSokoban = new GameCard(this, palette, GameCard.SOKOBAN,
                getString(R.string.game_sokoban), "", ACCENT_SOKOBAN);
        cardNumber = new GameCard(this, palette, GameCard.NUMBER,
                getString(R.string.game_number), "", ACCENT_NUMBER);

        cardStack = new GameCard(this, palette, GameCard.STACK,
                getString(R.string.game_stack), "", ACCENT_STACK);
        cardDdz = new GameCard(this, palette, GameCard.DDZ,
                getString(R.string.game_ddz), "", ACCENT_DDZ);
        cardG24 = new GameCard(this, palette, GameCard.G24,
                getString(R.string.game_24), "", ACCENT_G24);
        cardBJ = new GameCard(this, palette, GameCard.BJ21,
                getString(R.string.game_21), "", ACCENT_BJ);
        addRow(card2048, cardSokoban);
        addRow(cardNumber, cardStack);
        addRow(cardDdz, cardG24);
        addRow(cardBJ, null);

        card2048.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, MainActivity.class));
            }
        });
        cardSokoban.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, SokobanActivity.class));
            }
        });
        cardBJ.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, BlackjackActivity.class));
            }
        });
        cardG24.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, Game24Activity.class));
            }
        });
        cardDdz.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, DdzActivity.class));
            }
        });
        cardStack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, StackMatchActivity.class));
            }
        });
        cardNumber.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, NumberPuzzleActivity.class));
            }
        });        refreshCards();
    }

    private void addRow(GameCard left, GameCard right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dpi(this, 116f));
        rowParams.topMargin = Ui.dpi(this, 8f);
        grid.addView(row, rowParams);

        LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        leftParams.rightMargin = Ui.dpi(this, 4f);
        row.addView(left, leftParams);

        if (right != null) {
            LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            rightParams.leftMargin = Ui.dpi(this, 4f);
            row.addView(right, rightParams);
        } else {
            View spacer = new View(this);
            LinearLayout.LayoutParams spacerParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            spacerParams.leftMargin = Ui.dpi(this, 4f);
            row.addView(spacer, spacerParams);
        }
    }

    private void refreshCards() {
        stats = store.loadStats();
        long best2048 = stats.bestScore(4);
        card2048.setSubtitle(best2048 > 0
                ? getString(R.string.best_score, best2048)
                : getString(R.string.game_2048_desc));

        int level = store.sokobanLevel();
        int solved = Integer.bitCount(store.sokobanSolvedMask());
        if (solved >= SokobanLevels.count()) {
            cardSokoban.setSubtitle(getString(R.string.all_clear));
        } else {
            cardSokoban.setSubtitle(getString(R.string.level_label, level + 1)
                    + " \u00b7 " + solved + "/" + SokobanLevels.count());
        }

        int numberSize = store.numberSize();
        int stackLevel = store.stackLevel();
        cardStack.setSubtitle(getString(R.string.level_label, stackLevel));

        cardDdz.setSubtitle(getString(R.string.ddz_mode_fmt,
                difficultyName(store.ddzDifficulty())));

        int numberBest = store.numberBest(numberSize);
        cardNumber.setSubtitle(numberBest > 0
                ? getString(R.string.number_size_fmt, numberSize, numberSize) + " \u00b7 "
                    + getString(R.string.best_moves, numberBest)
                : getString(R.string.game_number_desc));
    }

    private String difficultyName(int difficulty) {
        switch (difficulty) {
            case DdzSimpleAI.LEVEL_EASY: return getString(R.string.ddz_chip_easy);
            case DdzSimpleAI.LEVEL_HARD: return getString(R.string.ddz_chip_hard);
            case DdzSimpleAI.LEVEL_MASTER: return getString(R.string.ddz_chip_master);
            default: return getString(R.string.ddz_chip_normal);
        }
    }

    private void openSettings() {
        Dialogs.settings(this, palette, store, null, new Dialogs.SettingsCallback() {
            @Override
            public void onTheme(int theme) {
                store.setTheme(theme);
                recreate();
            }

            @Override
            public void onHaptics(boolean enabled) {
                Haptics.fire(HomeActivity.this, store, Haptics.MERGE);
            }

            @Override
            public void onHapticStrength(int strength) {
                // Previewed by the sheet.
            }

            @Override
            public void onSound(boolean enabled) {
                if (!enabled) {
                    return;
                }
                if (sfx != null) {
                    sfx.playMerge();
                }
            }

            @Override
            public void onClearRecords() {
                store.clearAll();
                store.resetGameRecords();
                store.saveStats(new Stats());
                refreshCards();
            }
        });
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
    }
}
