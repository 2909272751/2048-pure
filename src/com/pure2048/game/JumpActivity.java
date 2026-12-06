package com.pure2048.game;

import android.view.View;
import android.widget.TextView;

import com.pure2048.games.JumpGame;

/** "Jump jump" screen: charge, hop, chase the best score. */
public final class JumpActivity extends ThemedActivity implements JumpView.Listener {

    private JumpGame game;
    private JumpView board;
    private TextView scoreView;
    private TextView bestView;
    private boolean finished;

    @Override
    protected int layoutId() {
        return R.layout.activity_jump;
    }

    @Override
    protected void onReady() {
        ((TextView) findViewById(R.id.title)).setTextColor(palette.text);
        ((TextView) findViewById(R.id.back)).setTextColor(palette.text);
        ((TextView) findViewById(R.id.hint)).setTextColor(palette.textDim);
        scoreView = findViewById(R.id.score);
        bestView = findViewById(R.id.best);
        scoreView.setTextColor(palette.text);
        bestView.setTextColor(palette.textDim);
        board = findViewById(R.id.board);
        board.setPalette(palette);
        board.setListener(this);

        TextView retry = findViewById(R.id.retry);
        styleButton(retry, false);
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                restart();
            }
        });
        findViewById(R.id.back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        restart();
    }

    private void restart() {
        game = new JumpGame();
        finished = false;
        board.setGame(game);
        updateLabels();
    }

    private void updateLabels() {
        scoreView.setText(String.valueOf(game.score()));
        int best = Math.max(store.jumpBest(), game.score());
        bestView.setText(getString(R.string.best_score, best));
    }

    @Override
    public void onJumpResult(boolean perfect, boolean landed, int score, int combo) {
        updateLabels();
        if (landed) {
            Haptics.fire(this, store, perfect ? Haptics.MERGE : Haptics.LIGHT);
            if (store.sound()) {
                if (perfect) {
                    sfx.playMerge();
                } else {
                    sfx.playMove();
                }
            }
        }
    }

    @Override
    public void onGameOver(int score) {
        if (finished) {
            return;
        }
        finished = true;
        int best = store.jumpBest();
        if (score > best) {
            store.setJumpBest(score);
        }
        Haptics.fire(this, store, Haptics.HEAVY);
        updateLabels();
        Dialogs.result(this, palette, getString(R.string.game_over),
                getString(R.string.score) + "  " + score,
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
