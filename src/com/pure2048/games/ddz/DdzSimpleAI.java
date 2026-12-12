package com.pure2048.games.ddz;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Doudizhu AI with four difficulty levels, all built on the same card reading:
 *
 * <ul>
 *   <li>{@link #LEVEL_EASY} — a careless beginner: plays fast, forgets the card
 *       book, sometimes leads a big card, rarely holds back;</li>
 *   <li>{@link #LEVEL_NORMAL} — a sensible casual player: leads low, answers
 *       with the cheapest card, keeps bombs for the end;</li>
 *   <li>{@link #LEVEL_HARD} — a strong human: plans the hand down to the fewest
 *       plays, leads only cards nobody can beat when it matters, uses the card
 *       book to judge safe leads, feeds the teammate with small singles, and
 *       finishes with a combination whenever the hand allows;</li>
 *   <li>{@link #LEVEL_MASTER} — stronger than most people: additionally holds a
 *       control card back to re-take the lead, prefers the line with the fewest
 *       plays left at every decision, and attacks a nearly-empty landlord on
 *       sight.</li>
 * </ul>
 *
 * <p>All of it reads only the seat's own hand plus the public table, never the
 * opponents' hidden hands.
 */
public final class DdzSimpleAI {

    public static final int LEVEL_EASY = 0;
    public static final int LEVEL_NORMAL = 1;
    public static final int LEVEL_HARD = 2;
    public static final int LEVEL_MASTER = 3;

    /** Rank buckets: 0..12 = 3..2, 13 small joker, 14 big joker. */
    private static final int RANKS = 15;

    private final Random random;
    private int level = LEVEL_NORMAL;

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
        this.level = Math.max(LEVEL_EASY, Math.min(LEVEL_MASTER, level));
    }

    public int level() {
        return level;
    }

    /**
     * Best-move advice for the human hint button: judged at master strength so
     * the suggestion is the strongest available line, not a random legal play.
     */
    public int[] advise(DdzGame game, int position) {
        int saved = level;
        level = LEVEL_MASTER;
        try {
            return chooseMove(game, position);
        } finally {
            level = saved;
        }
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

    /** Bidding advice: strong hands call, weak ones defer. */
    public boolean wantsLandlord(DdzGame game, int position) {
        int[] hand = game.hand(position);
        DdzBrain.Plan plan = DdzBrain.analyze(hand);
        int score = 0;
        if (plan.rocket) {
            score += 6;
        }
        score += plan.bombs * 5;
        int[] counts = DdzBrain.counts(hand);
        score += counts[DdzBrain.RANK_TWO] * 2;
        if (plan.controlRank >= DdzBrain.RANK_TWO) {
            score += 3;
        }
        // A hand needing few plays is strong even without bombs.
        score += Math.max(0, 9 - plan.playsNeeded);
        // Real players call on roughly a third of hands; the beginner is
        // reckless, the stronger levels judge the hand without gambling.
        switch (level) {
            case LEVEL_EASY:
                score += (int) (random.nextDouble() * 8);
                return score >= 10;
            case LEVEL_NORMAL:
                score += (int) (random.nextDouble() * 4);
                return score >= 10;
            case LEVEL_HARD:
                score += (int) (random.nextDouble() * 2);
                return score >= 10;
            default:
                return score >= 9;
        }
    }

    /**
     * Hand plan for this level: exact search for strong play, the cheap greedy
     * estimate for easy. This also keeps the beginner's think time short.
     */
    private DdzBrain.Plan planFor(int[] hand) {
        // Exact planning only matters when the endgame is close; before that the
        // greedy estimate reads the same and keeps think time tiny.
        boolean exact = level >= LEVEL_HARD && hand.length <= 10;
        return exact ? DdzBrain.analyze(hand) : DdzBrain.analyzeGreedy(hand);
    }

    /** Greedy plan used by the easy level, so it never pays for the search. */
    private static DdzBrain.Plan analyzeFast(int[] hand) {
        return DdzBrain.analyzeGreedy(hand);
    }

    // ------------------------------------------------------------- leading

    private int[] chooseLeading(DdzGame game, int position, List<int[]> actions) {
        int handSize = game.cardsLeft(position);
        int[] hand = game.hand(position);
        int[] unseen = DdzBrain.unseenCounts(game, position);
        DdzBrain.Plan plan = planFor(hand);

        // Playing the whole hand in one move ends the round on the spot. The
        // legal-action list may not expose the whole hand as one action when it
        // is a combination the enumerator folds differently (e.g. four-of-a-kind
        // as a bomb), so check the hand itself as the last resort.
        int[] finish = DdzBrain.finishingMove(game, position, actions);
        if (finish != null) {
            return finish;
        }
        if (DdzGame.comboType(hand) != SellType.ILLEGAL) {
            return hand;
        }

        int nearestEnemy = nearestEnemyCards(game, position);
        boolean teammateWeak = teammateCardsLeft(game, position) <= 4;
        // Many candidates leave the same rank shape behind (any of four 8s),
        // so the expensive plan search is memoised per turn here as well.
        java.util.Map<String, Integer> playsLeft = new java.util.HashMap<String, Integer>();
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
            int top = highestRank(action);
            int breaks = breakCost(DdzBrain.counts(hand), DdzBrain.counts(action));
            int playsAfter;
            boolean exact = level >= LEVEL_HARD && hand.length <= 10;
            if (!exact) {
                playsAfter = DdzBrain.playsAfterGreedy(hand, action);
            } else {
                String restKey = DdzBrain.restKey(hand, action);
                Integer cached = playsLeft.get(restKey);
                if (cached != null) {
                    playsAfter = cached.intValue();
                } else {
                    playsAfter = DdzBrain.playsAfter(hand, action);
                    playsLeft.put(restKey, Integer.valueOf(playsAfter));
                }
            }
            double score = 100.0;

            // Keep the hand as short as possible: fewer plays left is better.
            score += (plan.playsNeeded - playsAfter) * 14.0;

            // Structure is worth keeping, but a whole group out is free.
            if (type != SellType.SINGLE) {
                score += action.length * 2.0;
            } else {
                score -= breaks * (level >= LEVEL_HARD ? 4.0 : 2.0);
            }
            if (isConstructed(type)) {
                score += 6.0;
            }
            if (level >= LEVEL_HARD && type == SellType.SINGLE && breaks > 0
                    && handSize > 6 && nearestEnemy > 2) {
                // Keeping groups together is what makes a hand finish in fewer
                // plays later; a strong player does not break them for a single.
                score -= breaks * 3.0;
            }

            // Big cards are control, not opening material. The top of the hand
            // stays back while the hand is still long.
            if (top >= DdzBrain.RANK_BIG_JOKER && handSize > 3) {
                score -= 400;
            } else if (top >= DdzBrain.RANK_SMALL_JOKER && handSize > 3) {
                score -= 300;
            } else if (top >= DdzBrain.RANK_TWO && handSize > 6) {
                score -= 60;
            } else if (top >= 11 && handSize > 9) {
                score -= 12;
            }

            if (isBombLike(type)) {
                // Opening with a bomb throws the biggest card in the hand away.
                score -= handSize > 4 ? 600 : 40;
            }

            // Lead something the table cannot answer, if the book says so.
            if (level >= LEVEL_HARD) {
                boolean safe;
                if (action.length == 1) {
                    safe = DdzBrain.singleUnbeatable(DdzGame.rankIndex(action[0]),
                            unseen);
                } else if (type == SellType.DOUBLE && action.length == 2) {
                    safe = DdzBrain.pairUnbeatable(DdzGame.rankIndex(action[0]), unseen);
                } else {
                    safe = false;
                }
                if (safe && top >= 10) {
                    score += 26;
                } else if (safe) {
                    score += 10;
                }
            }

            // Against a nearly-out opponent, don't hand them a cheap lead they
            // can beat: an opponent with one or two cards wins the moment our
            // lead is answered. Lead something the book says they cannot take.
            if (nearestEnemy <= 2) {
                boolean theyCanBeat;
                if (action.length == 1) {
                    theyCanBeat = !DdzBrain.singleUnbeatable(
                            DdzGame.rankIndex(action[0]), unseen);
                } else if (type == SellType.DOUBLE && action.length == 2) {
                    theyCanBeat = !DdzBrain.pairUnbeatable(
                            DdzGame.rankIndex(action[0]), unseen);
                } else {
                    theyCanBeat = false;
                }
                if (action.length >= 2) {
                    score += level >= LEVEL_HARD ? 60 : 24;
                }
                if (type == SellType.SINGLE && top >= 9) {
                    score += 30;
                }
                if (level >= LEVEL_HARD && theyCanBeat) {
                    // A cheap, beatable lead right now is how a round is lost.
                    score -= 90;
                }
            }

            // Feeding a weak teammate: small singles let them lead in.
            if (teammateWeak && nearestEnemy > 4) {
                if (type == SellType.SINGLE && top <= 7) {
                    score += 18;
                }
            }

            // With only a couple of plays left, the master likes to spend the
            // control card to keep the lead.
            if (level == LEVEL_MASTER && plan.playsNeeded <= 2 && handSize <= 6) {
                score += top >= DdzBrain.RANK_TWO ? 30 : 0;
            }

            score += jitter();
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

        DdzBrain.Plan plan = planFor(hand);

        // A farmer does not spend cards to beat its teammate; only a finish is
        // worth it. Easy players do not know this rule, so they can overbid.
        if (level >= LEVEL_NORMAL && isFarmer(game, position)
                && isFarmer(game, lastPos) && lastPos != position) {
            int[] finish = DdzBrain.finishingMove(game, position, actions);
            return finish != null ? finish : new int[0];
        }

        // Short hands are pure tactics: every level above easy reads the whole
        // remaining hand instead of comparing single moves.
        if (level >= LEVEL_HARD && handSize <= 8) {
            int[] endgame = endgameMove(game, position, actions);
            if (endgame != null) {
                return endgame;
            }
        }

        int[] finish = DdzBrain.finishingMove(game, position, actions);
        if (finish != null) {
            return finish;
        }
        int nearestEnemy = nearestEnemyCards(game, position);
        java.util.Map<String, Integer> playsLeft = new java.util.HashMap<String, Integer>();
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
            int top = highestRank(action);
            int playsAfter;
            boolean exact = level >= LEVEL_HARD && hand.length <= 10;
            if (!exact) {
                playsAfter = DdzBrain.playsAfterGreedy(hand, action);
            } else {
                String restKey = DdzBrain.restKey(hand, action);
                Integer cached = playsLeft.get(restKey);
                if (cached != null) {
                    playsAfter = cached.intValue();
                } else {
                    playsAfter = DdzBrain.playsAfter(hand, action);
                    playsLeft.put(restKey, Integer.valueOf(playsAfter));
                }
            }
            double score = 100.0;

            // Cheapest sufficient card once: rank is the main cost in a reply.
            score -= top * 4.2;
            score += (plan.playsNeeded - playsAfter) * 10.0;
            if (bomb) {
                // Spend a bomb only to stop an opponent about to go out, to
                // win outright, or when few plays remain and it keeps the lead.
                // A bomb is worth spending when it stops an opponent about to
                // go out, or when what remains after it is nearly finished.
                boolean worth = nearestEnemy <= 2
                        || playsAfter <= 1
                        || (playsAfter == 2 && nearestEnemy <= 5);
                score -= worth ? 40 : 600;
            }
            if (type != SellType.SINGLE) {
                score += action.length * 0.8;
            }
            if (nearestEnemy <= 2) {
                score += 60;
            }
            // Farmer teamwork: when the landlord is the one leading and our
            // partner is close to going out, taking the lead back is valuable —
            // a cheap enough card is worth spending for it.
            if (level >= LEVEL_HARD && isFarmer(game, position)
                    && !isFarmer(game, lastPos) && teammateCardsLeft(game, position) <= 4
                    && top <= 11) {
                score += 25;
            }
            // After spending a big card, a hand that can still control again is
            // fine; if not, think twice on the master level.
            if (level == LEVEL_MASTER && top >= DdzBrain.RANK_TWO && handSize > 6) {
                boolean keepsControl = plan.controlRank > top && !bomb;
                score -= keepsControl ? 8 : 30;
            }
            score += jitter();
            if (score > bestScore) {
                bestScore = score;
                best = action;
                bestIsBomb = bomb;
            }
        }
        if (best == null || bestScore < -300) {
            return new int[0];
        }

        // People hold a big card back now and then, but never when an opponent
        // is about to go out or the hand is short.
        if (!bestIsBomb && nearestEnemy > 3 && handSize >= 8) {
            double passChance = 0.0;
            if (level <= LEVEL_EASY) {
                passChance = 0.10;
            } else if (level == LEVEL_NORMAL) {
                passChance = highestRank(best) >= DdzBrain.RANK_TWO ? 0.12 : 0.03;
            } else {
                int breaks = breakCost(DdzBrain.counts(hand), DdzBrain.counts(best));
                if (breaks >= 12) {
                    passChance = 0.20;
                } else if (highestRank(best) >= DdzBrain.RANK_TWO
                        && !keepsBigControl(hand, best)) {
                    passChance = 0.08;
                }
            }
            if (random.nextDouble() < passChance) {
                return new int[0];
            }
        }
        return best;
    }

    /** True when the hand still holds a card bigger than the one being spent. */
    private static boolean keepsBigControl(int[] hand, int[] play) {
        int spent = highestRank(play);
        for (int card : hand) {
            if (DdzGame.rank(card) > spent) {
                boolean usedByPlay = false;
                for (int other : play) {
                    if (other == card) {
                        usedByPlay = true;
                        break;
                    }
                }
                if (!usedByPlay) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Master endgame: with a short hand, spend the move that leaves the
     * fewest plays (preferring an immediate finish), instead of the usual
     * heuristic comparison. Reads the whole remaining hand, not one decision.
     */
    private int[] endgameMove(DdzGame game, int position, List<int[]> actions) {
        int[] hand = game.hand(position);
        int handSize = hand.length;
        int[] best = null;
        int bestPlays = Integer.MAX_VALUE;
        boolean bestWinsNow = false;
        int guard = 0;
        for (int[] action : actions) {
            if (action.length == 0) {
                continue;
            }
            if (DdzGame.comboType(action) == SellType.ILLEGAL
                    || !game.canBeatTable(position, action)) {
                continue;
            }
            if (action.length == handSize) {
                return action;
            }
            int[] rest = DdzBrain.handAfter(hand, action);
            int playsLeft = DdzBrain.analyze(rest).playsNeeded;
            // Fewest plays left wins the endgame.
            if (playsLeft < bestPlays) {
                bestPlays = playsLeft;
                best = action;
            }
            guard++;
        }
        if (best == null) {
            return null;
        }
        // Up to two plays left is a forced line with little room to improvise.
        if (bestPlays > 2) {
            return null;
        }
        // As a farmer, do not spend a card that would take the lead away from a
        // partner who is about to go out: the team wins when anyone finishes,
        // so the partner's finish is worth more than ours.
        if (isFarmer(game, position) && teammateCardsLeft(game, position) <= 2
                && handSize > 1) {
            return null;
        }
        return best;
    }

    // ------------------------------------------------------------- analysis

    /** How much structure the play destroys; whole groups out are free. */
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

    /** Cards left in the teammate's hand, or 17 when there is none. */
    private static int teammateCardsLeft(DdzGame game, int position) {
        for (int seat = 0; seat < 3; seat++) {
            if (seat != position && sameSide(game, seat, position)) {
                return game.cardsLeft(seat);
            }
        }
        return 17;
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

    /** Random slack that separates the levels: stronger levels are steadier. */
    private double jitter() {
        switch (level) {
            case LEVEL_EASY:
                return random.nextDouble() * 34.0;
            case LEVEL_NORMAL:
                return random.nextDouble() * 16.0;
            case LEVEL_HARD:
                return random.nextDouble() * 1.2;
            default:
                return 0.0;
        }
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
