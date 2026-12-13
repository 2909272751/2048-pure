package com.pure2048.game;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import com.pure2048.games.ddz.DdzGame;
import com.pure2048.games.ddz.DdzBrain;
import com.pure2048.games.ddz.DdzSimpleAI;
import com.pure2048.games.ddz.SellType;

import java.util.List;

/**
 * Doudizhu screen: human at seat 0 versus two AI seats.
 *
 * <p>Flow mirrors the official client: 叫地主 → 抢地主 → 加倍 → 出牌, with the
 * two action buttons changing meaning per stage. The player always opens the
 * bidding so a round can never stall.
 */
public final class DdzActivity extends ThemedActivity implements DdzTableView.Listener {

    private static final int PLAYER_SEAT = 0;
    /**
     * Think time: fast enough that a round does not drag (a 20-play round would
     * otherwise spend half a minute just waiting), slow enough to read as a
     * person deciding. Passes come quicker than plays, the way people act.
     */
    private static final long AI_THINK_MIN_MS = 420L;
    private static final long AI_THINK_MAX_MS = 980L;
    private static final long AI_PASS_MIN_MS = 260L;
    private static final long AI_PASS_MAX_MS = 620L;
    /** How long the player has to act before the game passes for them. */
    private static final long TURN_MS = 15000L;
    /** All three declined: redeal instead of forcing a silent landlord. */
    private static final long REDEAL_DELAY_MS = 1400L;

    private DdzGame game;
    private DdzTableView table;
    private TextView primary;
    private TextView secondary;
    private TextView hintButton;
    private TextView modeChip;
    private TextView rulesChip;
    private TextView retryChip;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private DdzSimpleAI simpleAI;

    private DdzResultView resultPanel;
    private boolean finished;
    private boolean busy;
    /** True while the screen is in the background; blocks AI scheduling. */
    private boolean paused;
    private long turnDeadline;

