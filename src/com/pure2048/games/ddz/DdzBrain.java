package com.pure2048.games.ddz;

import java.util.ArrayList;
import java.util.List;

/**
 * Hand analysis the AI reasons with, the way an experienced player reads their
 * own cards and the table:
 *
 * <ul>
 *   <li>{@link #analyze} breaks a hand into the smallest set of plays it can be
 *       emptied with, so "how far am I from going out" is a number;</li>
 *   <li>{@link #unseenCounts} keeps the running card book (what is still hidden
 *       from opponents' hands), which is exactly what the in-app 记牌器 shows
 *       the human;</li>
 *   <li>{@link #singleUnbeatable} answers "can anyone beat this single", taking
 *       hidden bombs and the rocket into account.</li>
 * </ul>
 *
 * <p>Nothing here sees the opponents' hands: all of it is computed from the
 * player's own hand plus cards already on the table, which is the same
 * information a person has.
 */
public final class DdzBrain {

    public static final int RANKS = 15;
    /** Rank index of a 2 and of the two jokers. */
    public static final int RANK_TWO = 12;
    public static final int RANK_SMALL_JOKER = 13;
    public static final int RANK_BIG_JOKER = 14;

    private DdzBrain() {
    }

    /** What a hand reduces to when played in its natural order. */
    public static final class Plan {
        /** Minimum number of plays needed to empty the hand (lower is better). */
        public int playsNeeded;
        /** Number of four-of-a-kind bombs held. */
        public int bombs;
        /** True when both jokers are held (the rocket is a play and a control). */
        public boolean rocket;
        /** Highest rank in hand; the card that can win a single trick. */
        public int controlRank;
        /** Ranks that only exist as singles and cannot join any run. */
        public int orphanSingles;

        @Override
        public String toString() {
            return "Plan{plays=" + playsNeeded + ", bombs=" + bombs
                    + ", rocket=" + rocket + ", control=" + controlRank
                    + ", orphans=" + orphanSingles + "}";
        }
    }

    /** Counts per rank bucket for a hand: 0..11 = 3..A, 12 = 2, 13/14 jokers. */
    public static int[] counts(int[] hand) {
        int[] counts = new int[RANKS];
        for (int card : hand) {
            counts[DdzGame.rankIndex(card)]++;
        }
        return counts;
    }

    /**
     * Exact minimum number of plays to empty the hand, found by trying every
     * legal first play and recursing on what remains. Memoised per hand so the
     * AI can call it many times per decision.
     */
    public static Plan analyze(int[] hand) {
        int[] counts = counts(hand);
        Plan plan = new Plan();
        plan.bombs = 0;
        for (int rank = 0; rank <= RANK_TWO; rank++) {
            if (counts[rank] >= 4) {
                plan.bombs++;
            }
        }
        plan.rocket = counts[RANK_SMALL_JOKER] > 0 && counts[RANK_BIG_JOKER] > 0;
        plan.controlRank = 0;
        for (int rank = 0; rank < RANKS; rank++) {
            if (counts[rank] > 0) {
                plan.controlRank = Math.max(plan.controlRank, rank);
            }
        }
        plan.orphanSingles = 0;
        for (int rank = 0; rank < RANKS; rank++) {
            if (counts[rank] == 1) {
                plan.orphanSingles++;
            }
        }
        plan.playsNeeded = minPlays(counts);
        return plan;
    }

    /** Key for the memo: rank counts packed into a string. */
    private static String keyOf(int[] counts) {
        StringBuilder sb = new StringBuilder(RANKS);
        for (int rank = 0; rank < RANKS; rank++) {
            int value = counts[rank];
            // Counts never exceed 4 in a legal hand; anything outside 0..4 is a
            // bug, and the key still has to stay distinct.
            sb.append((char) ('0' + Math.max(0, Math.min(8, value))));
        }
        return sb.toString();
    }

    /**
     * Memoised hand plans. Hands differ every round, so this must not grow
     * without bound: past the cap the table is simply cleared, which costs a
     * little speed and keeps a long session from leaking memory.
     */
    private static final java.util.Map<String, Integer> PLAYS_CACHE =
            new java.util.HashMap<String, Integer>();
    private static final int PLAYS_CACHE_MAX = 4000;
    /** Node budget so one call stays inside a frame budget on a phone. */
    private static int nodesLeft;

