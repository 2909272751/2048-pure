package com.pure2048.game;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.pure2048.core.Game;
import com.pure2048.core.MoveResult;
import com.pure2048.core.Stats;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * The whole game lives in this single activity: a custom drawn board, a small
 * HUD and the result overlay. No fragments, no libraries, no ads, no network.
 */
public final class MainActivity extends Activity implements BoardView.Listener {

    public static final String VERSION = "1.0.0";

    private Store store;
    private Stats stats;
    private Game game;
    private Palette palette;
    private int restoredSize;

    private LinearLayout root;
    private TextView title;
    private TextView subtitle;
    private LinearLayout scoreChip;
    private LinearLayout bestChip;
    private TextView scoreValue;
    private TextView bestValue;
    private BoardView board;
    private TextView undoButton;
    private TextView newGameButton;
    private TextView settingsButton;

    private View overlay;
    private View overlayCard;
    private TextView overlayTitle;
    private TextView overlayMessage;
    private TextView overlayScore;
    private TextView overlayCaption;
    private TextView overlayPrimary;
    private TextView overlaySecondary;
    private boolean overlayVisible;
    private boolean overlayWin;

    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.getDefault());
    private long resumedAt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        store = new Store(this);
        setTheme(store.themeRes());
        super.onCreate(savedInstanceState);
        palette = Palette.of(store.isDark());

        configureWindow();
        setContentView(R.layout.activity_main);
        bindViews();
        applyPalette();
        applyInsets();

        stats = store.loadStats();
        restoredSize = store.boardSize();
        game = store.loadGame(restoredSize);
        boolean fresh = game == null;
        if (fresh) {
            game = new Game(restoredSize);
            stats.gameStarted();
        }

        board.setPalette(palette);
        board.setListener(this);
        board.setBoardSize(game.size());
        if (fresh) {
            board.setBoardAnimated(game.cellsCopy());
            store.saveStats(stats);
            store.saveGame(game);
        } else {
            board.setBoard(game.cellsCopy());
        }
        board.setContentDescription(describeBoard());
        refreshHud(false);

        if (game.isWon() && !game.isKeepPlaying()) {
            showOverlay(true);
        } else if (game.isOver()) {
            showOverlay(false);
        }
    }

    // ------------------------------------------------------------ view setup

    private void bindViews() {
        root = findViewById(R.id.root);
        title = findViewById(R.id.title);
        subtitle = findViewById(R.id.subtitle);
        scoreChip = findViewById(R.id.score_chip);
        bestChip = findViewById(R.id.best_chip);
        scoreValue = findViewById(R.id.score_value);
        bestValue = findViewById(R.id.best_value);
        board = findViewById(R.id.board);
        undoButton = findViewById(R.id.undo);
        newGameButton = findViewById(R.id.new_game);
        settingsButton = findViewById(R.id.settings);

        FrameLayout boardContainer = findViewById(R.id.board_container);
        overlay = LayoutInflater.from(this).inflate(R.layout.overlay_result, boardContainer, false);
        overlay.setVisibility(View.GONE);
        boardContainer.addView(overlay);
        overlayCard = overlay.findViewById(R.id.overlay_card);
        overlayTitle = overlay.findViewById(R.id.overlay_title);
        overlayMessage = overlay.findViewById(R.id.overlay_message);
        overlayScore = overlay.findViewById(R.id.overlay_score);
        overlayCaption = overlay.findViewById(R.id.overlay_caption);
        overlayPrimary = overlay.findViewById(R.id.overlay_primary);
        overlaySecondary = overlay.findViewById(R.id.overlay_secondary);
        overlayCard.setElevation(Ui.dp(this, 12f));

        undoButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                undo();
            }
        });
        newGameButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                requestNewGame();
            }
        });
        settingsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showSettings();
            }
        });
    }

    private void applyPalette() {
        root.setBackgroundColor(palette.bg);
        title.setTextColor(palette.text);
        subtitle.setTextColor(palette.textDim);
        scoreChip.setBackground(Ui.rounded(palette.chipBg, Ui.dp(this, 14f)));
        bestChip.setBackground(Ui.rounded(palette.chipBg, Ui.dp(this, 14f)));
        ((TextView) findViewById(R.id.score_label)).setTextColor(palette.chipLabel);
        ((TextView) findViewById(R.id.best_label)).setTextColor(palette.chipLabel);
        scoreValue.setTextColor(palette.chipValue);
        bestValue.setTextColor(palette.chipValue);
        styleButton(undoButton, false);
        styleButton(newGameButton, true);
        styleButton(settingsButton, false);
        board.setPalette(palette);
    }

    private void styleButton(TextView view, boolean primary) {
        float radius = Ui.dp(this, 15f);
        int ripple = primary
                ? (palette.dark ? 0x33000000 : 0x33FFFFFF)
                : (palette.dark ? 0x33FFFFFF : 0x22000000);
        view.setBackground(primary
                ? Ui.ripple(palette.buttonBg, radius, ripple)
                : Ui.ripple(palette.buttonAltBg, radius, ripple));
        view.setTextColor(primary ? palette.buttonText : palette.buttonAltText);
        view.setTypeface(Ui.medium());
        view.setGravity(Gravity.CENTER);
    }

    @SuppressWarnings("deprecation")
    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            modernBars(window);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            edgeToEdge(window);
        }
        applyBarIcons();
    }

    /** Kept separate so the API 29 classes are never verified on older devices. */
    @TargetApi(29)
    private void modernBars(Window window) {
        window.setNavigationBarDividerColor(Color.TRANSPARENT);
        window.setStatusBarContrastEnforced(false);
        window.setNavigationBarContrastEnforced(false);
    }

    @TargetApi(30)
    private void edgeToEdge(Window window) {
        window.setDecorFitsSystemWindows(false);
    }

    @SuppressWarnings("deprecation")
    private void applyBarIcons() {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!palette.dark) {
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void applyInsets() {
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                if (Build.VERSION.SDK_INT >= 30) {
                    applyModernInsets(view, insets);
                } else {
                    applyLegacyInsets(view, insets);
                }
                return insets;
            }
        });
    }

    @TargetApi(30)
    private void applyModernInsets(View view, WindowInsets insets) {
        Insets bars = insets.getInsets(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
    }

    @SuppressWarnings("deprecation")
    private void applyLegacyInsets(View view, WindowInsets insets) {
        view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
    }

    // --------------------------------------------------------------------- play

    @Override
    public void onSwipe(int direction) {
        if (overlayVisible || game.isOver()) {
            return;
        }
        if (board.isAnimating()) {
            board.finishAnimationNow();
        }
        boolean wasWon = game.isWon();
        MoveResult result = game.move(direction);
        if (result == MoveResult.NONE) {
            return;
        }
        int[] after = game.cellsCopy();
        board.animateMove(result, after, new Runnable() {
            @Override
            public void run() {
                onMoveSettled();
            }
        });

        if (result.gained > 0) {
            board.showScoreFloat(result.gained, result.mergeCount > 0 ? result.mergeDsts[0] : -1);
            haptic();
        }
        stats.moved(result.gained, game.maxTile(), game.size());
        if (!wasWon && game.isWon()) {
            stats.won();
        }
        stats.scoreObserved(game.size(), game.score());
        board.setContentDescription(describeBoard());
        refreshHud(true);
        store.saveGame(game);
        store.saveStats(stats);
    }

    private void onMoveSettled() {
        if (board.isAnimating()) {
            return;
        }
        refreshHud(false);
        if (game.isWon() && !game.isKeepPlaying()) {
            showOverlay(true);
        } else if (game.isOver()) {
            showOverlay(false);
        } else {
            hideOverlay();
        }
    }

    private void refreshHud(boolean withPulse) {
        scoreValue.setText(numbers.format(game.score()));
        long best = Math.max(stats.bestScore(game.size()), game.score());
        bestValue.setText(numbers.format(best));
        int undos = game.historySize();
        undoButton.setText(undos > 0 ? getString(R.string.undo_count, undos) : getString(R.string.undo));
        undoButton.setEnabled(undos > 0);
        undoButton.setAlpha(undos > 0 ? 1f : 0.45f);
        subtitle.setText(getString(R.string.subtitle, numbers.format(game.target())));
        if (withPulse) {
            pulse(scoreChip);
        }
    }

    private void pulse(View view) {
        view.animate().cancel();
        view.setScaleX(1f);
        view.setScaleY(1f);
        view.animate().scaleX(1.06f).scaleY(1.06f).setDuration(70L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        view.animate().scaleX(1f).scaleY(1f).setDuration(110L).start();
                    }
                })
                .start();
    }

    private void undo() {
        if (!game.canUndo()) {
            return;
        }
        board.finishAnimationNow();
        if (!game.undo()) {
            return;
        }
        stats.undo();
        board.setBoard(game.cellsCopy());
        board.setContentDescription(describeBoard());
        hideOverlay();
        refreshHud(false);
        store.saveGame(game);
        store.saveStats(stats);
    }

    private void requestNewGame() {
        if (game.historySize() > 0 && !game.isOver() && !overlayVisible) {
            Dialogs.confirm(this, palette, getString(R.string.new_game),
                    getString(R.string.new_game_confirm), getString(R.string.confirm),
                    new Runnable() {
                        @Override
                        public void run() {
                            startNewGame();
                        }
                    });
        } else {
            startNewGame();
        }
    }

    private void startNewGame() {
        board.finishAnimationNow();
        int size = game.size();
        game = new Game(size);
        stats.gameStarted();
        board.setBoardAnimated(game.cellsCopy());
        board.setContentDescription(describeBoard());
        hideOverlay();
        refreshHud(false);
        store.saveGame(game);
        store.saveStats(stats);
    }

    // ------------------------------------------------------------------ overlay

    private void showOverlay(boolean win) {
        if (overlayVisible && overlayWin == win) {
            return;
        }
        overlayVisible = true;
        overlayWin = win;
        configureOverlay(win);
        overlay.setVisibility(View.VISIBLE);
        overlay.setAlpha(0f);
        overlayCard.setScaleX(0.92f);
        overlayCard.setScaleY(0.92f);
        overlay.animate().alpha(1f).setDuration(150L).start();
        overlayCard.animate().scaleX(1f).scaleY(1f).setDuration(220L)
                .setInterpolator(new DecelerateInterpolator()).start();
        board.setEnabled(false);
    }

    private void configureOverlay(boolean win) {
        overlay.setBackgroundColor(palette.scrim);
        overlayCard.setBackground(Ui.rounded(palette.cardBg, Ui.dp(this, 22f)));
        overlayTitle.setTextColor(palette.text);
        overlayMessage.setTextColor(palette.textDim);
        overlayScore.setTextColor(palette.text);
        overlayCaption.setTextColor(palette.textDim);
        styleButton(overlayPrimary, true);
        styleButton(overlaySecondary, false);
        overlayScore.setText(numbers.format(game.score()));

        if (win) {
            overlayTitle.setText(R.string.win_title);
            overlayMessage.setText(getString(R.string.win_message, numbers.format(game.target())));
            overlayPrimary.setText(R.string.continue_playing);
            overlaySecondary.setText(R.string.restart);
            overlaySecondary.setVisibility(View.VISIBLE);
            overlayPrimary.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    continueAfterWin();
                }
            });
            overlaySecondary.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    hideOverlay();
                    startNewGame();
                }
            });
        } else {
            overlayTitle.setText(R.string.game_over);
            overlayMessage.setText(R.string.game_over_message);
            overlayPrimary.setText(R.string.restart);
            overlaySecondary.setText(R.string.undo_one);
            overlaySecondary.setVisibility(game.canUndo() ? View.VISIBLE : View.GONE);
            overlayPrimary.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    hideOverlay();
                    startNewGame();
                }
            });
            overlaySecondary.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    undo();
                }
            });
        }
    }

    private void hideOverlay() {
        if (!overlayVisible) {
            return;
        }
        overlayVisible = false;
        overlay.animate().alpha(0f).setDuration(120L).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (!overlayVisible) {
                    overlay.setVisibility(View.GONE);
                }
            }
        }).start();
        board.setEnabled(true);
    }

    private void continueAfterWin() {
        game.continueAfterWin();
        store.saveGame(game);
        hideOverlay();
        refreshHud(false);
        if (game.isOver()) {
            showOverlay(false);
        }
    }

    // ---------------------------------------------------------------- settings

    private void showSettings() {
        if (board.isAnimating()) {
            board.finishAnimationNow();
        }
        Dialogs.settings(this, palette, store, stats, new Dialogs.SettingsCallback() {
            @Override
            public void onBoardSize(int size) {
                switchBoardSize(size);
            }

            @Override
            public void onTheme(int theme) {
                store.setTheme(theme);
                recreate();
            }

            @Override
            public void onHaptics(boolean enabled) {
                // Saved by the sheet already; nothing else to do.
            }

            @Override
            public void onClearRecords() {
                clearRecords();
            }
        });
    }

    private void switchBoardSize(int size) {
        if (size == game.size()) {
            return;
        }
        store.saveGame(game);
        store.saveStats(stats);
        store.flush();
        store.setBoardSize(size);
        restoredSize = size;

        Game loaded = store.loadGame(size);
        if (loaded != null) {
            game = loaded;
            board.setBoardSize(size);
            board.setBoard(game.cellsCopy());
        } else {
            game = new Game(size);
            stats.gameStarted();
            board.setBoardSize(size);
            board.setBoardAnimated(game.cellsCopy());
            store.saveStats(stats);
        }
        hideOverlay();
        board.setContentDescription(describeBoard());
        refreshHud(false);
        store.saveGame(game);
    }

    private void clearRecords() {
        store.clearAll();
        stats = new Stats();
        int size = game.size();
        game = new Game(size);
        board.setBoardAnimated(game.cellsCopy());
        hideOverlay();
        refreshHud(false);
        board.setContentDescription(describeBoard());
        store.saveStats(stats);
        store.saveGame(game);
    }

    // -------------------------------------------------------------- lifecycle

    @Override
    protected void onResume() {
        super.onResume();
        resumedAt = SystemClock.elapsedRealtime();
    }

    @Override
    protected void onPause() {
        long now = SystemClock.elapsedRealtime();
        if (resumedAt > 0L) {
            stats.addPlayTime(now - resumedAt);
        }
        resumedAt = 0L;
        store.saveGame(game);
        store.saveStats(stats);
        store.flush();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (overlayVisible) {
            // Back on the win panel means "keep playing", otherwise it would
            // reappear after the very next move.
            if (overlayWin) {
                continueAfterWin();
            } else {
                hideOverlay();
            }
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (store.theme() == Store.THEME_SYSTEM) {
            boolean dark = store.isDark();
            if (dark != palette.dark) {
                recreate();
                return;
            }
        }
        applyBarIcons();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        int direction = -1;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_A:
                direction = Game.LEFT;
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_D:
                direction = Game.RIGHT;
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_W:
                direction = Game.UP;
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_S:
                direction = Game.DOWN;
                break;
            default:
                break;
        }
        if (direction >= 0) {
            onSwipe(direction);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ----------------------------------------------------------------- helpers

    private CharSequence describeBoard() {
        return getString(R.string.board_description, game.size(), game.size(),
                numbers.format(game.score()), numbers.format(stats.bestScore(game.size())));
    }

    @SuppressWarnings("deprecation")
    private void haptic() {
        if (!store.haptics()) {
            return;
        }
        try {
            Vibrator vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                vibrateModern(vibrator);
            } else {
                vibrator.vibrate(9L);
            }
        } catch (Throwable ignored) {
            // Haptics are best effort.
        }
    }

    @TargetApi(26)
    private void vibrateModern(Vibrator vibrator) {
        vibrator.vibrate(VibrationEffect.createOneShot(9L, VibrationEffect.DEFAULT_AMPLITUDE));
    }
}
