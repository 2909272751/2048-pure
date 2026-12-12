package com.pure2048.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Blackjack (21点) engine: player against the dealer, standard casino rules.
 *
 * <p>Rules implemented: four-deck shoe, dealer draws to 17 and stands, blackjack
 * pays 3:2, double down allowed on the first two cards, push returns the bet.
 * Chips are tracked here so the UI only has to render them.
 */
public final class Blackjack {

    public enum Phase {
        BETTING, PLAYING, RESULT
    }

    public enum Outcome {
        NONE, WIN, LOSE, PUSH, BLACKJACK, BUST
    }

    public static final int DECKS = 4;
    public static final int START_CHIPS = 1000;
    public static final int MIN_BET = 10;

    private final Random random;
    private final List<Integer> shoe = new ArrayList<Integer>();
    private final List<Integer> player = new ArrayList<Integer>();
    private final List<Integer> dealer = new ArrayList<Integer>();

    private Phase phase = Phase.BETTING;
    private Outcome outcome = Outcome.NONE;
    private int chips;
    private int bet = MIN_BET;
    private boolean doubled;
    private int netChange;

    public Blackjack() {
        this(START_CHIPS, System.nanoTime());
    }

    public Blackjack(int chips, long seed) {
        this.random = new Random(seed);
        this.chips = Math.max(0, chips);
        buildShoe();
    }

    private void buildShoe() {
        shoe.clear();
        for (int d = 0; d < DECKS; d++) {
            for (int rank = 1; rank <= 13; rank++) {
                for (int suit = 0; suit < 4; suit++) {
                    shoe.add((rank - 1) * 4 + suit);
                }
            }
        }
        Collections.shuffle(shoe, random);
    }

    // ------------------------------------------------------------ state

    public Phase phase() {
        return phase;
    }

    public Outcome outcome() {
        return outcome;
    }

    public int chips() {
        return chips;
    }

    public int bet() {
        return bet;
    }

    /** Net chips gained or lost on the last settled round. */
    public int lastNetChange() {
        return netChange;
    }

    public List<Integer> playerCards() {
        return Collections.unmodifiableList(player);
    }

    public List<Integer> dealerCards() {
        return Collections.unmodifiableList(dealer);
    }

    public int playerValue() {
        return handValue(player);
    }

    public int dealerValue() {
        return handValue(dealer);
    }

    /** Dealer value as the player may see it: only the face-up card while playing. */
    public int dealerVisibleValue() {
        if (phase == Phase.PLAYING && dealer.size() > 0) {
            return handValue(dealer.subList(0, 1));
        }
        return handValue(dealer);
    }

    public boolean canDouble() {
        return phase == Phase.PLAYING && player.size() == 2 && chips >= bet;
    }

    // ------------------------------------------------------------- play

    /** Changes the bet while betting is open. */
    public boolean setBet(int amount) {
        if (phase != Phase.BETTING) {
            return false;
        }
        int clamped = Math.max(MIN_BET, Math.min(chips, amount));
        if (clamped <= 0) {
            return false;
        }
        bet = clamped;
        return true;
    }

    /** Starts a round, taking the bet out of the chip stack. */
    public boolean deal() {
        if (phase != Phase.BETTING || bet <= 0 || bet > chips) {
            return false;
        }
        if (shoe.size() < 20) {
            buildShoe();
        }
        chips -= bet;
        doubled = false;
        netChange = 0;
        outcome = Outcome.NONE;
        player.clear();
        dealer.clear();
        player.add(draw());
        dealer.add(draw());
        player.add(draw());
        dealer.add(draw());

        if (handValue(player) == 21 || handValue(dealer) == 21) {
            // Natural blackjack resolves immediately.
            settle();
            return true;
        }
        phase = Phase.PLAYING;
        return true;
    }

    public boolean hit() {
        if (phase != Phase.PLAYING) {
            return false;
        }
        player.add(draw());
        if (handValue(player) > 21) {
            settle();
        }
        return true;
    }

