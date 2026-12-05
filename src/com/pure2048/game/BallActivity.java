package com.pure2048.game;

import android.view.View;
import android.widget.TextView;

import com.pure2048.games.BallDrop;

/** "Happy balls" screen: spin the rings, drop the ball, avoid orange. */
public final class BallActivity extends ThemedActivity implements BallView.Listener {

    private BallDrop game;
    private BallView board;
    private TextView scoreView;
    private TextView bestView;
    private boolean finished;

    @Override
    protected int layoutId() {
        return R.layout.activity_ball;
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
        game = new BallDrop();
        finished = false;
        board.setGame(game);
        updateLabels();
    }

    private void updateLabels() {
        scoreView.setText(String.valueOf(game.score()));
        int best = Math.max(store.ballBest(), game.score());
        bestView.setText(getString(R.string.best_score, best));
    }

    @Override
    public void onAdvance(int score) {
        updateLabels();
        Haptics.fire(this, store, Haptics.LIGHT);
        if (store.sound()) {
            sfx.playMove();
        }
    }

    @Override
    public void onGameOver(int score) {
        if (finished) {
            return;
        }
        finished = true;
        int best = store.ballBest();
        if (score > best) {
            store.setBallBest(score);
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