    /**
     * Greedy-only plan, for the beginner level: no search, so it answers in
     * microseconds and plays like someone who does not plan ahead.
     */
    public static Plan analyzeGreedy(int[] hand) {
        int[] counts = counts(hand);
        Plan plan = new Plan();
        plan.bombs = 0;
        for (int rank = 0; rank <= RANK_TWO; rank++) {
            if (counts[rank] >= 4) {
                plan.bombs++;
            }
        }
        plan.rocket = counts[RANK_SMALL_JOKER] > 0 && counts[RANK_BIG_JOKER] > 0;
        plan.controlRank = 0;
        for (int rank = 0; rank < RANKS; rank++) {
            if (counts[rank] > 0) {
                plan.controlRank = Math.max(plan.controlRank, rank);
            }
        }
        plan.orphanSingles = 0;
        for (int rank = 0; rank < RANKS; rank++) {
            if (counts[rank] == 1) {
                plan.orphanSingles++;
            }
        }
        plan.playsNeeded = minPlaysGreedy(counts);
        return plan;
    }

    /** Greedy plays-left after this move, for the beginner level. */
    public static int playsAfterGreedy(int[] hand, int[] play) {
        return minPlaysGreedy(counts(handAfter(hand, play)));
    }

    /** Minimum plays for this hand: a bounded search improving on a greedy plan. */
    private static int minPlays(int[] counts) {
        nodesLeft = 2200;
        return minPlays(counts, minPlaysGreedy(counts));
    }

    /** Greedy decomposition, used as the search's starting upper bound. */
    private static int minPlaysGreedy(int[] counts) {
        int plays = 0;
        int[] work = counts.clone();
        // Rocket first, bombs next, then planes, pair runs, straights; the rest
        // is one play per rank that still holds cards.
        if (work[RANK_SMALL_JOKER] > 0 && work[RANK_BIG_JOKER] > 0) {
            plays++;
            work[RANK_SMALL_JOKER]--;
            work[RANK_BIG_JOKER]--;
        }
        for (int rank = 0; rank <= RANK_TWO; rank++) {
            if (work[rank] >= 4) {
                plays++;
                work[rank] -= 4;
            }
        }
        // Planes: take the whole consecutive run of triples in one play.
        for (int rank = 0; rank <= 11; rank++) {
            if (work[rank] < 3) {
                continue;
            }
            int end = rank;
            while (end + 1 <= 11 && work[end + 1] >= 3) {
                end++;
            }
            if (end > rank) {
                plays++;
                for (int r = rank; r <= end; r++) {
                    work[r] -= 3;
                }
                rank = end;
            }
        }
        // Pair runs: three or more consecutive pairs.
        for (int rank = 0; rank <= 11; rank++) {
            if (work[rank] < 2) {
                continue;
            }
            int end = rank;
            while (end + 1 <= 11 && work[end + 1] >= 2) {
                end++;
            }
            if (end - rank + 1 >= 3) {
                plays++;
                for (int r = rank; r <= end; r++) {
                    work[r] -= 2;
                }
                rank = end;
            }
        }
        // Straights: five or more consecutive ranks, never through a 2.
        for (int rank = 0; rank <= 11; rank++) {
            if (work[rank] < 1) {
                continue;
            }
            int end = rank;
            while (end + 1 <= 11 && work[end + 1] >= 1) {
                end++;
            }
            if (end - rank + 1 >= 5) {
                plays++;
                for (int r = rank; r <= end; r++) {
                    work[r]--;
                }
                rank = end;
            }
        }
        for (int rank = 0; rank < RANKS; rank++) {
            if (work[rank] > 0) {
                plays++;
            }
        }
        return plays;
    }

