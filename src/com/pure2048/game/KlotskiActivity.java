package com.pure2048.game;

import android.view.View;
import android.widget.TextView;

import com.pure2048.games.Klotski;

/** Klotski screen: drag blocks, undo, restart, best move count. */
public final class KlotskiActivity extends ThemedActivity implements KlotskiView.Listener {

    private Klotski game;
    private KlotskiView board;
    private TextView meta;
    private boolean finished;

    @Override
    protected int layoutId() {
        return R.layout.activity_klotski;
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
        styleButton(undo, false);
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
                    finished = false;
                    board.setGame(game);
                    updateMeta();
                    Haptics.fire(KlotskiActivity.this, store, Haptics.LIGHT);
                }
            }
        });
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                restart();
            }
        });

        restart();
    }

    private void restart() {
        game = new Klotski();
        finished = false;
        board.setGame(game);
        updateMeta();
    }

    private void updateMeta() {
        int best = store.klotskiBest();
        String text = getString(R.string.moves_label, game.moves());
        if (best > 0) {
            text = text + "  \u00b7  " + getString(R.string.best_moves, best);
        }
        meta.setText(text);
    }

    @Override
    public void onMoved() {
        updateMeta();
        Haptics.fire(this, store, Haptics.LIGHT);
        if (store.sound()) {
            sfx.playMove();
        }
        if (game.isSolved() && !finished) {
            finished = true;
            Haptics.fire(this, store, Haptics.HEAVY);
            if (store.sound()) {
                sfx.playMerge();
            }
            int moves = game.moves();
            int best = store.klotskiBest();
            if (best == 0 || moves < best) {
                store.setKlotskiBest(moves);
            }
            updateMeta();
            Dialogs.result(this, palette, getString(R.string.klotski_win),
                    getString(R.string.moves_label, moves),
                    getString(R.string.play_again), new Runnable() {
                        @Override
                        public void run() {
                            restart();
                        }
                    }, getString(R.string.back), new Runnable() {
                        @Override
                        public void run() {
                            finish();
                        }
                    });
        }
    }
}