    private final Runnable turnTick = new Runnable() {
        @Override
        public void run() {
            if (paused) {
                return;
            }
            if (game == null || game.isOver()
                    || game.phase() != DdzGame.Phase.PLAYING
                    || game.currentPosition() != PLAYER_SEAT) {
                table.setTurnDeadline(0L);
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (now >= turnDeadline) {
                table.clearSelection();
                if (game.lastPlay() == null) {
                    // Leading: passing is illegal, so the game plays the smallest
                    // legal move for the player instead of stalling the table.
                    autoPlay();
                } else if (game.pass(PLAYER_SEAT)) {
                    if (soundOn()) {
                        sfx.playPass();
                    }
                    table.clearSelection();
                    table.flashPass(PLAYER_SEAT);
                    table.setGame(game, PLAYER_SEAT);
                    afterPass();
                }
                return;
            }
            table.setTurnDeadline(turnDeadline);
            handler.postDelayed(this, 400L);
        }
    };

    @Override
    protected int layoutId() {
        return R.layout.activity_ddz;
    }

    @Override
    protected void onReady() {
        // The felt is dark whatever the app theme is, so the root uses the
        // table colour instead of the shared palette background.
        View root = findViewById(R.id.root);
        if (root != null) {
            root.setBackgroundColor(DdzArt.FELT_DEEP);
        }
        ((TextView) findViewById(R.id.title)).setTextColor(DdzArt.CREAM);
        ((TextView) findViewById(R.id.back)).setTextColor(DdzArt.CREAM);
        modeChip = findViewById(R.id.mode);
        styleChip(modeChip);
        rulesChip = findViewById(R.id.rules);
        styleChip(rulesChip);
        retryChip = findViewById(R.id.retry);
        styleChip(retryChip);
        styleChip((TextView) findViewById(R.id.settings_chip));
        table = findViewById(R.id.table);
        table.setPalette(palette);
        table.setListener(this);
        table.setActionInsets(118f, 104f);

        resultPanel = findViewById(R.id.result_panel);
        resultPanel.setPalette(palette);
        resultPanel.setListener(new DdzResultView.Listener() {
            @Override
            public void onPlayAgain() {
                resultPanel.hide();
                startRound();
            }

            @Override
            public void onQuit() {
                finish();
            }
        });
        resultPanel.setBackground(null);

        primary = findViewById(R.id.primary);
        secondary = findViewById(R.id.secondary);
        hintButton = findViewById(R.id.hint);
        styleAction(primary, true);
        styleAction(secondary, false);
        styleAction(hintButton, false);

        findViewById(R.id.back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Same path as the system back key, including the mid-round
                // confirmation.
                onBackPressed();
            }
        });
        primary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onPrimary();
            }
        });
        secondary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onSecondary();
            }
        });
        // Long press on PLAY auto-picks a legal play, so one thumb can drive the
        // whole round. In bidding it auto-calls.
        primary.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (game == null) {
                    return false;
                }
                if (game.phase() == DdzGame.Phase.PLAYING
                        && game.currentPosition() == PLAYER_SEAT) {
                    int[] pick = simpleAI.chooseMove(game, PLAYER_SEAT);
                    if (pick.length > 0) {
                        table.selectCardsWithGlow(pick);
                        ToastHelper.show(DdzActivity.this,
                                getString(R.string.ddz_longpress_title),
                                getString(R.string.ddz_longpress_body));
                        Haptics.fire(DdzActivity.this, store, Haptics.LIGHT);
                    }
                    return true;
                }
                if (game.phase() == DdzGame.Phase.BIDDING
                        || game.phase() == DdzGame.Phase.GRABBING
                        || game.phase() == DdzGame.Phase.DOUBLING) {
                    onPrimary();
                    return true;
                }
                return false;
            }
        });
        hintButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onHint();
            }
        });
        retryChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // A round in progress is worth a confirmation; a finished or
                // untouched table just restarts.
                boolean inPlay = game != null && !game.isOver()
                        && game.phase() != DdzGame.Phase.BIDDING;
                if (!inPlay) {
                    startRound();
                    return;
                }
                Dialogs.confirm(DdzActivity.this, palette,
                        getString(R.string.ddz_retry_title),
                        getString(R.string.ddz_retry_body),
                        getString(R.string.ddz_retry_ok),
                        new Runnable() {
                            @Override
                            public void run() {
                                startRound();
                            }
                        });
            }
        });
        modeChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int next = (store.ddzDifficulty() + 1) % 4;
                store.setDdzDifficulty(next);
                applyAiLevel();
                updateModeLabel();
                ToastHelper.show(DdzActivity.this, getString(R.string.ddz_switch_mode,
                        difficultyLabel(next)), difficultyHint(next));
            }
        });
        rulesChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showRules();
            }
        });
        findViewById(R.id.settings_chip).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings();
            }
        });

        simpleAI = new DdzSimpleAI();
        applyAiLevel();
        updateModeLabel();
        startRound();
    }

    private boolean soundOn() {
        return store.sound() && store.ddzSound();
    }

    /**
     * The first AI decision of a round is the expensive one: the hand-plan
     * cache is cold. Warming it on a background thread during the deal and
     * bidding keeps the table responsive on slower phones.
     */
    private void warmUpAi() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    for (int seat = 0; seat < 3; seat++) {
                        DdzBrain.analyze(game.hand(seat));
                    }
                } catch (Throwable ignored) {
                    // A warm-up must never break the round.
                }
            }
        }, "ddz-ai-warmup").start();
    }

    // ------------------------------------------------------------- round flow

    private void startRound() {
        finished = false;
        busy = false;
        handler.removeCallbacksAndMessages(null);
        game = new DdzGame();
        game.setShuffleMode(store.ddzShuffle());
        // Like the official client, who opens the bidding rotates between
        // seats; always opening would quietly favour the human.
        int opener = (int) (System.nanoTime() % 3 + 3) % 3;
        game.setBidStart(opener);
        table.setGame(game, PLAYER_SEAT);
        table.setAutoSort(store.ddzAutoSort());
        table.setCounterEnabled(store.ddzCounter());
        table.setNetValue(store.ddzNet());
        table.clearSpringBanner();
        table.setStatusLine(null);
        resultPanel.hide();
        stopTurnTimer();
        table.startDealAnimation();
        updateButtons();
        warmUpAi();
    }

    private String difficultyLabel(int difficulty) {
        switch (difficulty) {
            case DdzSimpleAI.LEVEL_EASY: return getString(R.string.ddz_chip_easy);
            case DdzSimpleAI.LEVEL_HARD: return getString(R.string.ddz_chip_hard);
            case DdzSimpleAI.LEVEL_MASTER: return getString(R.string.ddz_chip_master);
            default: return getString(R.string.ddz_chip_normal);
        }
    }

    /** One line describing how the level plays, shown when switching. */
    private String difficultyHint(int difficulty) {
        switch (difficulty) {
            case DdzSimpleAI.LEVEL_EASY: return getString(R.string.ddz_hint_easy);
            case DdzSimpleAI.LEVEL_HARD: return getString(R.string.ddz_hint_hard);
            case DdzSimpleAI.LEVEL_MASTER: return getString(R.string.ddz_hint_master);
            default: return getString(R.string.ddz_hint_normal);
        }
    }

    private void updateModeLabel() {
        // The chip names the level and shows its rank, e.g. 大师 Lv.4.
        int difficulty = store.ddzDifficulty();
        modeChip.setText(getString(R.string.ddz_chip_level,
                difficultyLabel(difficulty), difficulty + 1));
    }

    private void styleChip(TextView view) {
        if (view == null) {
            return;
        }
        view.setTextColor(DdzArt.CREAM);
        view.setBackground(Ui.ripple(0x1FF7EBD2, Ui.dp(this, 12f), 0x33FFFFFF,
                0x40EFC96E, Ui.dp(this, 1f)));
    }

    /** Gold primary and outlined secondary, matching the felt table. */
    private void styleAction(TextView view, boolean primary) {
        if (view == null) {
            return;
        }
        if (primary) {
            view.setBackground(Ui.ripple(0xFFE9BE55, Ui.dp(this, 24f),
                    0x55FFFFFF, 0xFFB98A2E, Ui.dp(this, 1.4f)));
            view.setTextColor(0xFF3A2410);
            view.setTypeface(Ui.black());
        } else {
            view.setBackground(Ui.ripple(0x2AF7EBD2, Ui.dp(this, 20f),
                    0x33FFFFFF, 0x80EFC96E, Ui.dp(this, 1f)));
            view.setTextColor(DdzArt.CREAM);
            view.setTypeface(Ui.medium());
        }
    }

    private void updateButtons() {
        if (game == null) {
            return;
        }
        DdzGame.Phase phase = game.phase();
        boolean bidding = phase == DdzGame.Phase.BIDDING
                || phase == DdzGame.Phase.GRABBING
                || phase == DdzGame.Phase.DOUBLING;
        boolean myTurn = phase == DdzGame.Phase.PLAYING
                && game.currentPosition() == PLAYER_SEAT && !game.isOver();
        if (phase == DdzGame.Phase.BIDDING) {
            primary.setText(getString(R.string.ddz_call_landlord));
            secondary.setText(getString(R.string.ddz_not_call));
        } else if (phase == DdzGame.Phase.GRABBING) {
            primary.setText(getString(R.string.ddz_grab));
            secondary.setText(getString(R.string.ddz_no_grab));
        } else if (phase == DdzGame.Phase.DOUBLING) {
            primary.setText(getString(R.string.ddz_double));
            secondary.setText(getString(R.string.ddz_no_double));
        } else {
            primary.setText(getString(R.string.ddz_play));
            secondary.setText(getString(R.string.ddz_pass_turn));
        }
        boolean enabled = bidding || myTurn;
        primary.setEnabled(enabled && !busy);
        secondary.setEnabled(enabled && !busy);
        primary.setAlpha(enabled && !busy ? 1f : 0.45f);
        secondary.setAlpha(enabled && !busy ? 1f : 0.45f);
        // While leading, passing is not allowed at all.
        if (phase == DdzGame.Phase.PLAYING && game.lastPlay() == null && myTurn) {
            secondary.setAlpha(0.3f);
            secondary.setEnabled(false);
        }
        boolean canHint = myTurn || phase == DdzGame.Phase.BIDDING
                || phase == DdzGame.Phase.GRABBING || phase == DdzGame.Phase.DOUBLING;
        hintButton.setEnabled(canHint);
        hintButton.setAlpha(canHint ? 1f : 0.35f);
        updatePrimaryLegality();
        updateStatus();
    }

    /** The play button dims until the picked cards form a legal reply. */
    private void updatePrimaryLegality() {
        if (game == null || game.phase() != DdzGame.Phase.PLAYING
                || game.currentPosition() != PLAYER_SEAT || game.isOver()) {
            primary.setAlpha(primary.isEnabled() ? 1f : 0.45f);
            return;
        }
        int[] cards = table.selection();
        if (cards.length == 0) {
            primary.setAlpha(primary.isEnabled() ? 1f : 0.45f);
            if (game.lastPlay() != null) {
                table.setStatusLine(getString(R.string.ddz_tip_pick));
            } else {
                table.setStatusLine(getString(R.string.ddz_tip_lead));
            }
            return;
        }
        SellType type = DdzGame.comboType(cards);
        boolean legal = type != SellType.ILLEGAL && game.canBeatTable(PLAYER_SEAT, cards);
        // Selecting something illegal dims PLAY, so the mistake reads before a tap.
        primary.setAlpha(legal ? 1f : 0.55f);
        if (legal) {
            table.setStatusLine(getString(R.string.ddz_combo_ready,
                    table.comboLabel(cards), cards.length));
        } else if (type == SellType.ILLEGAL) {
            table.setStatusLine(getString(R.string.ddz_combo_none));
        } else {
            table.setStatusLine(getString(R.string.ddz_combo_too_small));
        }
    }

    private void updateStatus() {
        if (game == null) {
            return;
        }
        DdzGame.Phase phase = game.phase();
        if (phase == DdzGame.Phase.PLAYING && game.currentPosition() == PLAYER_SEAT) {
            table.setStatusLine(null);
            return;
        }
        if (phase == DdzGame.Phase.BIDDING) {
            int bidder = game.bidPosition();
            table.setStatusLine(bidder == PLAYER_SEAT
                    ? getString(R.string.ddz_status_you_bid)
                    : getString(R.string.ddz_status_bidding, seatLabel(bidder)));
        } else if (phase == DdzGame.Phase.GRABBING) {
            table.setStatusLine(getString(R.string.ddz_status_grabbing));
        } else if (phase == DdzGame.Phase.DOUBLING) {
            table.setStatusLine(getString(R.string.ddz_status_doubling));
        } else if (phase == DdzGame.Phase.PLAYING) {
            int actor = game.currentPosition();
            table.setStatusLine(getString(R.string.ddz_status_thinking, seatLabel(actor)));
        } else {
            table.setStatusLine(null);
        }
    }

    private String seatLabel(int seat) {
        if (seat == PLAYER_SEAT) {
            return getString(R.string.ddz_you);
        }
        return seat == DdzGame.nextSeat(PLAYER_SEAT)
                ? getString(R.string.ddz_seat_next)
                : getString(R.string.ddz_seat_prev);
    }

    private void onPrimary() {
        if (game == null || busy) {
            return;
        }
        switch (game.phase()) {
            case BIDDING:
                stopTurnTimer();
                game.bid(PLAYER_SEAT, true);
                if (soundOn()) {
                    sfx.playBid();
                }
                table.showBubble(PLAYER_SEAT, getString(R.string.ddz_bubble_call));
                advanceBidding();
                return;
            case GRABBING:
                stopTurnTimer();
                game.grab(PLAYER_SEAT, true);
                if (soundOn()) {
                    sfx.playGrab();
                }
                table.showBubble(PLAYER_SEAT, getString(R.string.ddz_bubble_grab));
                advanceBidding();
                return;
            case DOUBLING:
                stopTurnTimer();
                game.doubleStake(PLAYER_SEAT, true);
                if (soundOn()) {
                    sfx.playDouble();
                }
                table.showBubble(PLAYER_SEAT, getString(R.string.ddz_bubble_double));
                advanceBidding();
                return;
            default:
                break;
        }
        if (game.currentPosition() != PLAYER_SEAT || game.isOver()) {
            return;
        }
        int[] cards = table.selection();
        if (cards.length == 0) {
            // A tap with nothing picked reads as "出最小的牌" in the official
            // client: take the cheapest legal play rather than letting the AI
            // decide (which might prefer to pass and leave the turn hanging).
            cards = lowestLegalPlay();
            if (cards.length == 0) {
                return;
            }
        }
        if (!game.play(PLAYER_SEAT, cards)) {
            if (soundOn()) {
                sfx.playLose();
            }
            Haptics.fire(this, store, Haptics.HEAVY);
            ToastHelper.show(this, getString(R.string.ddz_illegal_title),
                    getString(R.string.ddz_illegal_body));
            table.clearSelection();
            return;
        }
        stopTurnTimer();
        table.clearSelection();
        table.setTurnDeadline(0L);
        if (game.cardsLeft(PLAYER_SEAT) <= 2 && cards.length > 0) {
            // Your own hand is nearly out: shout it, like every real client.
            table.showReadyBanner();
        }
        afterPlayerPlayed(cards);
    }

    private void afterPlayerPlayed(int[] cards) {
        table.setGame(game, PLAYER_SEAT);
        if (game.isOver()) {
            showResult();
            return;
        }
        Haptics.fire(this, store, Haptics.LIGHT);
        playSoundForLastPlay();
        updateButtons();
        if (game.currentPosition() != PLAYER_SEAT) {
            scheduleAiTurn();
        } else {
            startTurnTimer();
        }
    }

    private void onSecondary() {
        if (game == null || busy) {
            return;
        }
        switch (game.phase()) {
            case BIDDING:
                stopTurnTimer();
                // The player declines; the AIs then decide for themselves.
                game.bid(PLAYER_SEAT, false);
                if (soundOn()) {
                    sfx.playPass();
                }
                table.showBubble(PLAYER_SEAT, getString(R.string.ddz_bubble_pass));
                if (game.phase() == DdzGame.Phase.BIDDING) {
                    // Hand the turn visibly to the next seat before the AI thinks.
                    table.setGame(game, PLAYER_SEAT);
                    table.setStatusLine(getString(R.string.ddz_status_bidding,
                            seatLabel(game.bidPosition())));
                }
                advanceBidding();
                return;
            case GRABBING:
                stopTurnTimer();
                game.grab(PLAYER_SEAT, false);
                if (soundOn()) {
                    sfx.playPass();
                }
                table.showBubble(PLAYER_SEAT, getString(R.string.ddz_bubble_no_grab));
                advanceBidding();
                return;
            case DOUBLING:
                stopTurnTimer();
                game.doubleStake(PLAYER_SEAT, false);
                if (soundOn()) {
                    sfx.playPass();
                }
                table.showBubble(PLAYER_SEAT, getString(R.string.ddz_bubble_no_double));
                advanceBidding();
                return;
            default:
                break;
        }
        if (game.currentPosition() != PLAYER_SEAT || game.isOver()) {
            return;
        }
        if (game.lastPlay() == null) {
            // Cannot pass while leading.
            return;
        }
        if (game.pass(PLAYER_SEAT)) {
            stopTurnTimer();
            if (soundOn()) {
                sfx.playPass();
            }
            table.clearSelection();
            table.flashPass(PLAYER_SEAT);
            table.showBubble(PLAYER_SEAT, getString(R.string.ddz_bubble_pass));
            table.setGame(game, PLAYER_SEAT);
            afterPass();
        }
    }

    private void afterPass() {
        updateButtons();
        if (game.isOver()) {
            showResult();
            return;
        }
        if (game.currentPosition() != PLAYER_SEAT) {
            scheduleAiTurn();
        } else {
            startTurnTimer();
        }
    }

    /** Hint: cycles through legal replies, selecting one each tap. */
    private void onHint() {
        if (game == null) {
            return;
        }
        if (game.phase() != DdzGame.Phase.PLAYING
                || game.currentPosition() != PLAYER_SEAT || game.isOver()) {
            ToastHelper.show(this, getString(R.string.ddz_hint_title),
                    getString(R.string.ddz_hint_bidding));
            return;
        }
        List<int[]> options = game.legalActions(PLAYER_SEAT);
        List<int[]> plays = new java.util.ArrayList<int[]>();
        for (int[] action : options) {
            if (action.length > 0) {
                plays.add(action);
            }
        }
        if (plays.isEmpty()) {
            if (game.lastPlay() != null) {
                ToastHelper.show(this, getString(R.string.ddz_hint_title),
                        getString(R.string.ddz_hint_pass));
            } else {
                ToastHelper.show(this, getString(R.string.ddz_hint_title),
                        getString(R.string.ddz_hint_none));
            }
            return;
        }
        // The first tap asks master-strength AI for its best line; further taps
        // walk through the remaining legal plays so the player can compare.
        int[] current = table.selection();
        if (current.length > 0) {
            int next = 0;
            for (int i = 0; i < plays.size(); i++) {
                if (java.util.Arrays.equals(plays.get(i), current)) {
                    next = (i + 1) % plays.size();
                    break;
                }
            }
            table.selectCardsWithGlow(plays.get(next));
            Haptics.fire(this, store, Haptics.LIGHT);
            if (soundOn()) {
                sfx.playMove();
            }
            return;
        }

        int[] advice = simpleAI.advise(game, PLAYER_SEAT);
        if (advice == null || advice.length == 0) {
            // Nothing beats the table: the honest advice is to pass.
            ToastHelper.show(this, getString(R.string.ddz_hint_title),
                    getString(R.string.ddz_hint_pass));
            return;
        }
        table.selectCardsWithGlow(advice);
        Haptics.fire(this, store, Haptics.LIGHT);
        if (soundOn()) {
            sfx.playMove();
        }
        // Say why this play: its type, and whether it cannot be beaten.
        String why = table.comboLabel(advice);
        int[] unseen = game.remainingByRank(PLAYER_SEAT);
        if (advice.length == 1 && DdzBrain.singleUnbeatable(
                DdzGame.rankIndex(advice[0]), unseen)) {
            why = getString(R.string.ddz_hint_safe, why);
        }
        ToastHelper.show(this, getString(R.string.ddz_hint_title), why);
    }

    /**
     * Runs the bidding stages forward: AIs decide after a short pause, and the
     * flow stops as soon as it is the human's turn or play begins.
     */
    private void advanceBidding() {
        if (game == null || paused) {
            return;
        }
        table.setGame(game, PLAYER_SEAT);
        if (game.wasForcedLandlord() && game.phase() == DdzGame.Phase.PLAYING) {
            // Nobody called: the official client redeals rather than forcing.
            table.setStatusLine(getString(R.string.ddz_all_passed));
            updateButtons();
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (game != null && game.phase() == DdzGame.Phase.PLAYING) {
                        startRound();
                    }
                }
            }, REDEAL_DELAY_MS);
            return;
        }
        updateButtons();
        if (game.phase() == DdzGame.Phase.PLAYING) {
            if (game.currentPosition() != PLAYER_SEAT && !game.isOver()) {
                scheduleAiTurn();
            } else {
                startTurnTimer();
            }
            return;
        }
        int seat = biddingActor();
        if (seat < 0 || seat == PLAYER_SEAT) {
            updateButtons();
            return;
        }
        busy = true;
        updateButtons();
        long think = thinkTime();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                busy = false;
                biddingAiStep(seat);
            }
        }, think);
    }

    /** Think time doubles with every stake stage, like waiting on a real player. */
    private long thinkTime() {
        float unit = simpleAI.nextUnit();
        long base = AI_THINK_MIN_MS
                + (long) ((AI_THINK_MAX_MS - AI_THINK_MIN_MS) * unit);
        return base;
    }

    /** True when the seat's only legal action is to pass. */
    private boolean onlyPassAvailable(int seat) {
        if (game == null) {
            return false;
        }
        List<int[]> legal = game.legalActions(seat);
        for (int[] action : legal) {
            if (action.length > 0) {
                return false;
            }
        }
        return !legal.isEmpty();
    }

    /** A pass is a quicker decision than picking a card to play. */
    private long passThinkTime() {
        float unit = simpleAI.nextUnit();
        return AI_PASS_MIN_MS
                + (long) ((AI_PASS_MAX_MS - AI_PASS_MIN_MS) * unit);
    }

    /** Seat that has to act in the current bidding stage, or -1. */
    private int biddingActor() {
        if (game.phase() == DdzGame.Phase.BIDDING) {
            return game.bidPosition();
        }
        if (game.phase() == DdzGame.Phase.GRABBING) {
            return game.grabPosition();
        }
        if (game.phase() == DdzGame.Phase.DOUBLING) {
            return game.doublePosition();
        }
        return -1;
    }

    private void biddingAiStep(int seat) {
        if (game.phase() == DdzGame.Phase.BIDDING && game.bidPosition() == seat) {
            boolean call = wantsCall(seat);
            game.bid(seat, call);
            if (soundOn()) {
                if (call) {
                    sfx.playBid();
                } else {
                    sfx.playPass();
                }
            }
            table.showBubble(seat, getString(call
                    ? R.string.ddz_bubble_call : R.string.ddz_bubble_pass));
        } else if (game.phase() == DdzGame.Phase.GRABBING && game.grabPosition() == seat) {
            boolean want = wantsStake(seat);
            game.grab(seat, want);
            if (soundOn()) {
                if (want) {
                    sfx.playGrab();
                } else {
                    sfx.playPass();
                }
            }
            table.showBubble(seat, getString(want
                    ? R.string.ddz_bubble_grab : R.string.ddz_bubble_no_grab));
        } else if (game.phase() == DdzGame.Phase.DOUBLING && game.doublePosition() == seat) {
            boolean want = wantsStake(seat);
            game.doubleStake(seat, want);
            if (soundOn()) {
                if (want) {
                    sfx.playDouble();
                } else {
                    sfx.playPass();
                }
            }
            table.showBubble(seat, getString(want
                    ? R.string.ddz_bubble_double : R.string.ddz_bubble_no_double));
        } else {
            table.setGame(game, PLAYER_SEAT);
            updateButtons();
            return;
        }
        advanceBidding();
    }

    /** Grab/double: the AI weighs the whole hand, not just the big cards. */
    private boolean wantsStake(int seat) {
        return simpleAI.wantsLandlord(game, seat);
    }

    /** Calling the landlord, judged by hand shape and control cards. */
    private boolean wantsCall(int seat) {
        return simpleAI.wantsLandlord(game, seat);
    }

    /** The cheapest legal play; used when the player taps PLAY with nothing picked. */
    private int[] lowestLegalPlay() {
        List<int[]> legal = game.legalActions(PLAYER_SEAT);
        int[] move = null;
        int lowest = Integer.MAX_VALUE;
        for (int[] action : legal) {
            if (action.length == 0 || DdzGame.comboType(action) == SellType.ILLEGAL) {
                continue;
            }
            int top = DdzSimpleAI.highestRank(action);
            if (top < lowest) {
                lowest = top;
                move = action;
            }
        }
        return move == null ? new int[0] : move;
    }

    /** Plays the smallest legal move for the player, used when time runs out. */
    private void autoPlay() {
        if (game == null || game.phase() != DdzGame.Phase.PLAYING
                || game.currentPosition() != PLAYER_SEAT) {
            return;
        }
        int[] move = lowestLegalPlay();
        if (move.length == 0) {
            // Nothing playable at all: fall back to the hint engine so the hand
            // can never wedge the table.
            move = simpleAI.advise(game, PLAYER_SEAT);
        }
        if (move == null || move.length == 0 || !game.play(PLAYER_SEAT, move)) {
            return;
        }
        stopTurnTimer();
        table.clearSelection();
        table.setGame(game, PLAYER_SEAT);
        playSoundForLastPlay();
        afterPlayerPlayed(move);
    }

    private void startTurnTimer() {
        if (game == null || game.phase() != DdzGame.Phase.PLAYING
                || game.currentPosition() != PLAYER_SEAT || game.isOver()) {
            stopTurnTimer();
            return;
        }
        turnDeadline = SystemClock.uptimeMillis() + TURN_MS;
        handler.removeCallbacks(turnTick);
        handler.post(turnTick);
        updateStatus();
    }

    private void stopTurnTimer() {
        handler.removeCallbacks(turnTick);
        turnDeadline = 0L;
        if (table != null) {
            table.setTurnDeadline(0L);
        }
    }

    // ---------------------------------------------------------------- AI turns

    private void scheduleAiTurn() {
        if (busy || paused) {
            return;
        }
        busy = true;
        updateButtons();
        // A quick legal-action check decides whether this will be a pass, which
        // is a lighter look than running the full advice search.
        boolean willPass = game.lastPlay() != null
                && onlyPassAvailable(game.currentPosition());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (paused) {
                    busy = false;
                    return;
                }
                runAiTurn();
            }
        }, willPass ? passThinkTime() : thinkTime());
    }

    private void runAiTurn() {
        busy = false;
        if (game == null || game.isOver() || game.phase() != DdzGame.Phase.PLAYING) {
            updateButtons();
            return;
        }
        int seat = game.currentPosition();
        if (seat == PLAYER_SEAT) {
            updateButtons();
            startTurnTimer();
            return;
        }
        int[] move = chooseAiMove(seat);
        boolean ok;
        int before = game.cardsLeft(seat);
        if (move.length == 0) {
            ok = game.pass(seat);
            if (ok) {
                table.flashPass(seat);
                table.showBubble(seat, getString(R.string.ddz_bubble_pass));
                if (soundOn()) {
                    sfx.playPass();
                }
            }
        } else {
            ok = game.play(seat, move);
            if (!ok) {
                // Safety net: a rejected AI move falls back to passing.
                ok = game.lastPlay() != null && game.pass(seat);
            }
        }
        // An opponent down to one or two cards shouts 报单 on the table.
        if (ok && move.length > 0 && before > 2 && game.cardsLeft(seat) <= 2) {
            table.showReadyBanner();
            if (soundOn()) {
                sfx.playGrab();
            }
        }
        table.setGame(game, PLAYER_SEAT);
        if (game.isOver()) {
            if (ok) {
                playSoundForLastPlay();
            }
            showResult();
            return;
        }
        if (game.currentPosition() != PLAYER_SEAT) {
            updateButtons();
            scheduleAiTurn();
        } else {
            playSoundForLastPlay();
            updateButtons();
            startTurnTimer();
            // A fresh trick with a big lead is worth a word from the table.
            if (game.lastPlay() == null && move.length > 0) {
                table.setStatusLine(getString(R.string.ddz_new_trick,
                        seatLabel(seat)));
            }
        }
    }

    /** Picks the right sound for whatever was just played: bomb or ordinary move. */
    private void playSoundForLastPlay() {
        if (!soundOn()) {
            return;
        }
        int[] last = game.lastPlay();
        if (last != null && DdzGame.isBomb(last)) {
            sfx.playBoom();
            Haptics.fire(this, store, Haptics.HEAVY);
            table.showBombBanner();
        } else {
            sfx.playCard(last == null ? 1 : last.length);
        }
    }

    private int[] chooseAiMove(int seat) {
        return simpleAI.chooseMove(game, seat);
    }

    /** Both difficulties run the same human-style engine, at different levels. */
    private void applyAiLevel() {
        if (simpleAI != null) {
            simpleAI.setLevel(store.ddzDifficulty());
        }
    }

    // ------------------------------------------------------------ selection

    @Override
    public void onSelectionChanged() {
        if (game == null) {
            return;
        }
        updatePrimaryLegality();
    }

    @Override
    public void onCardTapped(int cardCount) {
        Haptics.fire(this, store, Haptics.LIGHT);
        if (soundOn() && cardCount > 0) {
            sfx.playMove();
        }
    }

    // ---------------------------------------------------------------- result

    private void showResult() {
        if (finished) {
            return;
        }
        finished = true;
        updateButtons();
        boolean win = game.landlordWon() == (game.landlordPosition() == PLAYER_SEAT);
        int delta = game.seatScores()[PLAYER_SEAT];
        Haptics.fire(this, store, Haptics.HEAVY);
        if (soundOn()) {
            if (win) {
                sfx.playWin();
            } else {
                sfx.playLose();
            }
        }
        if (delta != 0) {
            store.recordDdzResult(delta, win);
            table.setNetValue(store.ddzNet());
        }
        boolean spring = game.isSpring();
        boolean antiSpring = game.isAntiSpring();
        final boolean playerWin = win;
        if (spring || antiSpring) {
            // Let the banner land before the settlement panel covers the table.
            table.showSpringBanner(antiSpring);
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    presentResult(playerWin);
                }
            }, 1250L);
        } else {
            // Let the final play land and be read before the panel covers it:
            // the fly-in animation alone takes 280 ms.
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    presentResult(playerWin);
                }
            }, 900L);
        }
    }

    private void presentResult(boolean win) {
        if (isFinishing()) {
            return;
        }
        resultPanel.show(game, PLAYER_SEAT);
    }

    private void showRules() {
        Dialogs.ddzRules(this, palette);
    }

    /** Settings sheet: the toggles the official client hides behind its cog. */
    private void showSettings() {
        Dialogs.ddzSettings(this, store, new Dialogs.DdzSettingsCallback() {
            @Override
            public void onSound(boolean on) {
                if (on && soundOn()) {
                    sfx.playBid();
                }
            }

            @Override
            public void onCounter(boolean on) {
                table.setCounterEnabled(on);
            }

            @Override
            public void onSort(boolean on) {
                table.setAutoSort(on);
            }

            @Override
            public void onShuffle(boolean on) {
                if (game != null) {
                    game.setShuffleMode(on);
                }
            }
        });
    }


    /** The table is always dark felt, so system bar icons stay white. */
    @SuppressWarnings("deprecation")
    @Override
    protected void applyBarIcons() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onBackPressed() {
        // Leaving mid-round throws the hand away; ask first, the same way the
        // retry chip does.
        boolean inPlay = game != null && !game.isOver()
                && game.phase() != DdzGame.Phase.BIDDING;
        if (!inPlay) {
            finish();
            return;
        }
        Dialogs.confirm(this, palette,
                getString(R.string.ddz_quit_title),
                getString(R.string.ddz_quit_body),
                getString(R.string.ddz_quit_ok),
                new Runnable() {
                    @Override
                    public void run() {
                        finish();
                    }
                });
    }

    @Override
    protected void onPause() {
        // Leaving the screen pauses the table: the AI must not keep playing
        // behind the player's back while the app is in the background.
        paused = true;
        handler.removeCallbacksAndMessages(null);
        stopTurnTimer();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        paused = false;
        if (game == null) {
            return;
        }
        if (game.isOver()) {
            // The round ended while we were away (or inside the settle delay):
            // onPause cleared the pending panel, so bring it up now.
            if (finished && resultPanel.getVisibility() != View.VISIBLE) {
                presentResult(game.landlordWon()
                        == (game.landlordPosition() == PLAYER_SEAT));
            } else if (!finished) {
                showResult();
            }
            return;
        }
        // Re-arm whatever was waiting when the app went away.
        DdzGame.Phase phase = game.phase();
        if (phase == DdzGame.Phase.PLAYING) {
            if (game.currentPosition() == PLAYER_SEAT) {
                startTurnTimer();
            } else {
                busy = false;
                scheduleAiTurn();
            }
        } else if (phase != DdzGame.Phase.BIDDING || !busy) {
            busy = false;
            advanceBidding();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
