package com.pure2048.game;

import android.view.View;
import android.widget.TextView;

import com.pure2048.games.StackMatch;

/** Stack-match puzzle screen ("sheep style"): tap free tiles, clear triples. */
public final class StackMatchActivity extends ThemedActivity implements StackMatchView.Listener {

    private StackMatch game;
    private StackMatchView board;
    private TextView meta;
    private TextView undo;
    private TextView shuffle;
    private TextView remove;
    private boolean finished;

    @Override
    protected int layoutId() {
        return R.layout.activity_stack;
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

        undo = findViewById(R.id.undo);
        shuffle = findViewById(R.id.shuffle);
        remove = findViewById(R.id.remove);
        TextView retry = findViewById(R.id.retry);
        styleButton(undo, false);
        styleButton(shuffle, false);
        styleButton(remove, false);
        styleButton(retry, true);

        findViewById(R.id.back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        undo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game.undo()) {
                    board.invalidate();
                    updateMeta();
                    Haptics.fire(StackMatchActivity.this, store, Haptics.LIGHT);
                }
            }
        });
        shuffle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game.recycle()) {
                    board.invalidate();
                    updateMeta();
                    Haptics.fire(StackMatchActivity.this, store, Haptics.MERGE);
                }
            }
        });
        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game.removeThree()) {
                    board.invalidate();
                    updateMeta();
                    Haptics.fire(StackMatchActivity.this, store, Haptics.MERGE);
                }
            }
        });
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                start();
            }
        });

        start();
    }

    private void start() {
        game = new StackMatch();
        game.startLevel(Math.max(1, store.stackLevel()));
        finished = false;
        board.setGame(game);
        updateMeta();
    }

    private void updateMeta() {
        String text = getString(R.string.level_label, game.level())
                + "  \u00b7  " + getString(R.string.stack_left, game.remaining());
        meta.setText(text);
        undo.setText(getString(R.string.stack_undo) + " " + game.undosLeft());
        shuffle.setText(getString(R.string.stack_shuffle) + " " + game.recyclesLeft());
        remove.setText(getString(R.string.stack_remove) + " " + game.removalsLeft());
        boolean canUndo = game.undosLeft() > 0;
        boolean canShuffle = game.recyclesLeft() > 0;
        boolean canRemove = game.removalsLeft() > 0;
        undo.setAlpha(canUndo ? 1f : 0.4f);
        shuffle.setAlpha(canShuffle ? 1f : 0.4f);
        remove.setAlpha(canRemove ? 1f : 0.4f);
    }

    @Override
    public void onTap(StackMatch.TapResult result) {
        updateMeta();
        if (result.clearedCount > 0) {
            Haptics.fire(this, store, Haptics.MERGE);
            if (store.sound()) {
                sfx.playMerge();
            }
        } else {
            Haptics.fire(this, store, Haptics.LIGHT);
            if (store.sound()) {
                sfx.playMove();
            }
        }
        if (result.levelDone) {
            onLevelDone();
        }
    }

    private void onLevelDone() {
        if (finished) {
            return;
        }
        finished = true;
        Haptics.fire(this, store, Haptics.HEAVY);
        if (store.sound()) {
            sfx.playMerge();
        }
        int nextLevel = game.level() + 1;
        store.setStackLevel(nextLevel);
        if (game.score() > store.stackBest()) {
            store.setStackBest(game.score());
        }
        Dialogs.result(this, palette, getString(R.string.stack_clear),
                getString(R.string.level_label, game.level()) + "  \u00b7  "
                        + getString(R.string.moves_label, game.score()),
                getString(R.string.next_level), new Runnable() {
                    @Override
                    public void run() {
                        game.startLevel(store.stackLevel());
                        finished = false;
                        board.setGame(game);
                        updateMeta();
                    }
                }, getString(R.string.retry), new Runnable() {
                    @Override
                    public void run() {
                        start();
                    }
                });
    }

    @Override
    public void onGameOver() {
        if (finished) {
            return;
        }
        finished = true;
        Haptics.fire(this, store, Haptics.HEAVY);
        if (game.score() > store.stackBest()) {
            store.setStackBest(game.score());
        }
        Dialogs.result(this, palette, getString(R.string.game_over),
                getString(R.string.level_label, game.level()) + "  \u00b7  "
                        + getString(R.string.moves_label, game.score()),
                getString(R.string.play_again), new Runnable() {
                    @Override
                    public void run() {
                        start();
                    }
                }, getString(R.string.back), new Runnable() {
                    @Override
                    public void run() {
                        finish();
                    }
                });
    }
}
