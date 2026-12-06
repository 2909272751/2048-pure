package com.pure2048.game;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import com.pure2048.games.NumberPuzzle;

import java.util.Locale;

/** Sliding number puzzle screen: size choice, timer, moves, autosave. */
public final class NumberPuzzleActivity extends ThemedActivity implements NumberPuzzleView.Listener {

    private NumberPuzzle game;
    private NumberPuzzleView board;
    private TextView meta;
    private TextView[] chips = new TextView[3];
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int elapsedSeconds;
    private boolean finished;
    private int size = 4;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (finished) {
                return;
            }
            elapsedSeconds++;
            updateMeta();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected int layoutId() {
        return R.layout.activity_number;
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
                if (game != null && game.undo()) {
                    finished = false;
                    board.setGame(game);
                    updateMeta();
                    Haptics.fire(NumberPuzzleActivity.this, store, Haptics.LIGHT);
                }
            }
        });
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (game != null) {
                    game.restart();
                    finished = false;
                    elapsedSeconds = 0;
                    board.setGame(game);
                    updateMeta();
                    startTicker();
                }
            }
        });

        chips[0] = findViewById(R.id.size_3);
        chips[1] = findViewById(R.id.size_4);
        chips[2] = findViewById(R.id.size_5);
        for (int i = 0; i < chips.length; i++) {
            final int target = i + 3;
            chips[i].setText(getString(R.string.number_size_fmt, target, target));
            chips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (target == size) {
                        return;
                    }
                    startNewGame(target);
                }
            });
        }

        restoreOrStart();
    }

    private void restoreOrStart() {
        String saved = store.numberState();
        if (saved != null && !saved.isEmpty()) {
            NumberPuzzle restored = parseState(saved);
            if (restored != null) {
                game = restored;
                size = restored.size();
                finished = restored.isSolved();
                board.setGame(game);
                updateChips();
                updateMeta();
                if (!finished) {
                    startTicker();
                }
                return;
            }
        }
        startNewGame(store.numberSize());
    }

    private void startNewGame(int newSize) {
        size = newSize;
        game = NumberPuzzle.shuffled(size, System.nanoTime());
        elapsedSeconds = 0;
        finished = false;
        store.setNumberSize(size);
        store.clearNumberState();
        board.setGame(game);
        board.setContentDescription(getString(R.string.game_number) + " "
                + getString(R.string.number_size_fmt, size, size));
        updateChips();
        updateMeta();
        startTicker();
    }

    private void startTicker() {
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1000L);
    }

    private void updateChips() {
        for (int i = 0; i < chips.length; i++) {
            boolean selected = (i + 3) == size;
            chips[i].setBackground(selected
                    ? Ui.ripple(palette.accent, Ui.dp(this, 12f), 0x33000000)
                    : Ui.ripple(palette.buttonAltBg, Ui.dp(this, 12f),
                            palette.dark ? 0x33FFFFFF : 0x22000000));
            chips[i].setTextColor(selected ? 0xFF2A2015 : palette.text);
            chips[i].setTypeface(Ui.medium());
        }
    }

    private void updateMeta() {
        if (game == null) {
            return;
        }
        int best = store.numberBest(size);
        String text = getString(R.string.moves_label, game.moves())
                + "  \u00b7  " + getString(R.string.time_label, formatTime(elapsedSeconds));
        if (best > 0) {
            text = text + "  \u00b7  " + getString(R.string.best_moves, best);
        }
        meta.setText(text);
    }

    private static String formatTime(int seconds) {
        int minutes = seconds / 60;
        int rest = seconds % 60;
        return String.format(Locale.US, "%d:%02d", minutes, rest);
    }

    @Override
    public void onMoved() {
        updateMeta();
        Haptics.fire(this, store, Haptics.LIGHT);
        if (store.sound()) {
            sfx.playMove();
        }
        saveState();
    }

    @Override
    public void onSolved() {
        if (finished) {
            return;
        }
        finished = true;
        handler.removeCallbacks(ticker);
        Haptics.fire(this, store, Haptics.HEAVY);
        if (store.sound()) {
            sfx.playMerge();
        }
        int moves = game.moves();
        int best = store.numberBest(size);
        boolean record = best == 0 || moves < best;
        if (record) {
            store.setNumberBest(size, moves);
        }
        store.clearNumberState();
        updateMeta();
        String message = getString(R.string.moves_label, moves) + "  \u00b7  "
                + getString(R.string.time_label, formatTime(elapsedSeconds));
        if (record) {
            message = getString(R.string.new_record) + "  \u00b7  " + message;
        }
        Dialogs.result(this, palette, getString(R.string.number_win), message,
                getString(R.string.play_again), new Runnable() {
                    @Override
                    public void run() {
                        startNewGame(size);
                    }
                }, getString(R.string.back), new Runnable() {
                    @Override
                    public void run() {
                        finish();
                    }
                });
    }

    private void saveState() {
        if (game == null || game.isSolved()) {
            return;
        }
        StringBuilder builder = new StringBuilder();
        builder.append(size).append(';').append(game.moves()).append(';')
                .append(elapsedSeconds).append(';');
        int[] cells = game.cellsCopy();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(cells[i]);
        }
        store.setNumberState(builder.toString());
    }

    private NumberPuzzle parseState(String raw) {
        try {
            String[] parts = raw.split(";", 4);
            if (parts.length != 4) {
                return null;
            }
            int parsedSize = Integer.parseInt(parts[0]);
            int moves = Integer.parseInt(parts[1]);
            int seconds = Integer.parseInt(parts[2]);
            String[] values = parts[3].split(",");
            if (parsedSize < 3 || parsedSize > 5 || values.length != parsedSize * parsedSize) {
                return null;
            }
            int[] cells = new int[values.length];
            for (int i = 0; i < values.length; i++) {
                cells[i] = Integer.parseInt(values[i]);
            }
            NumberPuzzle puzzle = NumberPuzzle.fromState(parsedSize, cells, moves);
            if (puzzle == null) {
                return null;
            }
            elapsedSeconds = Math.max(0, seconds);
            size = parsedSize;
            return puzzle;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @Override
    protected void onPause() {
        saveState();
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!finished && game != null) {
            startTicker();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        super.onDestroy();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }
}
