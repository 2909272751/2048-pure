package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.pure2048.games.ddz.DdzGame;

/**
 * Settlement panel at the end of a round. Follows the official client's
 * structure: a dark felt card with the result headline, this round's stake
 * breakdown (底分 × 倍数 with bombs and spring), then one row per seat with
 * role, remaining cards and the score swing, plus 再来一局 / 返回.
 */
public final class DdzResultView extends View {

    interface Listener {
        void onPlayAgain();

        void onQuit();
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();
    private final RectF primaryButton = new RectF();
    private final RectF secondaryButton = new RectF();

    private DdzGame game;
    private Palette palette;
    private Listener listener;
    private int playerSeat;
    private long shownAt;

    public DdzResultView(Context context) {
        this(context, null);
    }

    public DdzResultView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        text.setTextAlign(Paint.Align.CENTER);
        setVisibility(GONE);
    }

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void show(DdzGame game, int playerSeat) {
        this.game = game;
        this.playerSeat = playerSeat;
        shownAt = SystemClock.uptimeMillis();
        setVisibility(VISIBLE);
        invalidate();
    }

    void hide() {
        setVisibility(GONE);
    }

    private float dp(float v) {
        return Ui.dp(getContext(), v);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (game == null || palette == null) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        long elapsed = SystemClock.uptimeMillis() - shownAt;
        float appear = Math.min(1f, elapsed / 260f);
        float eased = 1f - (float) Math.pow(1f - appear, 3);
        if (appear < 1f) {
            postInvalidateOnAnimation();
        }

        // Dim the table, then slide the panel up into place.
        fill.setColor(0xCC04160F);
        canvas.drawRect(0, 0, w, h, fill);

        float panelW = Math.min(w * 0.58f, dp(470f));
        float panelH = Math.min(h * 0.90f, dp(348f));
        float left = (w - panelW) / 2f;
        float top = (h - panelH) / 2f + (1f - eased) * dp(26f);

        // Gold frame with an inner felt card.
        rect.set(left - dp(2f), top - dp(2f), left + panelW + dp(2f), top + panelH + dp(2f));
        fill.setShader(new LinearGradient(0f, top, 0f, top + panelH,
                DdzArt.GOLD_PALE, DdzArt.GOLD_DEEP, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, dp(22f), dp(22f), fill);
        fill.setShader(null);

        rect.set(left, top, left + panelW, top + panelH);
        fill.setShader(new LinearGradient(0f, top, 0f, top + panelH,
                0xFF12472F, DdzArt.FELT_DEEP, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, dp(20f), dp(20f), fill);
        fill.setShader(null);

        boolean win = game.landlordWon() == (game.landlordPosition() == playerSeat);
        boolean spring = game.isSpring();
        boolean antiSpring = game.isAntiSpring();
        float cx = w / 2f;
        float y = top + dp(46f);

        // Small crown over the headline when you took the round.
        if (win) {
            DdzArt.drawCrown(canvas, fill, cx, top + dp(16f), dp(13f));
        }
        // Headline with a soft halo behind it.
        text.setTypeface(Ui.black());
        text.setTextSize(dp(30f));
        text.setColor(win ? DdzArt.WIN_GREEN : 0xFFE47461);
        canvas.drawText(getResources().getString(win
                ? R.string.ddz_win : R.string.ddz_lose), cx, y, text);

        // Spring ribbon under the headline.
        y += dp(24f);
        if (spring || antiSpring) {
            String label = getResources().getString(spring
                    ? R.string.ddz_spring : R.string.ddz_anti_spring);
            text.setTextSize(dp(13f));
            float rw = text.measureText(label) + dp(26f);
            rect.set(cx - rw / 2f, y, cx + rw / 2f, y + dp(24f));
            DdzArt.pill(canvas, fill, rect, spring ? 0x33D0402F : 0x338FC7F2, dp(12f));
            text.setColor(spring ? 0xFFFFB199 : 0xFF9FD3F5);
            canvas.drawText(label, cx, y + dp(16f), text);
            y += dp(30f);
        } else {
            y += dp(6f);
        }

        // Stake formula: 底分 × 倍数, with the windings spelled out.
        String multiplier = getResources().getString(R.string.ddz_stake_math,
                game.baseScore(), game.totalMultiplier(), game.bombCount(),
                game.doubledSeatCount(), game.bidMultiplier());
        String stake = getResources().getString(R.string.ddz_result_stake,
                game.stakePerFarmer());
        text.setTypeface(Ui.medium());
        text.setTextSize(dp(12f));
        text.setColor(DdzArt.CREAM_DIM);
        canvas.drawText(multiplier, cx, y + dp(12f), text);
        text.setTypeface(Ui.black());
        text.setTextSize(dp(15f));
        text.setColor(DdzArt.GOLD);
        canvas.drawText(stake, cx, y + dp(32f), text);
        String winner = getResources().getString(R.string.ddz_winner_line,
                getResources().getString(game.landlordWon()
                        ? R.string.ddz_winner_landlord : R.string.ddz_winner_farmers));
        text.setTypeface(Ui.medium());
        text.setTextSize(dp(11f));
        text.setColor(DdzArt.CREAM_DIM);
        canvas.drawText(winner, cx, y + dp(50f), text);
        y += dp(64f);

        // One row per seat, landlord first, each with role and delta.
        int[] scores = game.seatScores();
        // Score numbers count up over half a second so the swing is felt.
        float countProgress = Math.min(1f, elapsed / 700f);
        float countEased = countProgress * countProgress * (3f - 2f * countProgress);
        int[] shownScores = new int[3];
        for (int i = 0; i < 3; i++) {
            shownScores[i] = (int) (scores[i] * countEased);
        }
        if (countProgress < 1f) {
            postInvalidateOnAnimation();
        }
        float rowH = dp(34f);
        for (int index = 0; index < 3; index++) {
            int seat = (game.landlordPosition() + index) % 3;
            drawSeatRow(canvas, left + dp(26f), left + panelW - dp(26f),
                    y + dp(10f), seat, shownScores[seat]);
            y += rowH;
        }

        // Buttons pinned to the bottom of the panel.
        float buttonW = (panelW - dp(52f)) / 2f;
        float buttonH = dp(44f);
        float buttonY = top + panelH - buttonH - dp(20f);
        float gap = dp(18f);
        primaryButton.set(cx - buttonW - gap / 2f, buttonY, cx - gap / 2f, buttonY + buttonH);
        secondaryButton.set(cx + gap / 2f, buttonY, cx + buttonW + gap / 2f, buttonY + buttonH);
        drawButton(canvas, primaryButton, getResources().getString(R.string.play_again), true);
        drawButton(canvas, secondaryButton, getResources().getString(R.string.back), false);
    }

    /** Name with role tag on the left, remaining cards, score delta on the right. */
    private void drawSeatRow(Canvas canvas, float left, float right, float baseline,
                             int seat, int score) {
        boolean isLandlord = seat == game.landlordPosition();
        boolean isYou = seat == playerSeat;
        // Row backing on the current player.
        if (isYou) {
            rect.set(left - dp(10f), baseline - dp(22f), right + dp(10f), baseline + dp(10f));
            DdzArt.pill(canvas, fill, rect, 0x1AEFC96E, dp(9f));
        }
        float avatarR = dp(15f);
        float avatarX = left + avatarR;
        DdzArt.avatar(canvas, fill, stroke, avatarX, baseline - dp(6f), avatarR,
                seat, isLandlord, false);

        text.setTypeface(Ui.black());
        text.setTextSize(dp(14f));
        text.setColor(isYou ? DdzArt.GOLD_PALE : DdzArt.CREAM);
        text.setTextAlign(Paint.Align.LEFT);
        // 你 / 上家 / 下家 as the name, role spelled out beside it.
        String name = isYou
                ? getResources().getString(R.string.ddz_you)
                : (seat == DdzGame.nextSeat(playerSeat)
                        ? getResources().getString(R.string.ddz_seat_next)
                        : getResources().getString(R.string.ddz_seat_prev));
        canvas.drawText(name, avatarX + avatarR + dp(8f), baseline - dp(3f), text);

        // Remaining cards, right after the name.
        text.setTextSize(dp(10f));
        text.setColor(DdzArt.CREAM_DIM);
        canvas.drawText(getResources().getString(R.string.ddz_left_count,
                game.cardsLeft(seat)),
                avatarX + avatarR + dp(8f) + dp(56f), baseline - dp(3f), text);

        text.setTextSize(dp(10f));
        text.setColor(DdzArt.CREAM_DIM);
        canvas.drawText(getResources().getString(isLandlord
                ? R.string.ddz_role_tag_landlord : R.string.ddz_role_tag_farmer),
                avatarX + avatarR + dp(8f), baseline - dp(17f), text);

        // A small fan of card backs beside the remaining count, so a seat that
        // kept many cards reads differently from one nearly out.
        int held = game.cardsLeft(seat);
        if (held > 0) {
            float backW = dp(9f);
            float backH = backW * 1.42f;
            float backX = avatarX + avatarR + dp(8f) + dp(100f);
            int shown = held >= 10 ? 4 : (held >= 5 ? 3 : (held >= 2 ? 2 : 1));
            for (int i = 0; i < shown; i++) {
                rect.set(backX + i * backW * 0.55f, baseline - backH / 2f - dp(4f),
                        backX + i * backW * 0.55f + backW, baseline + backH / 2f - dp(4f));
                fill.setColor(0xFF8E2C35);
                canvas.drawRoundRect(rect, dp(2.5f), dp(2.5f), fill);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeWidth(dp(0.7f));
                stroke.setColor(0x80EFC96E);
                canvas.drawRoundRect(rect, dp(2.5f), dp(2.5f), stroke);
                stroke.setStyle(Paint.Style.FILL);
            }
        }

        text.setTypeface(Ui.black());
        text.setTextSize(dp(17f));
        text.setTextAlign(Paint.Align.RIGHT);
        text.setColor(score > 0 ? DdzArt.WIN_GREEN : (score < 0 ? 0xFFE47461 : DdzArt.CREAM_DIM));
        canvas.drawText((score > 0 ? "+" : "") + score, right, baseline, text);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(null);
    }

    private void drawButton(Canvas canvas, RectF box, String label, boolean primary) {
        rect.set(box);
        if (primary) {
            fill.setShader(new LinearGradient(0f, box.top, 0f, box.bottom,
                    DdzArt.GOLD_PALE, DdzArt.GOLD_DEEP, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, dp(14f), dp(14f), fill);
            fill.setShader(null);
            text.setColor(0xFF3A2410);
            text.setTypeface(Ui.black());
        } else {
            fill.setColor(0x1AF7EBD2);
            canvas.drawRoundRect(rect, dp(14f), dp(14f), fill);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(1f));
            stroke.setColor(0x66EFC96E);
            canvas.drawRoundRect(rect, dp(14f), dp(14f), stroke);
            stroke.setStyle(Paint.Style.FILL);
            text.setColor(DdzArt.CREAM);
            text.setTypeface(Ui.medium());
        }
        text.setTextSize(dp(15f));
        canvas.drawText(label, box.centerX(), box.centerY() + dp(5f), text);
        text.setTypeface(null);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game == null) {
            return true;
        }
        // Ignore the first moment, otherwise the tap that ended the round
        // immediately triggers a control on the panel.
        if (SystemClock.uptimeMillis() - shownAt < 260) {
            return true;
        }
        if (event.getActionMasked() != MotionEvent.ACTION_UP) {
            return true;
        }
        float x = event.getX();
        float y = event.getY();
        if (primaryButton.contains(x, y)) {
            if (listener != null) {
                listener.onPlayAgain();
            }
            return true;
        }
        if (secondaryButton.contains(x, y)) {
            if (listener != null) {
                listener.onQuit();
            }
            return true;
        }
        return true;
    }
}