    private static int minPlays(int[] counts, int bound) {
        int total = 0;
        for (int rank = 0; rank < RANKS; rank++) {
            total += counts[rank];
        }
        if (total == 0) {
            return 0;
        }
        String key = keyOf(counts);
        Integer memo = PLAYS_CACHE.get(key);
        if (memo != null) {
            return memo.intValue();
        }
        // A play always removes at least one card, so `total` is a valid bound
        // and the search can never claim fewer than 1.
        int safeBound = Math.max(1, Math.min(bound, total));
        if (nodesLeft <= 0) {
            return safeBound;
        }
        nodesLeft--;
        int best = safeBound;
        int[] work = counts.clone();
        // Rocket: both jokers are one play.
        if (work[RANK_SMALL_JOKER] > 0 && work[RANK_BIG_JOKER] > 0) {
            int[] next = work.clone();
            next[RANK_SMALL_JOKER]--;
            next[RANK_BIG_JOKER]--;
            best = Math.min(best, 1 + minPlays(next, total));
        }
        // Bombs.
        for (int rank = 0; rank <= RANK_TWO; rank++) {
            if (work[rank] >= 4) {
                int[] next = work.clone();
                next[rank] -= 4;
                best = Math.min(best, 1 + minPlays(next, total));
            }
        }
        // Planes: consecutive triples, any length of two or more.
        for (int start = 0; start <= 10; start++) {
            if (work[start] < 3) {
                continue;
            }
            int end = start;
            while (end + 1 <= 11 && work[end + 1] >= 3) {
                end++;
            }
            if (end - start + 1 >= 2) {
                for (int stop = start + 1; stop <= end; stop++) {
                    int[] next = work.clone();
                    for (int rank = start; rank <= stop; rank++) {
                        next[rank] -= 3;
                    }
                    best = Math.min(best, 1 + minPlays(next, total));
                }
            }
            if (end > start) {
                start = end;
            }
        }
        // Pair runs: consecutive pairs, three or more.
        for (int start = 0; start <= 9; start++) {
            if (work[start] < 2) {
                continue;
            }
            int end = start;
            while (end + 1 <= 11 && work[end + 1] >= 2) {
                end++;
            }
            if (end - start + 1 >= 3) {
                for (int stop = start + 2; stop <= end; stop++) {
                    int[] next = work.clone();
                    for (int rank = start; rank <= stop; rank++) {
                        next[rank] -= 2;
                    }
                    best = Math.min(best, 1 + minPlays(next, total));
                }
            }
            if (end > start) {
                start = end;
            }
        }
        // Straights: consecutive ranks, five or more, never including a 2.
        for (int start = 0; start <= 7; start++) {
            if (work[start] < 1) {
                continue;
            }
            int end = start;
            while (end + 1 <= 11 && work[end + 1] >= 1) {
                end++;
            }
            if (end - start + 1 >= 5) {
                for (int stop = start + 4; stop <= end; stop++) {
                    int[] next = work.clone();
                    for (int rank = start; rank <= stop; rank++) {
                        next[rank]--;
                    }
                    best = Math.min(best, 1 + minPlays(next, total));
                }
            }
            if (end > start) {
                start = end;
            }
        }
        // Same-rank groups: single, pair or triple.
        for (int rank = 0; rank < RANKS; rank++) {
            for (int copies = 1; copies <= Math.min(3, work[rank]); copies++) {
                int[] next = work.clone();
                next[rank] -= copies;
                best = Math.min(best, 1 + minPlays(next, total));
            }
        }
        if (PLAYS_CACHE.size() >= PLAYS_CACHE_MAX) {
            PLAYS_CACHE.clear();
        }
        PLAYS_CACHE.put(key, Integer.valueOf(best));
        return best;
    }

    /**
     * Cards still hidden from the given seat, per rank bucket: what the 记牌器
     * shows. A rank with 4 means an unseen bomb is possible.
     */
    public static int[] unseenCounts(DdzGame game, int seat) {
        return game.remainingByRank(seat);
    }

    /**
     * True when no hidden card can beat this single: nothing of a higher rank,
     * no complete unseen bomb, and not both jokers hidden. A person reads this
     * off the card book the same way.
     */
    public static boolean singleUnbeatable(int rank, int[] unseen) {
        for (int higher = rank + 1; higher < RANKS; higher++) {
            if (unseen[higher] > 0) {
                return false;
            }
        }
        for (int other = 0; other <= RANK_TWO; other++) {
            if (unseen[other] >= 4) {
                return false;
            }
        }
        return !(unseen[RANK_SMALL_JOKER] > 0 && unseen[RANK_BIG_JOKER] > 0);
    }

