package com.pure2048.games.ddz;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Human-style Doudizhu AI. It does not try to be optimal; it tries to play the
 * way an experienced player does:
 *
 * <ul>
 *   <li>leads from the bottom of the hand, never opening with a 2 or a joker
 *       while a cheaper lead exists;</li>
 *   <li>keeps pairs, triples and bombs intact when leading, so it does not
 *       strand a card by pulling one copy out of a group;</li>
 *   <li>answers with the cheapest sufficient card instead of overbidding;</li>
 *   <li>saves bombs and the rocket until an opponent is nearly out, a finish is
 *       within reach, or nothing else beats the table;</li>
 *   <li>farmers do not fight their own teammate;</li>
 *   <li>holds back a big card now and then, the way people do, instead of
 *       always spending it.</li>
 * </ul>
 *
 * <p>Two levels share this core: {@link #LEVEL_EASY} adds more randomness and
 * hesitation, {@link #LEVEL_HARD} plays the structure rules strictly.
 */
public final class DdzSimpleAI {

    public static final int LEVEL_EASY = 0;
    public static final int LEVEL_HARD = 1;

    /** Rank buckets: 0..12 = 3..2 (2 shares the top), jokers sit above. */
    private static final int RANKS = 15;

    private final Random random;
    private int level = LEVEL_EASY;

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

    public void setLevel(int level) {
        this.level = level == LEVEL_HARD ? LEVEL_HARD : LEVEL_EASY;
    }

    public int level() {
        return level;
    }

    /** Picks a move for the seat that is on turn. */
    public int[] chooseMove(DdzGame game, int position) {
        List<int[]> actions = game.legalActions(position);
        if (actions.isEmpty()) {
            return new int[0];
        }
        if (game.lastPlay() == null) {
            return chooseLeading(game, position, actions);
        }
        return chooseFollowing(game, position, actions);
    }

    // ------------------------------------------------------------- leading

    private int[] chooseLeading(DdzGame game, int position, List<int[]> actions) {
        int handSize = game.cardsLeft(position);
        int[] hand = game.hand(position);
        int[] handCounts = rankCounts(hand);

        // A play that empties the hand ends the round on the spot.
        for (int[] action : actions) {
            if (action.length > 0 && action.length == handSize
                    && typeOf(action) != SellType.ILLEGAL) {
                return action;
            }
        }

        double breakWeight = level == LEVEL_HARD ? 8.0 : 3.0;
        int nearestEnemy = nearestEnemyCards(game, position);
        int[] best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int[] action : actions) {
            if (action.length == 0) {
                continue;
            }
            SellType type = typeOf(action);
            if (type == SellType.ILLEGAL) {
                continue;
            }
            int[] playCounts = playRankCounts(action);
            int breaks = breakCost(handCounts, playCounts);

            double score = action.length * 1.2;
            score -= breaks * breakWeight;
            // Big cards are for control, not for opening; the closer the hand is
            // to finishing, the more willing a player is to lead one.
            double rankWeight = handSize > 8 ? 0.9 : 0.45;
            score -= highestRank(action) * rankWeight;

            if (isBombLike(type)) {
                score -= handSize > 4 ? 500 : 30;
            }
            if (isConstructed(type)) {
                // Straights and planes shed many cards and are meant to be led.
                score += 5.0;
            }
            // Lead from the low end: never put a 2 or a joker on the table while
            // any cheaper opening exists, the way a real player does.
            if (highestRank(action) >= 17 && handSize > 2) {
                score -= 200;
            } else if (highestRank(action) >= 15 && handSize > 2) {
                score -= 25;
            }
            if (leavesOneCombo(hand, action)) {
                score += level == LEVEL_HARD ? 90 : 30;
            }
            if (nearestEnemy <= 2) {
                // Never hand a nearly-out opponent a cheap single to shed.
                if (action.length >= 2) {
                    score += 35;
                }
                if (type == SellType.SINGLE && highestRank(action) >= 15) {
                    score += 25;
                }
            }
            score += level == LEVEL_HARD
                    ? random.nextDouble() * 1.5
                    : random.nextDouble() * 9.0;
            if (score > bestScore) {
                bestScore = score;
                best = action;
            }
        }
        return best == null ? actions.get(0) : best;
    }

    // ----------------------------------------------------------- following

    private int[] chooseFollowing(DdzGame game, int position, List<int[]> actions) {
        int lastPos = game.lastPlayPosition();
        int handSize = game.cardsLeft(position);
        int[] hand = game.hand(position);

        // A farmer never spends cards to beat its teammate; finishing the hand
        // outright is the only exception.
        if (isFarmer(game, position) && isFarmer(game, lastPos) && lastPos != position) {
            for (int[] action : actions) {
                if (action.length > 0 && action.length == handSize
                        && typeOf(action) != SellType.ILLEGAL) {
                    return action;
                }
            }
            return new int[0];
        }

        // Winning the round beats every other consideration.
        for (int[] action : actions) {
            if (action.length > 0 && action.length == handSize
                    && typeOf(action) != SellType.ILLEGAL) {
                return action;
            }
        }

        int[] handCounts = rankCounts(hand);
        int nearestEnemy = nearestEnemyCards(game, position);

        int[] best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        boolean bestIsBomb = false;
        for (int[] action : actions) {
            if (action.length == 0) {
                continue;
            }
            SellType type = typeOf(action);
            if (type == SellType.ILLEGAL) {
                continue;
            }
            boolean bomb = isBombLike(type);
            int[] playCounts = playRankCounts(action);
            int breaks = breakCost(handCounts, playCounts);

            // A single answer is about cost first; structure only breaks ties.
            // Cracking a pair with the low card is exactly what people do.
            double cost = highestRank(action) * 5.0;
            if (type == SellType.SINGLE && breaks > 0) {
                cost += 0.5;
            } else {
                cost += breaks * 1.2;
            }
            double score = 100.0 - cost;
            if (leavesOneCombo(hand, action)) {
                score += level == LEVEL_HARD ? 55 : 15;
            }
            if (bomb) {
                // Bombs are valuable: spend one only to stop a nearly-out
                // opponent, to win, or when the rest of the hand can follow up.
                boolean worth = nearestEnemy <= 2
                        || leavesOneCombo(hand, action) && handSize <= 8;
                score -= worth ? 60 : 420;
            }
            if (nearestEnemy <= 2) {
                score += 70;
            }
            score += level == LEVEL_HARD
                    ? random.nextDouble() * 2.0
                    : random.nextDouble() * 10.0;
            if (score > bestScore) {
                bestScore = score;
                best = action;
                bestIsBomb = bomb;
            }
        }
        if (best == null || bestScore < -200) {
            // Every option was a bomb that is not worth spending: hold it.
            return new int[0];
        }

        // Human hesitation: holding the big cards back is normal, but never
        // when an opponent is about to go out.
        if (level == LEVEL_HARD && nearestEnemy > 3) {
            int top = highestRank(best);
            if (!bestIsBomb) {
                double passChance = 0.0;
                if (top >= 15 && handSize >= 9) {
                    passChance = 0.30;
                }
                int breaks = breakCost(handCounts, playRankCounts(best));
                if (level == LEVEL_HARD && breaks >= 10) {
                    passChance = Math.max(passChance, 0.22);
                }
                if (random.nextDouble() < passChance) {
                    return new int[0];
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------- analysis

    private static int[] rankCounts(int[] hand) {
        int[] counts = new int[RANKS];
        for (int card : hand) {
            counts[DdzGame.rankIndex(card)]++;
        }
        return counts;
    }

    private static int[] playRankCounts(int[] play) {
        int[] counts = new int[RANKS];
        for (int card : play) {
            counts[DdzGame.rankIndex(card)]++;
        }
        return counts;
    }

    /**
     * How much structure the play destroys: pulling one copy out of a pair,
     * triple or bomb strands the rest. Leading a whole group costs nothing.
     */
    private static int breakCost(int[] handCounts, int[] playCounts) {
        int cost = 0;
        for (int rank = 0; rank < RANKS; rank++) {
            int used = playCounts[rank];
            if (used <= 0) {
                continue;
            }
            int total = handCounts[rank];
            int left = total - used;
            if (left <= 0 || total <= 1) {
                continue;
            }
            if (total >= 4) {
                cost += 40;
            } else if (total == 3) {
                cost += 10;
            } else if (total == 2) {
                cost += 6;
            }
        }
        return cost;
    }

    /** True when the cards left after this play form one legal combination. */
    private static boolean leavesOneCombo(int[] hand, int[] play) {
        int[] left = hand.clone();
        for (int card : play) {
            for (int i = 0; i < left.length; i++) {
                if (left[i] == card) {
                    left[i] = -1;
                    break;
                }
            }
        }
        int count = 0;
        for (int card : left) {
            if (card >= 0) {
                count++;
            }
        }
        if (count == 0) {
            return true;
        }
        if (count < 2) {
            return false;
        }
        int[] rest = new int[count];
        int out = 0;
        for (int card : left) {
            if (card >= 0) {
                rest[out++] = card;
            }
        }
        return DdzGame.comboType(rest) != SellType.ILLEGAL;
    }

    /** Cards held by the nearest seat that is not on our side. */
    private static int nearestEnemyCards(DdzGame game, int position) {
        int best = Integer.MAX_VALUE;
        for (int seat = 0; seat < 3; seat++) {
            if (seat == position || sameSide(game, seat, position)) {
                continue;
            }
            best = Math.min(best, game.cardsLeft(seat));
        }
        return best == Integer.MAX_VALUE ? 17 : best;
    }

    private static boolean sameSide(DdzGame game, int a, int b) {
        return isFarmer(game, a) && isFarmer(game, b) && a != b;
    }

    /** A seat is a farmer when it is not the landlord. */
    public static boolean isFarmer(DdzGame game, int position) {
        return position != game.landlordPosition();
    }

    // -------------------------------------------------------------- helpers

    public static SellType typeOf(int[] action) {
        if (action == null || action.length == 0) {
            return SellType.ILLEGAL;
        }
        return PokerHelper.checkPokerType(DdzGame.toPokers(action)).getSellType();
    }

    public static int highestRank(int[] action) {
        int best = 0;
        for (int card : action) {
            best = Math.max(best, DdzGame.rank(card));
        }
        return best;
    }

    private static boolean isBombLike(SellType type) {
        return type == SellType.BOMB || type == SellType.KING_BOMB;
    }

    /** Straights, pair runs and planes: multi-card constructed combinations. */
    private static boolean isConstructed(SellType type) {
        return type == SellType.SINGLE_STRAIGHT || type == SellType.DOUBLE_STRAIGHT
                || type == SellType.THREE_STRAIGHT || type == SellType.FOUR_STRAIGHT
                || type == SellType.THREE_STRAIGHT_WITH_SINGLE
                || type == SellType.THREE_STRAIGHT_WITH_DOUBLE
                || type == SellType.FOUR_STRAIGHT_WITH_SINGLE
                || type == SellType.FOUR_STRAIGHT_WITH_DOUBLE;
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
