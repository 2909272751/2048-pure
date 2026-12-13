package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.ddz.DdzGame;
import com.pure2048.games.ddz.SellType;

import java.util.ArrayList;
import java.util.List;

/**
 * The Doudizhu table, laid out like a real three-player felt table:
 *
 * <ul>
 *   <li>green felt with a gold ring, your seat at the bottom;</li>
 *   <li>both opponents in the upper corners with portrait avatars, their
 *       remaining count and a red "报单" warning at two cards;</li>
 *   <li>the three bottom cards face up above the centre, flipping in during
 *       the deal;</li>
 *   <li>this trick's plays in the middle, each labelled with who played it;</li>
 *   <li>your hand on a wooden ledge; tap to pick, drag across to pick a run,
 *       double-tap to grab the whole rank.</li>
 * </ul>
 */
public final class DdzTableView extends View {

    interface Listener {
        /** Selection changed; the activity refreshes the play button. */
        void onSelectionChanged();

        /** Something was tapped; used for the tiny touch click. */
        void onCardTapped(int cardCount);
    }

    private static final float CARD_RATIO = 1.42f;
    private static final long FLY_MS = 280L;
    private static final long FLIP_MS = 520L;
    private static final long DEAL_MS = 820L;
    private static final long SORT_MS = 300L;
    private static final long BANNER_MS = 1500L;
    /** Spring and anti-spring hold a touch longer so the result panel has room. */
    private static final long SPRING_BANNER_MS = 1350L;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();
    private final RectF ringRect = new RectF();

    private DdzGame game;
    private Palette palette;
    private Listener listener;
    private int playerSeat;
    private boolean counterEnabled = true;
    private boolean autoSort = true;

    // ---- selection
    private final List<Integer> selected = new ArrayList<Integer>();
    private int[] handSnapshot = new int[0];
    private float[] cardLeft = new float[0];
    private float cardWidth;
    private float cardHeight;
    private float handTop;
    private float pitch;
    private int touchStartCard = -1;
    private int lastSwipeCard = -1;
    private boolean swipeAdd;
    private int lastTapCard = -1;
    private long lastTapAt;

    // ---- animation
    private boolean dealing;
    private long animStart;
    private int[] displayOrder = new int[0];
    private long bottomFlipAt = -1;
    private long playAnimAt;
    private int playFromSeat = -1;
    private int[] previousLastPlay;
    private long bombPulseAt = -1;
    private int banner;          // 0 none, 1 春天, 2 反春, 3 报单, 4 明牌
    private long bannerAt;
    private long turnDeadline;
    private long passFlashAt;
    private int passFlashSeat = -1;
    private boolean hintHighlight;
    private int[] hintedIndices = new int[0];
    private long hintAt;
    /** Last speech bubble: seat, text and when it appeared. */
    private int bubbleSeat = -1;
    private String bubbleText;
    private long bubbleAt;
    /** Space kept clear for the chrome: your badge on the left, buttons on the right. */
    private float handInsetLeft = 110f;
    private float handInsetRight = 270f;
    private String statusLine;
    /** Widest a played row may grow before its cards start to compress. */
    private float trickMaxWidth;

    // ---- cached shaders by size
    private Paint feltPaint;
    private float feltW;
    private float feltH;

    public DdzTableView(Context context) {
        this(context, null);
    }

