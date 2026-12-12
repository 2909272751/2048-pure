package com.pure2048.game;

import android.view.View;
import android.widget.TextView;

import com.pure2048.games.Game24;

/** 24-point puzzle screen: merge four cards with + - * / to reach exactly 24. */
public final class Game24Activity extends ThemedActivity implements Game24View.Listener {

    private Game24 game;
    private Game24View board;
    private TextView meta;
    private TextView hintText;
    private TextView undo;
    private TextView hint;
    private boolean finished;

    @Override
    protected int layoutId() {
        return R.layout.activity_g24;
    }

    @Override
    protected void onReady() {
        ((TextView) findViewById(R.id.title)).setTextColor(palette.text);
        ((TextView) findViewById(R.id.back)).setTextColor(palette.text);
        meta = findViewById(R.id.meta);
        meta.setTextColor(palette.textDim);
        hintText = findViewById(R.id.hint_text);
        hintText.setTextColor(palette.textDim);

        board = findViewById(R.id.board);
        board.setPalette(palette);
        board.setListener(this);

        undo = findViewById(R.id.undo);
        hint = findViewById(R.id.hint);
        TextView retry = findViewById(R.id.retry);
        styleButton(undo, false);
        styleButton(hint, false);
        styleButton(retry, true);

        findViewById(R.id.back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        bindOperator(R.id.op_add, '+');
        bindOperator(R.id.op_sub, '-');
        bindOperator(R.id.op_mul, '*');
        bindOperator(R.id.op_div, '/');

        undo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game.undo()) {
                    board.clearSelection();
                    hintText.setText("");
                    finalizeState();
                }
            }
        });
        hint.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String solution = Game24.findSolution(game.ranks());
                hintText.setText(solution == null
                        ? getString(R.string.g24_no_solution)
                        : getString(R.string.g24_hint_prefix, solution));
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
        finished = false;
        game = new Game24();
        board.setGame(game);
        hintText.setText("");
        finalizeState();
    }

    private void bindOperator(int viewId, final char op) {
        findViewById(viewId).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                applyOperator(op);
            }
        });
    }

    private void applyOperator(char op) {
        if (finished || game.isSolved()) {
            return;
        }
        int first = board.firstSlot();
        int second = board.secondSlot();
        if (first < 0 || second < 0) {
            hintText.setText(getString(R.string.g24_need_two));
            return;
        }
        if (!game.combine(first, second, op)) {
            hintText.setText(getString(R.string.g24_illegal));
            return;
        }
        hintText.setText("");
        board.clearSelection();
        Haptics.fire(this, store, Haptics.LIGHT);
        if (store.sound()) {
            sfx.playMove();
        }
        finalizeState();
        if (game.isSolved()) {
            onSolved();
        }
    }

    private void finalizeState() {
        int remaining = game.aliveCount();
        meta.setText(getString(R.string.g24_left, remaining));
        undo.setAlpha(game.canUndo() ? 1f : 0.4f);
        board.invalidate();
        if (remaining == 1 && !game.isSolved()) {
            hintText.setText(getString(R.string.g24_not_24));
        }
    }

    private void onSolved() {
        if (finished) {
            return;
        }
        finished = true;
        Haptics.fire(this, store, Haptics.HEAVY);
        if (store.sound()) {
            sfx.playMerge();
        }
        Dialogs.result(this, palette, getString(R.string.g24_solved),
                getString(R.string.g24_solved_body, game.exprText(0)),
                getString(R.string.next_level), new Runnable() {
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

    @Override
    public void onSelectionChanged(int firstSlot, int secondSlot) {
        // The activity only needs to know whether an operator may be applied; the
        // buttons stay enabled and report a hint text instead.
    }
}
