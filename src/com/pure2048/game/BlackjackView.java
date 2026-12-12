package com.pure2048.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import com.pure2048.games.Blackjack;

import java.util.List;

/** Blackjack table: dealer hand on top, player hand at the bottom, chips in the middle. */
public final class BlackjackView extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF rect = new RectF();

    private Blackjack game;
    private Palette palette;

    public BlackjackView(Context context) {
        this(context, null);
    }

    public BlackjackView(Context context, AttributeSet attrs) {
        super(context, attrs);
        text.setTextAlign(Paint.Align.CENTER);
    }

    void setPalette(Palette palette) {
        this.palette = palette;
        invalidate();
    }

    void setGame(Blackjack game) {
        this.game = game;
        invalidate();
    }

    private float dp(float value) {
        return Ui.dp(getContext(), value);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (game == null || palette == null) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        float cw = Math.min(w * 0.15f, dp(56f));
        float ch = cw * 1.42f;
        // Vertical rhythm tuned against the real view height so labels never collide.
        float dealerY = h * 0.13f;
        float centreY = h * 0.42f;
        float playerY = h * 0.70f;

        // Dealer row.
        text.setTypeface(Ui.black());
        text.setTextSize(dp(13f));
        text.setColor(palette.textDim);
        canvas.drawText(getResources().getString(R.string.bj_dealer),
                w / 2f, dealerY - ch / 2f - dp(14f), text);
        drawHand(canvas, game.dealerCards(), w / 2f, dealerY, cw, ch, true);
        text.setTextSize(dp(15f));
        text.setColor(palette.text);
        canvas.drawText(dealerTotalText(), w / 2f, dealerY + ch + dp(26f), text);

        // Player row.
        text.setTextSize(dp(13f));
        text.setColor(palette.textDim);
        canvas.drawText(getResources().getString(R.string.bj_you),
                w / 2f, playerY - ch / 2f - dp(14f), text);
        drawHand(canvas, game.playerCards(), w / 2f, playerY, cw, ch, false);
        text.setTextSize(dp(15f));
        text.setColor(palette.text);
        canvas.drawText(playerTotalText(), w / 2f, playerY + ch + dp(26f), text);

        // Centre: chips, bet and the last outcome.
        float cy = centreY;
        text.setTextSize(dp(17f));
        text.setColor(palette.text);
        canvas.drawText(getResources().getString(R.string.bj_chips, game.chips()),
                w / 2f, cy, text);
        text.setTextSize(dp(14f));
        text.setColor(palette.textDim);
        canvas.drawText(getResources().getString(R.string.bj_bet, game.bet()),
                w / 2f, cy + dp(24f), text);
        if (game.phase() == Blackjack.Phase.RESULT) {
            text.setTextSize(dp(20f));
            text.setTypeface(Ui.black());
            text.setColor(outcomeColor());
            canvas.drawText(outcomeText(), w / 2f, cy + dp(74f), text);
        }
    }

    private void drawHand(Canvas canvas, List<Integer> cards, float cx, float cy,
                          float cw, float ch, boolean hideSecond) {
        if (cards.isEmpty()) {
            // Placeholder outlines so the table is not empty before the deal.
            for (int i = 0; i < 2; i++) {
                float left = cx + (i - 0.5f) * cw * 1.1f - cw / 2f;
                rect.set(left, cy, left + cw, cy + ch);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeWidth(dp(1.2f));
                stroke.setColor(palette.dark ? 0x33FFFFFF : 0x22000000);
                canvas.drawRoundRect(rect, dp(7f), dp(7f), stroke);
            }
            stroke.setStyle(Paint.Style.FILL);
            return;
        }
        float spacing = cw * (cards.size() > 3 ? 0.42f : 0.72f);
        float total = spacing * (cards.size() - 1) + cw;
        float startX = cx - total / 2f;
        for (int i = 0; i < cards.size(); i++) {
            boolean faceDown = hideSecond && i == 1
                    && game.phase() == Blackjack.Phase.PLAYING;
            drawCard(canvas, cards.get(i), startX + i * spacing, cy, cw, ch, !faceDown);
        }
    }

    private void drawCard(Canvas canvas, int card, float left, float top,
                         float cw, float ch, boolean faceUp) {
        rect.set(left, top, left + cw, top + ch);
        if (!faceUp) {
            fill.setColor(0xFF7A6A58);
            canvas.drawRoundRect(rect, dp(7f), dp(7f), fill);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(1f));
            stroke.setColor(0x55FFFFFF);
            canvas.drawRoundRect(rect, dp(7f), dp(7f), stroke);
            stroke.setStyle(Paint.Style.FILL);
            return;
        }
        rect.set(left + dp(1f), top + dp(2f), left + cw + dp(1f), top + ch + dp(2f));
        fill.setColor(0x14000000);
        canvas.drawRoundRect(rect, dp(7f), dp(7f), fill);

        rect.set(left, top, left + cw, top + ch);
        fill.setColor(0xFFFFFFFF);
        canvas.drawRoundRect(rect, dp(7f), dp(7f), fill);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(1.2f));
        stroke.setColor(0xFFCFC7B8);
        canvas.drawRoundRect(rect, dp(7f), dp(7f), stroke);
        stroke.setStyle(Paint.Style.FILL);

        boolean red = isRedSuit(card);
        text.setColor(red ? 0xFFD0402F : 0xFF2A2A2A);
        text.setTypeface(Ui.black());
        String rank = rankText(card);
        text.setTextSize(cw * (rank.length() > 1 ? 0.26f : 0.34f));
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(rank, left + cw * 0.10f, top + ch * 0.30f, text);
        text.setTextSize(cw * 0.30f);
        canvas.drawText(suitText(card), left + cw * 0.10f, top + ch * 0.62f, text);
        text.setTextAlign(Paint.Align.CENTER);
    }

    private String dealerTotalText() {
        if (game.dealerCards().isEmpty()) {
            return "";
        }
        if (game.phase() == Blackjack.Phase.PLAYING) {
            return getResources().getString(R.string.bj_total, game.dealerVisibleValue())
                    + " + ?";
        }
        return getResources().getString(R.string.bj_total, game.dealerValue());
    }

    private String playerTotalText() {
        if (game.playerCards().isEmpty()) {
            return "";
        }
        String base = getResources().getString(R.string.bj_total, game.playerValue());
        if (Blackjack.isSoft(game.playerCards()) && game.playerValue() <= 21) {
            return base + "  (" + getResources().getString(R.string.bj_soft) + ")";
        }
        return base;
    }

    private String outcomeText() {
        switch (game.outcome()) {
            case BLACKJACK: return getResources().getString(R.string.bj_blackjack);
            case WIN: return getResources().getString(R.string.bj_win);
            case PUSH: return getResources().getString(R.string.bj_push);
            case BUST: return getResources().getString(R.string.bj_bust);
            default: return getResources().getString(R.string.bj_lose);
        }
    }

    private int outcomeColor() {
        switch (game.outcome()) {
            case BLACKJACK:
            case WIN:
                return 0xFF3F8F5F;
            case PUSH:
                return palette.textDim;
            default:
                return 0xFFC0503F;
        }
    }

    private static boolean isRedSuit(int card) {
        int suit = Blackjack.suitOf(card);
        return suit == 1 || suit == 2;
    }

    static String rankText(int card) {
        int rank = Blackjack.rankOf(card);
        switch (rank) {
            case 1: return "A";
            case 11: return "J";
            case 12: return "Q";
            case 13: return "K";
            default: return String.valueOf(rank);
        }
    }

    static String suitText(int card) {
        switch (Blackjack.suitOf(card)) {
            case 0: return "\u2660";
            case 1: return "\u2665";
            case 2: return "\u2666";
            default: return "\u2663";
        }
    }
}
