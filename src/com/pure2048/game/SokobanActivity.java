package com.pure2048.game;

import android.view.View;
import android.widget.TextView;

import com.pure2048.games.Sokoban;
import com.pure2048.games.SokobanHint;
import com.pure2048.games.SokobanLevels;

/** Sokoban screen: swipe to move, undo, restart, level progress. */
public final class SokobanActivity extends ThemedActivity implements SokobanView.Listener {

    private Sokoban game;
    private SokobanView board;
    private TextView meta;
    private int levelIndex;
    private boolean levelDone;

    @Override
    protected int layoutId() {
        return R.layout.activity_sokoban;
    }

    @Override
    protected void onReady() {
        ((TextView) findViewById(R.id.title)).setTextColor(palette.text);
        ((TextView) findViewById(R.id.back)).setTextColor(palette.text);
        meta = findViewById(R.id.meta);
        meta.setTextColor(palette.textDim);
        board = findViewById(R.id.board);
        board.setPalette(palette);
        board.setListener(this);

        TextView undo = findViewById(R.id.undo);
        TextView retry = findViewById(R.id.retry);
        final TextView hint = findViewById(R.id.hint);
        styleButton(undo, false);
        styleButton(hint, false);
        styleButton(retry, true);
        hint.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SokobanHint.Hint found = SokobanHint.find(game);
                if (found == null) {
                    return;
                }
                board.showHint(found.boxX, found.boxY, found.toX, found.toY);
                Haptics.fire(SokobanActivity.this, store, Haptics.LIGHT);
            }
        });

        findViewById(R.id.back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        undo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game != null && game.undo()) {
                    board.setGame(game);
                    levelDone = false;
                    updateMeta();
                    Haptics.fire(SokobanActivity.this, store, Haptics.LIGHT);
                }
            }
        });
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game != null) {
                    game.restart();
                    board.setGame(game);
                    levelDone = false;
                    updateMeta();
                }
            }
        });

        loadLevel(store.sokobanLevel());
    }

    private void loadLevel(int index) {
        levelIndex = Math.max(0, Math.min(SokobanLevels.count() - 1, index));
        game = Sokoban.parse(SokobanLevels.level(levelIndex));
        levelDone = false;
        board.setGame(game);
        board.setContentDescription(getString(R.string.game_sokoban) + " "
                + getString(R.string.level_label, levelIndex + 1));
        updateMeta();
    }

    private void updateMeta() {
        meta.setText(getString(R.string.level_label, levelIndex + 1) + "  \u00b7  "
                + getString(R.string.moves_label, game.moves()));
    }

    @Override
    public void onMove(int direction) {
        if (game == null || levelDone) {
            return;
        }
        int playerX = game.playerX();
        int playerY = game.playerY();
        int[] boxX = new int[game.boxCount()];
        int[] boxY = new int[game.boxCount()];
        for (int i = 0; i < boxX.length; i++) {
            boxX[i] = game.boxX(i);
            boxY[i] = game.boxY(i);
        }
        if (!game.move(direction)) {
            return;
        }
        board.animateFrom(playerX, playerY, boxX, boxY);
        updateMeta();
        Haptics.fire(this, store, Haptics.LIGHT);
        if (store.sound()) {
            sfx.playMove();
        }
        if (game.isSolved()) {
            onLevelSolved();
        }
    }

    private void onLevelSolved() {
        levelDone = true;
        Haptics.fire(this, store, Haptics.HEAVY);
        if (store.sound()) {
            sfx.playMerge();
        }
        store.setSokobanSolvedMask(store.sokobanSolvedMask() | (1 << levelIndex));
        final boolean last = levelIndex >= SokobanLevels.count() - 1;
        if (!last) {
            store.setSokobanLevel(levelIndex + 1);
        }
        String title = last ? getString(R.string.all_clear) : getString(R.string.sokoban_win);
        String message = getString(R.string.moves_label, game.moves());
        String primaryLabel = last ? getString(R.string.play_again) : getString(R.string.next_level);
        Dialogs.result(this, palette, title, message, primaryLabel, new Runnable() {
            @Override
            public void run() {
                loadLevel(last ? 0 : levelIndex + 1);
            }
        }, getString(R.string.retry), new Runnable() {
            @Override
            public void run() {
                loadLevel(levelIndex);
            }
        });
    }
}
