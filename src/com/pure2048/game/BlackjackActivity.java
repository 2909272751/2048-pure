package com.pure2048.game;

import android.view.View;
import android.widget.TextView;

import com.pure2048.games.Blackjack;

/** Blackjack screen: bet, then hit, stand or double against the dealer. */
public final class BlackjackActivity extends ThemedActivity {

    private Blackjack game;
    private BlackjackView table;
    private TextView primary;
    private TextView hit;
    private TextView stand;
    private TextView doubleButton;
    private TextView betDown;
    private TextView betUp;
    private boolean settledSaved;

    @Override
    protected int layoutId() {
        return R.layout.activity_bj;
    }

    @Override
    protected void onReady() {
        ((TextView) findViewById(R.id.title)).setTextColor(palette.text);
        ((TextView) findViewById(R.id.back)).setTextColor(palette.text);

        table = findViewById(R.id.table);
        table.setPalette(palette);

        primary = findViewById(R.id.primary);
        hit = findViewById(R.id.hit);
        stand = findViewById(R.id.stand);
        doubleButton = findViewById(R.id.act_double);
        betDown = findViewById(R.id.bet_down);
        betUp = findViewById(R.id.bet_up);
        styleButton(primary, true);
        styleButton(hit, false);
        styleButton(stand, false);
        styleButton(doubleButton, false);
        styleButton(betDown, false);
        styleButton(betUp, false);

        findViewById(R.id.back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveChips();
                finish();
            }
        });

        primary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onPrimary();
            }
        });
        hit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game.hit()) {
                    afterAction();
                }
            }
        });
        stand.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game.stand()) {
                    afterAction();
                }
            }
        });
        doubleButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game.doubleDown()) {
                    afterAction();
                }
            }
        });
        betDown.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                game.setBet(game.bet() - Blackjack.MIN_BET);
                updateButtons();
                table.invalidate();
            }
        });
        betUp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                game.setBet(game.bet() + Blackjack.MIN_BET);
                updateButtons();
                table.invalidate();
            }
        });

        game = new Blackjack(store.bjChips(), System.nanoTime());
        table.setGame(game);
        settledSaved = false;
        updateButtons();
    }

    private void onPrimary() {
        if (game.phase() == Blackjack.Phase.BETTING) {
            if (game.deal()) {
                settledSaved = false;
                afterAction();
            }
        } else if (game.phase() == Blackjack.Phase.RESULT) {
            game.nextRound();
            saveChips();
            settledSaved = false;
            updateButtons();
            table.invalidate();
        }
    }

    private void afterAction() {
        if (game.phase() == Blackjack.Phase.RESULT) {
            if (store.sound()) {
                sfx.playMerge();
            }
            Haptics.fire(this, store,
                    game.outcome() == Blackjack.Outcome.WIN
                            || game.outcome() == Blackjack.Outcome.BLACKJACK
                            ? Haptics.HEAVY : Haptics.LIGHT);
            saveChips();
        } else {
            if (store.sound()) {
                sfx.playMove();
            }
            Haptics.fire(this, store, Haptics.LIGHT);
        }
        updateButtons();
        table.invalidate();
    }

    private void saveChips() {
        if (game == null) {
            return;
        }
        store.setBjChips(game.chips());
        settledSaved = true;
    }

    private void updateButtons() {
        boolean betting = game.phase() == Blackjack.Phase.BETTING;
        boolean playing = game.phase() == Blackjack.Phase.PLAYING;
        boolean result = game.phase() == Blackjack.Phase.RESULT;

        primary.setText(betting ? getString(R.string.bj_deal)
                : result ? getString(R.string.bj_next) : getString(R.string.bj_deal));
        setEnabled(primary, betting || result);
        setEnabled(hit, playing);
        setEnabled(stand, playing);
        setEnabled(doubleButton, playing && game.canDouble());
        setEnabled(betDown, betting);
        setEnabled(betUp, betting);
    }

    private static void setEnabled(TextView view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : 0.4f);
    }

    @Override
    protected void onPause() {
        saveChips();
        super.onPause();
    }
}