    public boolean stand() {
        if (phase != Phase.PLAYING) {
            return false;
        }
        phase = Phase.RESULT;
        // Dealer draws to 17 and stands.
        while (handValue(dealer) < 17) {
            dealer.add(draw());
        }
        settle();
        return true;
    }

    /** Doubles the bet and takes exactly one more card. */
    public boolean doubleDown() {
        if (!canDouble()) {
            return false;
        }
        chips -= bet;
        bet *= 2;
        doubled = true;
        player.add(draw());
        if (handValue(player) > 21) {
            settle();
            return true;
        }
        phase = Phase.RESULT;
        while (handValue(dealer) < 17) {
            dealer.add(draw());
        }
        settle();
        return true;
    }

    /** Clears the table for the next round. */
    public void nextRound() {
        if (phase != Phase.RESULT) {
            return;
        }
        player.clear();
        dealer.clear();
        doubled = false;
        outcome = Outcome.NONE;
        phase = Phase.BETTING;
        if (chips < MIN_BET) {
            chips = START_CHIPS;
        }
        bet = Math.min(bet, chips);
        if (bet < MIN_BET) {
            bet = Math.min(MIN_BET, chips);
        }
    }

    private int draw() {
        if (shoe.isEmpty()) {
            buildShoe();
        }
        return shoe.remove(shoe.size() - 1);
    }

    // ----------------------------------------------------------- scoring

    private static void settleInternal() {
        // placeholder kept for readability of the settle flow
    }

    private void settle() {
        phase = Phase.RESULT;
        int pv = handValue(player);
        int dv = handValue(dealer);
        boolean playerNatural = player.size() == 2 && pv == 21;
        boolean dealerNatural = dealer.size() == 2 && dv == 21;

        if (pv > 21) {
            outcome = Outcome.BUST;
            netChange = -bet;
            return;
        }
        if (playerNatural && dealerNatural) {
            outcome = Outcome.PUSH;
            chips += bet;
            netChange = 0;
            return;
        }
        if (playerNatural) {
            outcome = Outcome.BLACKJACK;
            int win = bet + (bet * 3) / 2;
            chips += win;
            netChange = win - bet;
            return;
        }
        if (dealerNatural) {
            outcome = Outcome.LOSE;
            netChange = -bet;
            return;
        }
        if (dv > 21 || pv > dv) {
            outcome = Outcome.WIN;
            chips += bet * 2;
            netChange = bet;
            return;
        }
        if (pv == dv) {
            outcome = Outcome.PUSH;
            chips += bet;
            netChange = 0;
            return;
        }
        outcome = Outcome.LOSE;
        netChange = -bet;
    }

    // ------------------------------------------------------------ helpers

    /** Blackjack hand total, counting aces as 11 only while that does not bust. */
    public static int handValue(List<Integer> cards) {
        int total = 0;
        int aces = 0;
        for (int card : cards) {
            int rank = rankOf(card);
            if (rank == 1) {
                aces++;
                total += 11;
            } else if (rank >= 10) {
                total += 10;
            } else {
                total += rank;
            }
        }
        while (total > 21 && aces > 0) {
            total -= 10;
            aces--;
        }
        return total;
    }

    public static int rankOf(int card) {
        return card / 4 + 1;
    }

    public static int suitOf(int card) {
        return card % 4;
    }

    /** Cards are "soft" when an ace can still be counted as 11 without busting. */
    public static boolean isSoft(List<Integer> cards) {
        int hard = 0;
        int aces = 0;
        for (int card : cards) {
            int rank = rankOf(card);
            if (rank == 1) {
                aces++;
                hard += 1;
            } else if (rank >= 10) {
                hard += 10;
            } else {
                hard += rank;
            }
        }
        // One ace may be promoted from 1 to 11 while staying at or under 21.
        return aces > 0 && hard + 10 <= 21;
    }

}