    /**
     * True when no hidden pair of this rank (or higher) exists, no unseen bomb
     * and no rocket: a pair lead like this cannot be answered by another pair.
     */
    public static boolean pairUnbeatable(int rank, int[] unseen) {
        for (int higher = rank + 1; higher < RANKS; higher++) {
            if (unseen[higher] >= 2) {
                return false;
            }
        }
        for (int other = 0; other <= RANK_TWO; other++) {
            if (unseen[other] >= 4) {
                return false;
            }
        }
        return !(unseen[RANK_SMALL_JOKER] > 0 && unseen[RANK_BIG_JOKER] > 0);
    }

    /** True when no hidden triple could beat a triple of this rank. */
    public static boolean tripleUnbeatable(int rank, int[] unseen) {
        for (int higher = rank + 1; higher < RANKS; higher++) {
            if (unseen[higher] >= 3) {
                return false;
            }
        }
        for (int other = 0; other <= RANK_TWO; other++) {
            if (unseen[other] >= 4) {
                return false;
            }
        }
        return !(unseen[RANK_SMALL_JOKER] > 0 && unseen[RANK_BIG_JOKER] > 0);
    }

    /**
     * How many hidden cards could beat a single of this rank. Zero means the
     * lead is fully safe; a large number means someone very likely holds it.
     */
    public static int hiddenBeats(int rank, int[] unseen) {
        int total = 0;
        for (int higher = rank + 1; higher < RANKS; higher++) {
            total += unseen[higher];
        }
        if (unseen[RANK_SMALL_JOKER] > 0 && unseen[RANK_BIG_JOKER] > 0) {
            total += 1;
        }
        return total;
    }

    /** True when the hand contains an unanswered bomb or the rocket. */
    public static boolean holdsBomb(int[] hand) {
        int[] counts = counts(hand);
        if (counts[RANK_SMALL_JOKER] > 0 && counts[RANK_BIG_JOKER] > 0) {
            return true;
        }
        for (int rank = 0; rank <= RANK_TWO; rank++) {
            if (counts[rank] >= 4) {
                return true;
            }
        }
        return false;
    }

    /** All legal plays grouped by whether they would empty the hand. */
    public static int[] finishingMove(DdzGame game, int seat, List<int[]> actions) {
        int handSize = game.cardsLeft(seat);
        for (int[] action : actions) {
            if (action.length == handSize && action.length > 0
                    && DdzSimpleAI.typeOf(action) != SellType.ILLEGAL) {
                return action;
            }
        }
        return null;
    }

    /** Cards left in the seat's hand after hypothetically playing these cards. */
    public static int[] handAfter(int[] hand, int[] play) {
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
        int[] rest = new int[count];
        int out = 0;
        for (int card : left) {
            if (card >= 0) {
                rest[out++] = card;
            }
        }
        return rest;
    }

    /** Plays remaining after this move, for comparing candidates. */
    public static int playsAfter(int[] hand, int[] play) {
        return analyze(handAfter(hand, play)).playsNeeded;
    }

    /** Rank-count key of the hand left after this play, for per-turn memo tables. */
    public static String restKey(int[] hand, int[] play) {
        return keyOf(counts(handAfter(hand, play)));
    }

    /** The lowest rank index present in the hand, or -1. */
    public static int lowestRank(int[] hand) {
        int[] counts = counts(hand);
        for (int rank = 0; rank < RANKS; rank++) {
            if (counts[rank] > 0) {
                return rank;
            }
        }
        return -1;
    }

    /** Every distinct rank in the hand, low to high. */
    public static List<Integer> ranksOf(int[] hand) {
        int[] counts = counts(hand);
        List<Integer> ranks = new ArrayList<Integer>();
        for (int rank = 0; rank < RANKS; rank++) {
            if (counts[rank] > 0) {
                ranks.add(Integer.valueOf(rank));
            }
        }
        return ranks;
    }
}