    public DdzTableView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        text.setTextAlign(Paint.Align.CENTER);
    }

    /** Order-insensitive card comparison, since play lists are not normalised. */
    private static boolean sameCards(int[] a, int[] b) {
        if (a == null || b == null || a.length != b.length) {
            return false;
        }
        int[] x = a.clone();
        int[] y = b.clone();
        java.util.Arrays.sort(x);
        java.util.Arrays.sort(y);
        return java.util.Arrays.equals(x, y);
    }

    // ------------------------------------------------------------ wiring

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setGame(DdzGame game, int playerSeat) {
        this.game = game;
        this.playerSeat = playerSeat;
        int[] now = game.lastPlay();
        // Compare the cards, not just the count: two consecutive plays of the
        // same size (an 8 pair then a 9 pair) are still fresh plays and must
        // animate.
        if (now != null && (previousLastPlay == null
                || !sameCards(now, previousLastPlay))) {
            playAnimAt = SystemClock.uptimeMillis();
            playFromSeat = game.lastPlayPosition();
            if (DdzGame.isBomb(now)) {
                bombPulseAt = playAnimAt;
            }
        }
        previousLastPlay = now == null ? null : now.clone();
        if (game.phase() == DdzGame.Phase.DOUBLING && bottomFlipAt < 0) {
            bottomFlipAt = SystemClock.uptimeMillis();
        }
        selected.clear();
        handSnapshot = new int[0];
        displayOrder = new int[0];
        dealing = false;
        invalidate();
    }

    void setTurnDeadline(long deadline) {
        this.turnDeadline = deadline;
        invalidate();
    }

    void setCounterEnabled(boolean enabled) {
        this.counterEnabled = enabled;
        invalidate();
    }

    void setAutoSort(boolean sort) {
        this.autoSort = sort;
        handSnapshot = new int[0];
        invalidate();
    }

    /** Keeps the hand clear of the on-screen chrome, in dp. */
    void setActionInsets(float leftDp, float rightDp) {
        this.handInsetLeft = leftDp;
        this.handInsetRight = rightDp;
        invalidate();
    }

    /** Small status sentence above the hand, e.g. who is thinking. */
    void setStatusLine(String line) {
        this.statusLine = line;
        invalidate();
    }

    void startDealAnimation() {
        handSnapshot = new int[0];
        displayOrder = new int[0];
        selected.clear();
        bottomFlipAt = -1;
        playingClear();
        animStart = SystemClock.uptimeMillis();
        dealing = true;
        invalidate();
    }

    void clearSelection() {
        selected.clear();
        invalidate();
        if (listener != null) {
            listener.onSelectionChanged();
        }
    }

    /** The cards the player picked, or an empty array. */
    int[] selection() {
        int[] ids = new int[selected.size()];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = handSnapshot[selected.get(i)];
        }
        return ids;
    }

    /** Shows the spring / anti-spring banner; the result panel follows after it. */
    void showSpringBanner(boolean antiSpring) {
        banner = antiSpring ? 2 : 1;
        bannerAt = SystemClock.uptimeMillis();
        invalidate();
    }

    void showReadyBanner() {
        banner = 3;
        bannerAt = SystemClock.uptimeMillis();
        invalidate();
    }

    /** Big 炸弹 across the table whenever a bomb lands, like the real client. */
    void showBombBanner() {
        banner = 4;
        bannerAt = SystemClock.uptimeMillis();
        invalidate();
    }

    void clearSpringBanner() {
        banner = 0;
        invalidate();
    }

    /** Flashes "不出" by the given seat, used when a pass happens. */
    void flashPass(int seat) {
        passFlashAt = SystemClock.uptimeMillis();
        passFlashSeat = seat;
    }

    /**
     * Speech bubble beside a seat's avatar: 叫地主, 不叫, 抢地主, 加倍… the
     * little call-outs the official client shows every time someone acts.
     */
    void showBubble(int seat, String text) {
        bubbleSeat = seat;
        bubbleText = text;
        bubbleAt = SystemClock.uptimeMillis();
        invalidate();
    }


    /** Selects the hand cards matching the given ids, used by the hint button. */
    void selectCards(int[] cards) {
        selectCardsInternal(cards);
        hintHighlight = false;
        invalidate();
        if (listener != null) {
            listener.onSelectionChanged();
        }
    }

    /** Same as {@link #selectCards} but with the breathing gold outline. */
    void selectCardsWithGlow(int[] cards) {
        selectCardsInternal(cards);
        hintedIndices = new int[selected.size()];
        for (int i = 0; i < hintedIndices.length; i++) {
            hintedIndices[i] = selected.get(i);
        }
        hintHighlight = true;
        hintAt = SystemClock.uptimeMillis();
        invalidate();
        if (listener != null) {
            listener.onSelectionChanged();
        }
    }

    private void selectCardsInternal(int[] cards) {
        selected.clear();
        boolean[] used = new boolean[handSnapshot.length];
        for (int card : cards) {
            for (int i = 0; i < handSnapshot.length; i++) {
                if (!used[i] && handSnapshot[i] == card) {
                    used[i] = true;
                    selected.add(Integer.valueOf(i));
                    break;
                }
            }
        }
    }

    private boolean hinted(int index) {
        for (int hintedIndex : hintedIndices) {
            if (hintedIndex == index) {
                return true;
            }
        }
        return false;
    }


    private void playingClear() {
        selected.clear();
        if (listener != null) {
            listener.onSelectionChanged();
        }
    }

    private float dp(float v) {
        return Ui.dp(getContext(), v);
    }

    // -------------------------------------------------------------- drawing

    @Override
    protected void onDraw(Canvas canvas) {
        if (game == null || palette == null) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        drawFelt(canvas, w, h);
        drawTopBar(canvas, w);
        drawOpponent(canvas, opponentSeat(2), w * 0.15f, h * 0.235f, w);
        drawOpponent(canvas, opponentSeat(1), w * 0.85f, h * 0.235f, w);
        drawBottomCards(canvas, w);
        drawTrick(canvas, w, h);
        drawHandLedge(canvas, w, h);
        drawHand(canvas, w, h);
        drawBubble(canvas, w, h);
        drawBanner(canvas, w, h);
    }

    /** Felt, an inner gold ring and a soft vignette. */
    private void drawFelt(Canvas canvas, float w, float h) {
        if (feltPaint == null || Math.abs(feltW - w) > 1f || Math.abs(feltH - h) > 1f) {
            float half = Math.min(w, h);
            feltPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            feltPaint.setShader(new RadialGradient(w / 2f, h * 0.44f, half * 0.86f,
                    new int[]{DdzArt.FELT_LIGHT, DdzArt.FELT_MID, DdzArt.FELT_DEEP},
                    new float[]{0f, 0.56f, 1f}, Shader.TileMode.CLAMP));
            feltW = w;
            feltH = h;
        }
        canvas.drawRect(0, 0, w, h, feltPaint);

        // Inner trim: a double gold ring, the way tournament tables are marked.
        float inset = dp(13f);
        ringRect.set(inset, dp(7f), w - inset, h - dp(9f));
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1.6f));
        stroke.setColor(0x66EFC96E);
        canvas.drawRoundRect(ringRect, dp(22f), dp(22f), stroke);
        ringRect.inset(dp(5f), dp(5f));
        stroke.setStrokeWidth(dp(0.9f));
        stroke.setColor(0x2EEFC96E);
        canvas.drawRoundRect(ringRect, dp(18f), dp(18f), stroke);
        stroke.setStyle(Paint.Style.FILL);

        // A carved watermark in the middle, faint enough never to fight the
        // plays that land on top of it.
        text.setTypeface(Ui.black());
        text.setTextSize(dp(46f));
        text.setColor(0x0AFFFFFF);
        text.setLetterSpacing(0.16f);
        canvas.drawText(getResources().getString(R.string.ddz_watermark),
                w / 2f, h * 0.465f, text);
        text.setLetterSpacing(0f);
        text.setAlpha(255);
    }

    /** Top readouts: stake + net pill, the counter under the bottom cards. */
    private void drawTopBar(Canvas canvas, float w) {
        String stake = getResources().getString(R.string.ddz_stake_short,
                game.baseScore(), game.totalMultiplier(), game.bombCount())
                + "  ·  " + getResources().getString(R.string.ddz_net_short, formatNet());
        text.setTypeface(Ui.black());
        text.setTextSize(dp(14f));
        float pillW = text.measureText(stake) + dp(34f);
        float pillH = dp(26f);
        rect.set(w / 2f - pillW / 2f, dp(6f), w / 2f + pillW / 2f, dp(6f) + pillH);
        DdzArt.pill(canvas, fill, rect, 0x33000000, dp(13f));
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1f));
        stroke.setColor(0x66EFC96E);
        canvas.drawRoundRect(rect, dp(13f), dp(13f), stroke);
        stroke.setStyle(Paint.Style.FILL);
        text.setColor(DdzArt.GOLD);
        canvas.drawText(stake, w / 2f, dp(6f) + pillH * 0.68f, text);

        // Centred under the bottom cards, clear of both opponents' fans.
        drawCardCounter(canvas, w / 2f, dp(106f));
    }

    /** The activity feeds this so the stake pill can show the running book. */
    void setNetValue(int net) {
        this.netValue = net;
        invalidate();
    }

    private int netValue;

    private String formatNet() {
        return (netValue > 0 ? "+" : "") + netValue;
    }

    /** The three bottom cards, face down until the landlord is settled. */
    private void drawBottomCards(Canvas canvas, float w) {
        boolean revealed = game.phase() == DdzGame.Phase.DOUBLING
                || game.phase() == DdzGame.Phase.PLAYING
                || game.phase() == DdzGame.Phase.OVER;
        int[] bottom = game.bottomCards();
        float cw = dp(30f);
        float ch = cw * CARD_RATIO;
        float span = cw * 1.02f * 2 + cw;
        float x0 = w / 2f - span / 2f;
        float y0 = dp(42f);
        long elapsed = SystemClock.uptimeMillis() - bottomFlipAt;
        for (int i = 0; i < 3; i++) {
            float left = x0 + i * cw * 1.02f;
            long stagger = i * 110L;
            if (bottomFlipAt >= 0 && elapsed < FLIP_MS + stagger) {
                float t = Math.max(0f, Math.min(1f, (elapsed - stagger) / (float) FLIP_MS));
                float scaleX;
                boolean faceUp;
                if (t < 0.5f) {
                    scaleX = 1f - t * 2f;
                    faceUp = false;
                } else {
                    scaleX = (t - 0.5f) * 2f;
                    faceUp = true;
                }
                canvas.save();
                canvas.scale(Math.max(0.03f, scaleX), 1f, left + cw / 2f, y0 + ch / 2f);
                drawCard(canvas, bottom[i], left, y0, cw, ch, faceUp,
                        false, 0, false);
                canvas.restore();
                if (t < 1f) {
                    postInvalidateOnAnimation();
                }
            } else {
                drawCard(canvas, bottom[i], left, y0, cw, ch, revealed,
                        false, 0, false);
            }
        }
        text.setTypeface(Ui.black());
        text.setTextSize(dp(11f));
        text.setColor(DdzArt.CREAM_DIM);
        canvas.drawText(getResources().getString(R.string.ddz_bottom),
                w / 2f - span - dp(16f), y0 + ch * 0.62f, text);
    }

    /** Seat that has to act now, covering the bidding stages as well as play. */
    private int actingSeat() {
        switch (game.phase()) {
            case BIDDING:
                return game.bidPosition();
            case GRABBING:
                return game.grabPosition();
            case DOUBLING:
                return game.doublePosition();
            case PLAYING:
                return game.currentPosition();
            default:
                return -1;
        }
    }

    private int opponentSeat(int index) {
        if (index == 1) {
            return DdzGame.nextSeat(playerSeat);
        }
        return DdzGame.nextSeat(DdzGame.nextSeat(playerSeat));
    }

    /** True once the landlord is confirmed, so no seat wears a crown early. */
    private boolean landlordKnown() {
        DdzGame.Phase phase = game.phase();
        return phase == DdzGame.Phase.DOUBLING || phase == DdzGame.Phase.PLAYING
                || phase == DdzGame.Phase.OVER;
    }

    /** Avatar, name, count and card fan for one opponent. */
    private void drawOpponent(Canvas canvas, int seat, float cx, float cy, float w) {
        boolean landlord = landlordKnown() && seat == game.landlordPosition();
        boolean acting = seat == actingSeat();
        int count = game.cardsLeft(seat);

        // Acting halo behind the whole block.
        if (acting) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(SystemClock.uptimeMillis() / 300f);
            rect.set(cx - dp(94f), cy - dp(46f), cx + dp(94f), cy + dp(34f));
            fill.setColor(DdzArt.GOLD);
            fill.setAlpha((int) (24 + 26 * pulse));
            canvas.drawRoundRect(rect, dp(18f), dp(18f), fill);
            fill.setAlpha(255);
            postInvalidateOnAnimation();
        }

        float avatarR = dp(21f);
        float avatarX = cx - dp(56f);
        float avatarY = cy - dp(16f);
        // Acting opponents breathe a gold ring around their portrait.
        if (acting) {
            long phase = SystemClock.uptimeMillis() % 900L;
            float pulse = (float) Math.sin(Math.PI * phase / 450f);
            rect.set(avatarX - avatarR - dp(2.5f), avatarY - avatarR - dp(2.5f),
                    avatarX + avatarR + dp(2.5f), avatarY + avatarR + dp(2.5f));
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(2.2f));
            stroke.setColor(DdzArt.GOLD);
            stroke.setAlpha((int) (120 + 110 * pulse));
            canvas.drawArc(rect, -90f, 360f, false, stroke);
            stroke.setAlpha(255);
            stroke.setStyle(Paint.Style.FILL);
        }
        DdzArt.avatar(canvas, fill, stroke, avatarX, avatarY, avatarR,
                seat, landlord, false);

        // Thick "you" arrow for the side that is on turn.
        if (acting) {
            float bob = (float) Math.sin(SystemClock.uptimeMillis() / 220f) * dp(2f);
            drawActingArrow(canvas, cx + dp(68f), avatarY + bob);
        }

        // Name and role.
        // 上家 / 下家, then their role, so the two farmers never read the same.
        text.setTypeface(Ui.black());
        text.setTextSize(dp(14f));
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(DdzArt.CREAM);
        String name = getResources().getString(seat == DdzGame.nextSeat(playerSeat)
                ? R.string.ddz_seat_next : R.string.ddz_seat_prev);
        canvas.drawText(name, avatarX + avatarR + dp(8f), cy - dp(20f), text);
        text.setTextAlign(Paint.Align.CENTER);
        // Before bidding settles the role is open, so name the stage the seat is
        // in instead — that is what tells the player who is calling.
        if (!landlordKnown()) {
            String stage;
            if (game.phase() == DdzGame.Phase.BIDDING && game.bidPosition() == seat) {
                stage = getResources().getString(R.string.ddz_stage_calling);
            } else if (game.phase() == DdzGame.Phase.GRABBING
                    && game.grabPosition() == seat) {
                stage = getResources().getString(R.string.ddz_stage_grabbing);
            } else {
                stage = getResources().getString(R.string.ddz_stage_waiting);
            }
            text.setTextSize(dp(10f));
            text.setColor(acting && game.bidPosition() == seat
                    ? DdzArt.GOLD : DdzArt.CREAM_DIM);
            canvas.drawText(stage, avatarX + avatarR + dp(8f), cy - dp(6f), text);
        } else {
            String role = getResources().getString(landlord
                    ? R.string.ddz_role_tag_landlord : R.string.ddz_role_tag_farmer);
            text.setTextSize(dp(10f));
            text.setColor(landlord ? DdzArt.GOLD : DdzArt.CREAM_DIM);
            canvas.drawText(role, avatarX + avatarR + dp(8f), cy - dp(6f), text);
        }

        // Fan of card backs; the number of visible backs shrinks with the hand.
        int shown = Math.min(count, 7);
        float cw = dp(20f);
        float ch = cw * CARD_RATIO;
        float spacing = cw * 0.62f;
        float startX = cx - (spacing * (shown - 1) + cw) / 2f;
        float top = cy + dp(4f);
        for (int i = 0; i < shown; i++) {
            drawCardBack(canvas, startX + i * spacing, top, cw, ch);
        }
        // Remaining count in a coin-like disc on the fan's right.
        float badgeR = dp(13f);
        float badgeX = startX + spacing * (shown - 1) + cw + dp(8f) + badgeR * 0.4f;
        float badgeY = top + ch / 2f;
        fill.setColor(0xF21B120C);
        canvas.drawCircle(badgeX, badgeY, badgeR, fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1f));
        stroke.setColor(0x80EFC96E);
        canvas.drawCircle(badgeX, badgeY, badgeR, stroke);
        stroke.setStyle(Paint.Style.FILL);
        text.setTypeface(Ui.black());
        text.setTextSize(dp(count >= 10 ? 11f : 13f));
        text.setColor(count <= 2 ? 0xFFFF9A8C : DdzArt.CREAM);
        canvas.drawText(String.valueOf(count), badgeX, badgeY + dp(4f), text);

        // 报单 / 报双 warning once nearly out.
        if (count > 0 && count <= 2) {
            String ready = getResources().getString(R.string.ddz_ready);
            text.setTextSize(dp(11f));
            float rw = text.measureText(ready) + dp(14f);
            rect.set(badgeX - rw / 2f, badgeY + badgeR + dp(3f),
                    badgeX + rw / 2f, badgeY + badgeR + dp(18f));
            DdzArt.pill(canvas, fill, rect, 0xCCD0402F, dp(7f));
            text.setColor(0xFFFFFFFF);
            canvas.drawText(ready, badgeX, badgeY + badgeR + dp(15f), text);
        }
    }

    private void drawActingArrow(Canvas canvas, float cx, float cy) {
        Path path = new Path();
        float s = dp(6f);
        path.moveTo(cx - s, cy - s * 1.4f);
        path.lineTo(cx + s, cy);
        path.lineTo(cx - s, cy + s * 1.4f);
        path.close();
        fill.setColor(DdzArt.GOLD);
        fill.setAlpha(220);
        canvas.drawPath(path, fill);
        fill.setAlpha(255);
    }


    /** This trick's plays, stacked per seat: 上家 left, 下家 right, you bottom. */
    private void drawTrick(Canvas canvas, float w, float h) {
        List<int[]> actions = game.trickActions();
        List<Integer> seats = game.trickSeats();
        // Later plays win; only keep the latest action of each seat this trick.
        int[] latest = {-1, -1, -1};
        for (int i = 0; i < actions.size(); i++) {
            latest[seats.get(i)] = i;
        }
        int lastPos = game.lastPlayPosition();
        float cw = dp(38f);
        float ch = cw * CARD_RATIO;
        // Three well-separated columns so a long play never touches its neighbour.
        float[] anchorX = {w * 0.25f, w * 0.50f, w * 0.75f};
        float[] anchorY = {h * 0.375f, h * 0.50f, h * 0.375f};
        trickMaxWidth = Math.min(dp(210f), w * 0.24f);
        // Which slot each seat occupies: left is the player before you, right after you.
        int[] slotForSeat = new int[3];
        slotForSeat[opponentSeat(2)] = 0;
        slotForSeat[playerSeat] = 1;
        slotForSeat[opponentSeat(1)] = 2;

        for (int seat = 0; seat < 3; seat++) {
            int index = latest[seat];
            if (index < 0) {
                continue;
            }
            int slot = slotForSeat[seat];
            float cx = anchorX[slot];
            float cy = anchorY[slot];
            int[] cards = actions.get(index);
            boolean current = seat == lastPos && game.lastPlay() != null;
            boolean pass = cards.length == 0;

            // Who played it.
            text.setTypeface(Ui.black());
            text.setTextSize(dp(12f));
            text.setColor(current ? DdzArt.GOLD : DdzArt.CREAM_DIM);
            canvas.drawText(pileLabel(slot), cx, cy - dp(9f), text);

            if (pass) {
                drawPassText(canvas, cx, cy + ch * 0.44f, current);
                continue;
            }
            // Type label under a fresh play, with ×1 next to non-bombs and the
            // doubling count spelled out once the stake has climbed.
            if (current) {
                String type = comboLabel(cards);
                int mult = game.totalMultiplier();
                String label = getResources().getString(R.string.ddz_combo_play_label,
                        type, mult);
                text.setTextSize(dp(11f));
                text.setColor(DdzGame.isBomb(cards) ? 0xFFFFB199 : DdzArt.GOLD_PALE);
                canvas.drawText(label, cx, cy + ch + dp(15f), text);
            }

            if (current) {
                long elapsed = SystemClock.uptimeMillis() - playAnimAt;
                float progress = Math.min(1f, elapsed / (float) FLY_MS);
                if (progress < 1f) {
                    float eased = 1f - (1f - progress) * (1f - progress);
                    float fromX = originX(seat, w);
                    float fromY = originY(seat, h, ch);
                    float dx = (fromX - cx) * (1f - eased);
                    float dy = (fromY - (cy + ch / 2f)) * (1f - eased);
                    float scale = 0.55f + 0.45f * eased;
                    long sinceBomb = SystemClock.uptimeMillis() - bombPulseAt;
                    if (bombPulseAt >= 0 && sinceBomb < 230) {
                        float kick = (float) Math.sin(Math.PI * sinceBomb / 230f);
                        scale += kick * 0.28f;
                    }
                    canvas.save();
                    canvas.translate(dx, dy);
                    canvas.scale(scale, scale, cx, cy + ch / 2f);
                    drawCardRow(canvas, cards, cx, cy, cw, ch);
                    canvas.restore();
                    postInvalidateOnAnimation();
                } else {
                    drawCardRow(canvas, cards, cx, cy, cw, ch);
                }
            } else {
                drawCardRow(canvas, cards, cx, cy, cw, ch);
            }
        }

        // Bomb ring: every bomb pulses the table edge for a moment.
        long sinceBomb = SystemClock.uptimeMillis() - bombPulseAt;
        if (bombPulseAt >= 0 && sinceBomb < 420) {
            float t = sinceBomb / 420f;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(6f) * (1f - t) + dp(1f));
            stroke.setColor(0xFFD0402F);
            stroke.setAlpha((int) (150 * (1f - t)));
            canvas.drawRoundRect(ringRect, dp(22f), dp(22f), stroke);
            stroke.setStyle(Paint.Style.FILL);
            stroke.setAlpha(255);
            postInvalidateOnAnimation();
        }
    }

    /** 上家 / 你 / 下家 for the three pile slots. */
    private String pileLabel(int slot) {
        if (slot == 1) {
            return getResources().getString(R.string.ddz_seat_you);
        }
        return slot == 0
                ? getResources().getString(R.string.ddz_seat_prev)
                : getResources().getString(R.string.ddz_seat_next);
    }

    private void drawPassText(Canvas canvas, float cx, float cy, boolean current) {
        text.setTypeface(Ui.black());
        text.setTextSize(dp(17f));
        text.setColor(current ? DdzArt.GOLD : DdzArt.CREAM_DIM);
        canvas.drawText(getResources().getString(R.string.ddz_pass), cx, cy, text);
        long since = SystemClock.uptimeMillis() - passFlashAt;
        if (passFlashSeat >= 0 && since < 700) {
            postInvalidateOnAnimation();
        }
    }

    /** Chinese name for a played combination, matching the official client. */
    String comboLabel(int[] cards) {
        SellType type = DdzGame.comboType(cards);
        switch (type) {
            case SINGLE: return getResources().getString(R.string.ddz_combo_single);
            case DOUBLE: return getResources().getString(R.string.ddz_combo_pair);
            case THREE: return getResources().getString(R.string.ddz_combo_three);
            case THREE_ZONES_SINGLE: return getResources().getString(R.string.ddz_combo_three_one);
            case THREE_ZONES_DOUBLE: return getResources().getString(R.string.ddz_combo_three_two);
            case FOUR_ZONES_SINGLE: return getResources().getString(R.string.ddz_combo_four_two);
            case FOUR_ZONES_DOUBLE: return getResources().getString(R.string.ddz_combo_four_two_pair);
            case SINGLE_STRAIGHT: return getResources().getString(R.string.ddz_combo_straight);
            case DOUBLE_STRAIGHT: return getResources().getString(R.string.ddz_combo_pair_straight);
            case THREE_STRAIGHT: return getResources().getString(R.string.ddz_combo_plane);
            case FOUR_STRAIGHT: return getResources().getString(R.string.ddz_combo_four_straight);
            case THREE_STRAIGHT_WITH_SINGLE:
            case FOUR_STRAIGHT_WITH_SINGLE:
                return getResources().getString(R.string.ddz_combo_plane_single);
            case THREE_STRAIGHT_WITH_DOUBLE:
            case FOUR_STRAIGHT_WITH_DOUBLE:
                return getResources().getString(R.string.ddz_combo_plane_pair);
            case BOMB: return getResources().getString(R.string.ddz_bomb);
            case KING_BOMB: return getResources().getString(R.string.ddz_king_bomb);
            default: return "";
        }
    }

    private float originX(int seat, float w) {
        if (seat < 0 || seat == playerSeat) {
            return w / 2f;
        }
        return seat == DdzGame.nextSeat(playerSeat) ? w * 0.20f : w * 0.80f;
    }

    private float originY(int seat, float h, float ch) {
        if (seat < 0 || seat == playerSeat) {
            return handTop + cardHeight / 2f;
        }
        return h * 0.235f + ch / 2f;
    }

    private void drawCardRow(Canvas canvas, int[] cards, float cx, float cy,
                             float cw, float ch) {
        // Long plays compress so a full straight never reaches the side piles.
        float spacing = cards.length <= 1 ? 0
                : Math.min(cw * 0.42f, Math.max(cw * 0.16f,
                (trickMaxWidth - cw) / (cards.length - 1)));
        float startX = cx - (spacing * (cards.length - 1) + cw) / 2f;
        for (int i = 0; i < cards.length; i++) {
            drawCard(canvas, cards[i], startX + i * spacing, cy, cw, ch, true,
                    false, i, false);
        }
    }

    /** Wooden ledge that the hand sits on, plus your seat badge and count. */
    private void drawHandLedge(Canvas canvas, float w, float h) {
        cardWidth = Math.min(w * 0.102f, dp(52f));
        cardHeight = cardWidth * CARD_RATIO;
        float ledgeH = dp(62f);
        handTop = h - cardHeight - dp(10f);

        float ledgeTop = handTop + dp(18f);
        rect.set(-dp(2f), ledgeTop, w + dp(2f), h + dp(2f));
        fill.setShader(new LinearGradient(0f, ledgeTop, 0f, h,
                new int[]{0xFF6A431F, 0xFF533216}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, fill);
        fill.setShader(null);
        // Gold inlay line along the ledge.
        fill.setColor(0x55EFC96E);
        canvas.drawRect(-dp(2f), ledgeTop, w + dp(2f), ledgeTop + dp(1.2f), fill);

        // "You" badge: a circle on the bottom-left corner, level with the cards,
        // with the role and remaining count stacked beside it.
        boolean landlord = landlordKnown() && playerSeat == game.landlordPosition();
        float avatarR = dp(20f);
        float avatarX = dp(14f) + avatarR;
        float avatarY = handTop + cardHeight / 2f;
        // Countdown ring hugging your portrait while it is your move, exactly
        // where the official client puts its clock.
        boolean myTurnNow = game.phase() == DdzGame.Phase.PLAYING
                && game.currentPosition() == playerSeat;
        if (myTurnNow && turnDeadline > 0) {
            long now = SystemClock.uptimeMillis();
            long remain = Math.max(0L, turnDeadline - now);
            float fraction = remain / 15000f;
            int seconds = (int) Math.ceil(remain / 1000.0);
            rect.set(avatarX - avatarR - dp(3f), avatarY - avatarR - dp(3f),
                    avatarX + avatarR + dp(3f), avatarY + avatarR + dp(3f));
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(3.5f));
            stroke.setColor(0x33000000);
            canvas.drawArc(rect, 0f, 360f, false, stroke);
            stroke.setColor(seconds <= 5 ? 0xFFFF7E6B : DdzArt.GOLD);
            canvas.drawArc(rect, -90f, 360f * fraction, false, stroke);
            stroke.setStyle(Paint.Style.FILL);
            postInvalidateOnAnimation();
        }
        DdzArt.avatar(canvas, fill, stroke, avatarX, avatarY, avatarR,
                playerSeat, landlord, true);
        text.setTypeface(Ui.black());
        text.setTextSize(dp(11.5f));
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(DdzArt.CREAM);
        String role = getResources().getString(landlordKnown()
                ? (landlord ? R.string.ddz_role_tag_landlord : R.string.ddz_role_tag_farmer)
                : R.string.ddz_you);
        canvas.drawText(role, avatarX + avatarR + dp(6f), avatarY - dp(3f), text);
        if (game.cardsLeft(playerSeat) > 0) {
            int count = game.cardsLeft(playerSeat);
            text.setTextSize(dp(11.5f));
            text.setColor(count <= 2 ? 0xFFFF9A8C : DdzArt.CREAM_DIM);
            canvas.drawText(getResources().getString(R.string.ddz_your_cards, count),
                    avatarX + avatarR + dp(6f), avatarY + dp(13f), text);
        }
        text.setTextAlign(Paint.Align.CENTER);

        // Status sentence and your turn countdown live just above the hand.
        float statusY = handTop - dp(16f);
        boolean myTurn = game.phase() == DdzGame.Phase.PLAYING
                && game.currentPosition() == playerSeat;
        if (myTurn && turnDeadline > 0) {
            long now = SystemClock.uptimeMillis();
            long remain = Math.max(0L, turnDeadline - now);
            int seconds = (int) Math.ceil(remain / 1000.0);
            float pulse = 0.5f + 0.5f * (float) Math.sin(now / 320f);
            text.setTypeface(Ui.black());
            text.setTextSize(dp(15f));
            text.setColor(seconds <= 5 ? 0xFFFF8A73 : DdzArt.GOLD);
            text.setAlpha((int) (170 + 85 * pulse));
            canvas.drawText(getResources().getString(R.string.ddz_your_turn_short,
                            seconds), w / 2f, statusY, text);
            text.setAlpha(255);
            // A thin progress line under it, draining with the clock.
            float lineW = dp(150f);
            float fraction = remain / 15000f;
            rect.set(w / 2f - lineW / 2f, statusY + dp(7f),
                    w / 2f + lineW / 2f, statusY + dp(9.5f));
            fill.setColor(0x33FFFFFF);
            canvas.drawRoundRect(rect, dp(2f), dp(2f), fill);
            rect.right = rect.left + lineW * fraction;
            fill.setColor(seconds <= 5 ? 0xFFFF7E6B : DdzArt.GOLD);
            canvas.drawRoundRect(rect, dp(2f), dp(2f), fill);
            postInvalidateOnAnimation();
        } else if (statusLine != null) {
            text.setTypeface(Ui.black());
            text.setTextSize(dp(13f));
            text.setColor(DdzArt.CREAM_DIM);
            canvas.drawText(statusLine, w / 2f, statusY, text);
            if (game.phase() != DdzGame.Phase.PLAYING) {
                postInvalidateOnAnimation();
            }
        }
    }

    private void drawHand(Canvas canvas, float w, float h) {
        int[] hand = game.hand(playerSeat);
        if (hand.length != handSnapshot.length) {
            handSnapshot = hand.clone();
            selected.clear();
            displayOrder = new int[hand.length];
            for (int i = 0; i < hand.length; i++) {
                displayOrder[i] = i;
            }
        }
        int n = hand.length;
        if (n == 0) {
            return;
        }

        // Layout inside the ledge, between the badge and the action buttons.
        float leftEdge = dp(handInsetLeft);
        float rightEdge = w - dp(handInsetRight);
        float span = Math.max(cardWidth, rightEdge - leftEdge);
        float available = span - cardWidth;
        pitch = n <= 1 ? 0 : Math.min(cardWidth * 0.64f, available / (n - 1));
        float baseX = leftEdge + (span - (pitch * (n - 1) + cardWidth)) / 2f;

        long elapsed = animStart > 0 ? SystemClock.uptimeMillis() - animStart : Long.MAX_VALUE;
        boolean dealingPhase = dealing && elapsed < DEAL_MS;
        boolean sortingPhase = dealing && autoSort && elapsed >= DEAL_MS
                && elapsed < DEAL_MS + SORT_MS;
        if (dealing && elapsed >= DEAL_MS + SORT_MS) {
            dealing = false;
        }

        int[] sorted = sortedIndices(hand);
        int[] sortedSlot = new int[n];
        for (int slot = 0; slot < n; slot++) {
            sortedSlot[sorted[slot]] = slot;
        }
        if (cardLeft.length != n) {
            cardLeft = new float[n];
        }
        for (int i = 0; i < n; i++) {
            float from = baseX + i * pitch;
            float to = baseX + sortedSlot[i] * pitch;
            if (sortingPhase) {
                float progress = (elapsed - DEAL_MS) / (float) SORT_MS;
                float eased = progress * progress * (3f - 2f * progress);
                cardLeft[i] = from + (to - from) * eased;
            } else if (dealingPhase) {
                cardLeft[i] = from;
            } else {
                cardLeft[i] = autoSort ? to : from;
            }
        }
        if (!dealing) {
            displayOrder = autoSort ? sorted : identity(n);
        }
        if (dealingPhase || sortingPhase) {
            postInvalidateOnAnimation();
        }

        int[] order = autoSort ? sorted : identity(n);
        float perCard = DEAL_MS / (float) Math.max(1, n);
        for (int slot = 0; slot < n; slot++) {
            int i = order[slot];
            float top = handTop;
            if (dealingPhase) {
                float appear = (elapsed - i * perCard) / perCard;
                if (appear <= 0f) {
                    continue;
                }
                if (appear > 1f) {
                    appear = 1f;
                }
                top = handTop - (1f - appear) * dp(120f);
            }
            boolean isSelected = !dealing && selected.contains(Integer.valueOf(i));
            if (isSelected) {
                // The official client's "跳牌": picked cards lift clear of the row.
                top -= dp(20f);
            }
            drawCard(canvas, hand[i], cardLeft[i], top, cardWidth, cardHeight, true,
                    isSelected, occurrenceIndex(hand, i), false);
            if (hintHighlight && hinted(i) && !dealing) {
                glowCard(canvas, cardLeft[i], top);
            }
            // On a tight hand the pitch hides most cards, so the first card of
            // each rank carries an "xN" badge with the total count of that rank.
            if (!dealing && pitch < cardWidth * 0.46f && isFirstOfRank(hand, i)) {
                int copies = countOfRank(hand, hand[i]);
                if (copies > 1) {
                    drawMultiplier(canvas, cardLeft[i], top, copies);
                }
            }
        }
    }

    private static boolean isFirstOfRank(int[] hand, int index) {
        for (int i = 0; i < index; i++) {
            if (hand[i] == hand[index]) {
                return false;
            }
        }
        return true;
    }

    private static int countOfRank(int[] hand, int card) {
        int count = 0;
        for (int value : hand) {
            if (value == card) {
                count++;
            }
        }
        return count;
    }

    /**
     * "×N" pill for a rank held several times. Drawn on the right edge of the
     * first copy so the next card cannot cover it, and sized to the visible
     * strip when the hand is packed tight.
     */
    private void drawMultiplier(Canvas canvas, float left, float top, int copies) {
        String label = "×" + copies;
        text.setTypeface(Ui.black());
        text.setTextSize(dp(10f));
        float strip = Math.max(dp(14f), cardWidth - pitch);
        float pillW = Math.min(cardWidth - dp(4f), strip + dp(4f));
        float pillH = dp(15f);
        float pillLeft = left + cardWidth - pillW - dp(2f);
        float pillTop = top + cardHeight - pillH - dp(3f);
        rect.set(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH);
        DdzArt.pill(canvas, fill, rect, 0xE61A3D2C, dp(5f));
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(0.8f));
        stroke.setColor(0xFFEFC96E);
        canvas.drawRoundRect(rect, dp(5f), dp(5f), stroke);
        stroke.setStyle(Paint.Style.FILL);
        text.setColor(0xFFFFE4A3);
        canvas.drawText(label, rect.centerX(), pillTop + pillH * 0.70f, text);
    }

    /** Selects every card sharing the tapped card's rank. */
    private void selectSameRank(int index) {
        selected.clear();
        int rank = DdzGame.rankIndex(handSnapshot[index]);
        for (int i = 0; i < handSnapshot.length; i++) {
            if (DdzGame.rankIndex(handSnapshot[i]) == rank) {
                selected.add(Integer.valueOf(i));
            }
        }
        notifySelection();
    }

    private void setSelected(int index, boolean add) {
        Integer key = Integer.valueOf(index);
        if (add) {
            if (!selected.contains(key)) {
                selected.add(key);
            }
        } else {
            selected.remove(key);
        }
    }

    private void notifySelection() {
        invalidate();
        if (listener != null) {
            listener.onSelectionChanged();
        }
    }

    // --------------------------------------------------------------- bubble

    /** Speech bubble above the seat that just acted, fading after a moment. */
    private void drawBubble(Canvas canvas, float w, float h) {
        if (bubbleSeat < 0 || bubbleText == null) {
            return;
        }
        long elapsed = SystemClock.uptimeMillis() - bubbleAt;
        if (elapsed > 1300) {
            bubbleSeat = -1;
            return;
        }
        float appear = Math.min(1f, elapsed / 150f);
        float fade = elapsed > 1000 ? (1300 - elapsed) / 300f : 1f;
        float cx;
        float cy;
        if (bubbleSeat == playerSeat) {
            cx = w / 2f;
            cy = handTop - dp(58f);
        } else if (bubbleSeat == DdzGame.nextSeat(playerSeat)) {
            // Under the seat, toward the table edge, clear of the play columns.
            cx = w * 0.16f;
            cy = h * 0.235f + dp(84f);
        } else {
            cx = w * 0.84f;
            cy = h * 0.235f + dp(84f);
        }
        text.setTypeface(Ui.black());
        text.setTextSize(dp(14f));
        float tw = text.measureText(bubbleText);
        float bw = tw + dp(26f);
        float bh = dp(28f);
        float left = cx - bw / 2f;
        float top = cy - bh;
        canvas.save();
        canvas.scale(appear, appear, cx, cy);
        rect.set(left, top, left + bw, top + bh);
        fill.setColor(0xF2FFF8E7);
        fill.setAlpha((int) (242 * fade));
        canvas.drawRoundRect(rect, dp(12f), dp(12f), fill);
        // Tail pointing at the seat.
        Path tail = new Path();
        tail.moveTo(cx - dp(6f), top + bh - dp(1f));
        tail.lineTo(cx + dp(6f), top + bh - dp(1f));
        tail.lineTo(cx, top + bh + dp(7f));
        tail.close();
        fill.setColor(0xF2FFF8E7);
        canvas.drawPath(tail, fill);
        fill.setAlpha(255);
        text.setColor(0xFF2A2A2A);
        text.setAlpha((int) (255 * fade));
        canvas.drawText(bubbleText, cx, top + bh * 0.66f, text);
        text.setAlpha(255);
        canvas.restore();
        postInvalidateOnAnimation();
    }

    // --------------------------------------------------------------- banner

    private void drawBanner(Canvas canvas, float w, float h) {
        if (banner == 0) {
            return;
        }
        // Spring and anti-spring are the round's verdict, so they hold a beat
        // longer than the quick shouts; bombs and 报单 stay snappy.
        long span = (banner == 1 || banner == 2) ? SPRING_BANNER_MS : BANNER_MS;
        long elapsed = SystemClock.uptimeMillis() - bannerAt;
        if (elapsed > span) {
            return;
        }
        float progress = Math.min(1f, elapsed / 230f);
        float scale = 0.62f + 0.38f * progress;
        float fade = elapsed > span - 320 ? (span - elapsed) / 320f : 1f;
        String label;
        int color;
        switch (banner) {
            case 1:
                label = getResources().getString(R.string.ddz_spring);
                color = DdzArt.GOLD;
                break;
            case 2:
                label = getResources().getString(R.string.ddz_anti_spring);
                color = 0xFF8FC7F2;
                break;
            case 3:
                label = getResources().getString(R.string.ddz_ready_shout);
                color = 0xFFFF9A8C;
                break;
            case 4:
                label = getResources().getString(R.string.ddz_bomb_shout);
                color = 0xFFFFB199;
                break;
            default:
                return;
        }
        text.setTypeface(Ui.black());
        text.setTextSize(dp(40f));
        text.setColor(color);
        text.setAlpha((int) (255 * Math.max(0f, fade)));
        canvas.save();
        canvas.scale(scale, scale, w / 2f, h * 0.43f);
        // Dark backing plate makes the shout pop on felt.
        float tw = text.measureText(label);
        rect.set(w / 2f - tw / 2f - dp(22f), h * 0.43f - dp(34f),
                w / 2f + tw / 2f + dp(22f), h * 0.43f + dp(12f));
        fill.setColor(0xCC062318);
        canvas.drawRoundRect(rect, dp(12f), dp(12f), fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1.6f));
        stroke.setColor(color);
        stroke.setAlpha((int) (255 * Math.max(0f, fade)));
        canvas.drawRoundRect(rect, dp(12f), dp(12f), stroke);
        stroke.setAlpha(255);
        stroke.setStyle(Paint.Style.FILL);
        canvas.drawText(label, w / 2f, h * 0.43f, text);
        canvas.restore();
        text.setAlpha(255);
        postInvalidateOnAnimation();
    }

    // --------------------------------------------------------------- cards

    /** A card back: maroon field, rounded corner, gold frame, diamond weave. */
    private void drawCardBack(Canvas canvas, float left, float top, float cw, float ch) {
        rect.set(left, top, left + cw, top + ch);
        fill.setShader(new LinearGradient(left, top, left, top + ch,
                DdzArt.CARD_BACK_LIGHT, DdzArt.CARD_BACK_DARK, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, dp(3.5f), dp(3.5f), fill);
        fill.setShader(null);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(0.9f));
        stroke.setColor(0x99EFC96E);
        rect.inset(dp(1.6f), dp(1.6f));
        canvas.drawRoundRect(rect, dp(2.5f), dp(2.5f), stroke);
        stroke.setStyle(Paint.Style.FILL);
        if (cw >= dp(18f)) {
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(0.7f));
            stroke.setColor(0x55FFE4A3);
            float cx = rect.centerX();
            float cy = rect.centerY();
            rect.inset(dp(2.4f), dp(2.4f));
            canvas.drawRoundRect(rect, dp(2f), dp(2f), stroke);
            stroke.setStyle(Paint.Style.FILL);
            float d = Math.min(rect.width(), rect.height()) * 0.30f;
            Path diamond = new Path();
            diamond.moveTo(cx, cy - d);
            diamond.lineTo(cx + d, cy);
            diamond.lineTo(cx, cy + d);
            diamond.lineTo(cx - d, cy);
            diamond.close();
            fill.setColor(0x66FFE4A3);
            canvas.drawPath(diamond, fill);
        }
    }

    /**
     * One card face. The rank and suit sit in the left strip so an overlapped
     * hand still shows every rank, and the suit repeats big on the right side
     * when the card is wide enough to read.
     */
    private void drawCard(Canvas canvas, int card, float left, float top,
                          float cw, float ch, boolean faceUp, boolean selected,
                          int occurrence, boolean dim) {
        if (!faceUp) {
            drawCardBack(canvas, left, top, cw, ch);
            return;
        }
        rect.set(left, top, left + cw, top + ch);
        // Shadow pair.
        rect.set(left + dp(1f), top + dp(2.5f), left + cw + dp(1f), top + ch + dp(2.5f));
        fill.setColor(0x33000000);
        canvas.drawRoundRect(rect, dp(4.5f), dp(4.5f), fill);
        rect.set(left + dp(2f), top + dp(5f), left + cw + dp(2f), top + ch + dp(5f));
        fill.setColor(0x1A000000);
        canvas.drawRoundRect(rect, dp(4.5f), dp(4.5f), fill);

        rect.set(left, top, left + cw, top + ch);
        fill.setColor(selected ? DdzArt.FACE_SELECT : DdzArt.FACE);
        canvas.drawRoundRect(rect, dp(4.5f), dp(4.5f), fill);
        // Warm gradient for depth.
        fill.setShader(new LinearGradient(left, top, left, top + ch,
                selected ? 0x00FFFFFF : 0x12E8DCC4, 0x00000000, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, dp(4.5f), dp(4.5f), fill);
        fill.setShader(null);
        // Edge.
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(selected ? 1.8f : 1f));
        stroke.setColor(selected ? DdzArt.GOLD_DEEP : DdzArt.FACE_EDGE);
        canvas.drawRoundRect(rect, dp(4.5f), dp(4.5f), stroke);
        stroke.setStyle(Paint.Style.FILL);

        boolean red = isRed(card, occurrence);
        int ink = dim ? 0x88666F6A : (red ? DdzArt.RED_INK : DdzArt.INK);
        text.setColor(ink);
        text.setTypeface(Ui.black());
        String rank = rankLabel(card);
        text.setTextAlign(Paint.Align.LEFT);
        float textLeft = left + cw * 0.07f;
        if (card == 20 || card == 30) {
            // Jokers: 小 / 大 over 王 in the strip, no suit line.
            float twoChar = cw * (cw >= dp(60f) ? 0.28f : 0.34f);
            text.setTextSize(twoChar);
            canvas.drawText(rank.substring(0, 1), textLeft, top + ch * 0.30f, text);
            canvas.drawText(rank.substring(1, 2), textLeft, top + ch * 0.60f, text);
            // A gold pips row marks the card as a joker instead of a suit.
            fill.setColor(dim ? 0x55EFC96E : DdzArt.GOLD);
            float pipY = top + ch * 0.80f;
            for (int pip = 0; pip < 3; pip++) {
                canvas.drawCircle(left + cw * (0.13f + pip * 0.10f), pipY,
                        cw * 0.045f, fill);
            }
        } else {
            // 10 is the one two-character rank, so it shrinks to fit its strip.
            text.setTextSize(cw * (rank.length() > 1 ? 0.235f : 0.31f));
            canvas.drawText(rank, textLeft, top + ch * 0.255f, text);
            text.setTextSize(cw * 0.27f);
            String suit = suitLabel(card, occurrence);
            canvas.drawText(suit, textLeft, top + ch * 0.51f, text);
        }
        text.setTextAlign(Paint.Align.CENTER);
    }

    /** Gold breathing outline for the cards the hint picked. */
    private void glowCard(Canvas canvas, float left, float top) {
        long since = SystemClock.uptimeMillis() - hintAt;
        if (since > 1400) {
            hintHighlight = false;
            return;
        }
        float pulse = 0.5f + 0.5f * (float) Math.sin(SystemClock.uptimeMillis() / 150f);
        rect.set(left - dp(1f), top - dp(1f), left + cardWidth + dp(1f), top + cardHeight + dp(1f));
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(2.4f));
        stroke.setColor(DdzArt.GOLD);
        stroke.setAlpha((int) (110 + 125 * pulse));
        canvas.drawRoundRect(rect, dp(5.5f), dp(5.5f), stroke);
        stroke.setAlpha(255);
        stroke.setStyle(Paint.Style.FILL);
        postInvalidateOnAnimation();
    }

    private static int occurrenceIndex(int[] hand, int index) {
        int same = 0;
        for (int i = 0; i < index; i++) {
            if (hand[i] == hand[index]) {
                same++;
            }
        }
        return same;
    }

    private static boolean isRed(int card, int occurrence) {
        if (card == 20) {
            return false;
        }
        if (card == 30) {
            return true;
        }
        int suit = occurrence % 4;
        return suit == 1 || suit == 2;
    }

    static String rankLabel(int card) {
        if (card == 20) {
            return "小王";
        }
        if (card == 30) {
            return "大王";
        }
        if (card == 17) {
            return "2";
        }
        if (card == 14) {
            return "A";
        }
        if (card == 13) {
            return "K";
        }
        if (card == 12) {
            return "Q";
        }
        if (card == 11) {
            return "J";
        }
        return String.valueOf(card);
    }

    static String suitLabel(int card, int occurrence) {
        if (card == 20 || card == 30) {
            return "王";
        }
        switch (occurrence % 4) {
            case 0: return "♠";
            case 1: return "♥";
            case 2: return "♦";
            default: return "♣";
        }
    }

    private static int[] sortedIndices(int[] hand) {
        Integer[] boxed = new Integer[hand.length];
        for (int i = 0; i < hand.length; i++) {
            boxed[i] = i;
        }
        final int[] cards = hand;
        java.util.Arrays.sort(boxed, new java.util.Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                int diff = DdzGame.rank(cards[b]) - DdzGame.rank(cards[a]);
                return diff != 0 ? diff : a - b;
            }
        });
        int[] out = new int[hand.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = boxed[i];
        }
        return out;
    }

    private static int[] identity(int n) {
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            out[i] = i;
        }
        return out;
    }

    /** Compact per-rank counter, centred on the given x under the bottom cards. */
    private void drawCardCounter(Canvas canvas, float centerX, float topY) {
        if (!counterEnabled) {
            return;
        }
        if (game.phase() != DdzGame.Phase.PLAYING && game.phase() != DdzGame.Phase.OVER) {
            return;
        }
        int[] remaining = game.remainingByRank(playerSeat);
        String[] labels = {"3", "4", "5", "6", "7", "8", "9", "10",
                "J", "Q", "K", "A", "2", "小", "大"};
        float cell = dp(17f);
        float startX = centerX - cell * labels.length / 2f;
        float top = topY;
        rect.set(startX - dp(6f), top - dp(13f),
                startX + cell * labels.length + dp(4f), top + dp(21f));
        DdzArt.pill(canvas, fill, rect, 0x33000000, dp(7f));
        text.setTypeface(Ui.black());
        for (int i = 0; i < labels.length; i++) {
            float cx = startX + cell * (i + 0.5f);
            text.setTextSize(dp(9f));
            text.setColor(i >= 13 ? DdzArt.GOLD : DdzArt.CREAM_DIM);
            canvas.drawText(labels[i], cx, top, text);
            int count = remaining[i];
            text.setTextSize(dp(12f));
            text.setColor(count <= 1 ? (count == 0 ? 0x66FF9A8C : 0xFFFF7E6B)
                    : DdzArt.CREAM);
            canvas.drawText(String.valueOf(count), cx, top + dp(15f), text);
        }
    }

    // --------------------------------------------------------------- touch

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null) {
            return false;
        }
        if (dealing || game.phase() != DdzGame.Phase.PLAYING) {
            return true;
        }
        if (game.currentPosition() != playerSeat) {
            return true;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                int hit = hitCard(event.getX(), event.getY());
                if (hit < 0) {
                    touchStartCard = -1;
                    return true;
                }
                long now = SystemClock.uptimeMillis();
                if (hit == lastTapCard && now - lastTapAt < 330L) {
                    selectSameRank(hit);
                    lastTapCard = -1;
                    touchStartCard = -1;
                    if (listener != null) {
                        listener.onCardTapped(selected.size());
                    }
                    return true;
                }
                lastTapCard = hit;
                lastTapAt = now;
                touchStartCard = hit;
                swipeAdd = !selected.contains(Integer.valueOf(touchStartCard));
                lastSwipeCard = touchStartCard;
                setSelected(touchStartCard, swipeAdd);
                if (listener != null) {
                    listener.onCardTapped(selected.size());
                }
                notifySelection();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (touchStartCard < 0) {
                    return true;
                }
                int index = hitCard(event.getX(), event.getY());
                if (index >= 0 && index != lastSwipeCard) {
                    // A fast drag can jump several cards between move events, so
                    // fill in every card between the last one and this one; that
                    // is what a finger swipe across a hand is meant to pick.
                    int from = Math.min(lastSwipeCard, index);
                    int to = Math.max(lastSwipeCard, index);
                    for (int i = from; i <= to; i++) {
                        setSelected(i, swipeAdd);
                    }
                    lastSwipeCard = index;
                    notifySelection();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                touchStartCard = -1;
                lastSwipeCard = -1;
                return true;
            }
            default:
                return true;
        }
    }

    private int hitCard(float x, float y) {
        int n = handSnapshot.length;
        if (n == 0 || cardLeft.length < n) {
            return -1;
        }
        if (y < handTop - dp(54f) || y > handTop + cardHeight + dp(40f)) {
            return -1;
        }
        int hit = -1;
        float bestLeft = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            float left = cardLeft[i];
            // The last card's full width counts; overlapped ones only their strip.
            float right = left + cardWidth;
            for (int j = i + 1; j < n; j++) {
                if (cardLeft[j] > left && cardLeft[j] < right) {
                    right = Math.min(right, cardLeft[j] + dp(2f));
                }
            }
            if (x >= left && x <= right && left > bestLeft) {
                bestLeft = left;
                hit = i;
            }
        }
        return hit;
    }
}
