package com.pure2048.games.ddz;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Rule-based AI for the "easy" mode, tuned to feel like a casual human player
 * rather than an optimiser:
 *
 * <ul>
 *   <li>keeps bombs and rocket pairs back until they matter;</li>
 *   <li>does not beat a farmer teammate's play (farmers cooperate);</li>
 *   <li>prefers shedding several cards at once when leading;</li>
 *   <li>occasionally passes even when it could play, like a real player holding
 *       back a card.</li>
 * </ul>
 *
 * <p>Everything is heuristic on purpose: the "expert" mode uses DouZero instead.
 */
public final class DdzSimpleAI {

    private final Random random;

    public DdzSimpleAI() {
        this(System.nanoTime());
    }

    public DdzSimpleAI(long seed) {
        this.random = new Random(seed);
    }

    /** Uniform random in [0,1), used by the UI to vary AI think time. */
    public float nextUnit() {
        return random.nextFloat();
    }

    /** Picks a move for the seat that is on turn. */
    public int[] chooseMove(DdzGame game, int position) {
        List<int[]> actions = game.legalActions(position);
        if (actions.isEmpty()) {
            return new int[0];
        }
        boolean leading = game.lastPlay() == null;
        if (leading) {
            return chooseLeading(game, position, actions);
        }
        return chooseFollowing(game, position, actions);
    }

    // ------------------------------------------------------------- leading

    private int[] chooseLeading(DdzGame game, int position, List<int[]> actions) {
        int handSize = game.cardsLeft(position);
        // A finishing move always gets played.
        for (int[] action : actions) {
            if (action.length == handSize) {
                return action;
            }
        }
        // Rank candidates: shed many cards, avoid bombs, avoid breaking pairs.
        int[] best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int[] action : actions) {
            if (action.length == 0) {
                continue;
            }
            double score = scoreLeading(game, position, action);
            if (score > bestScore) {
                bestScore = score;
                best = action;
            }
        }
        return best == null ? actions.get(0) : best;
    }

    private double scoreLeading(DdzGame game, int position, int[] action) {
        int size = action.length;
        SellType type = typeOf(action);
        double score = size * 2.0;
        // Keep the big guns for later, unless the hand is nearly done.
        if (type == SellType.KING_BOMB) {
            score -= game.cardsLeft(position) > 6 ? 40 : 6;
        } else if (type == SellType.BOMB) {
            score -= game.cardsLeft(position) > 6 ? 25 : 4;
        }
        // Leading with the biggest card in hand is wasteful.
        score -= highestRank(action) * 0.35;
        // Small random jitter makes the AI feel less robotic.
        score += random.nextDouble() * 1.5;
        return score;
    }

    // ----------------------------------------------------------- following

    private int[] chooseFollowing(DdzGame game, int position, List<int[]> actions) {
        int lastPos = game.lastPlayPosition();
        // Farmers must not fight their own teammate.
        if (isFarmer(game, position) && isFarmer(game, lastPos)) {
            return new int[0];
        }

        int handSize = game.cardsLeft(position);
        int opponentLeft = opponentCardsLeft(game, position);

        int[] best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int[] action : actions) {
            if (action.length == 0) {
                continue;
            }
            // Winning the hand beats any other consideration.
            if (action.length == handSize) {
                return action;
            }
            SellType type = typeOf(action);
            double score = 10.0 - highestRank(action) * 0.25;
            if (type == SellType.KING_BOMB) {
                score -= opponentLeft <= 2 ? 2 : 30;
            } else if (type == SellType.BOMB) {
                score -= opponentLeft <= 2 ? 1 : 20;
            }
            score += random.nextDouble() * 2.0;
            if (score > bestScore) {
                bestScore = score;
                best = action;
            }
        }
        if (best == null) {
            return new int[0];
        }
        // Human-like hesitation: with a big hand and a costly reply, sometimes hold back.
        if (handSize >= 8 && !isBombReply(best) && random.nextDouble() < 0.18) {
            return new int[0];
        }
        return best;
    }

    private static boolean isBombReply(int[] action) {
        SellType type = typeOf(action);
        return type == SellType.BOMB || type == SellType.KING_BOMB;
    }

    /** Cards held by the seat that is not this player and not its teammate. */
    private static int opponentCardsLeft(DdzGame game, int position) {
        int total = 0;
        for (int seat = 0; seat < 3; seat++) {
            if (seat == position || sameSide(game, seat, position)) {
                continue;
            }
            total += game.cardsLeft(seat);
        }
        return total;
    }

    private static boolean sameSide(DdzGame game, int a, int b) {
        return isFarmer(game, a) && isFarmer(game, b) && a != b;
    }

    /** A seat is a farmer when it is not the landlord. */
    public static boolean isFarmer(DdzGame game, int position) {
        return position != game.landlordPosition();
    }

    // -------------------------------------------------------------- helpers

    static SellType typeOf(int[] action) {
        if (action == null || action.length == 0) {
            return SellType.ILLEGAL;
        }
        return PokerHelper.checkPokerType(DdzGame.toPokers(action)).getSellType();
    }

    static int highestRank(int[] action) {
        int best = 0;
        for (int card : action) {
            best = Math.max(best, DdzGame.rank(card));
        }
        return best;
    }

    /** All legal plays as readable card ids, for debugging and tests. */
    public static List<int[]> sortedByRank(List<int[]> actions) {
        List<int[]> copy = new ArrayList<int[]>(actions);
        java.util.Collections.sort(copy, new java.util.Comparator<int[]>() {
            @Override
            public int compare(int[] a, int[] b) {
                return highestRank(a) - highestRank(b);
            }
        });
        return copy;
    }
}
