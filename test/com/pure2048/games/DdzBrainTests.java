package com.pure2048.games;

import com.pure2048.games.ddz.DdzBrain;
import com.pure2048.games.ddz.DdzGame;

/** The hand-reading helpers the AI reasons with. */
public final class DdzBrainTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testCounts();
        testAnalyzeStraight();
        testAnalyzeBomb();
        testAnalyzePlane();
        testSingleUnbeatable();
        testPairUnbeatable();
        testHiddenBeats();
        testHandAfter();

        System.out.println();
        System.out.println("---------------------------------------------");
        System.out.println("DDZ BRAIN TESTS PASSED: " + passed + "   FAILED: " + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL  " + name + "  " + detail);
        }
    }

    private static void eq(String name, Object expected, Object actual) {
        boolean same = expected == null ? actual == null : expected.equals(actual);
        if (same) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL  " + name + "  expected=" + expected + " actual=" + actual);
        }
    }

    private static void testCounts() {
        int[] counts = DdzBrain.counts(new int[]{3, 3, 5, 17, 20, 30});
        eq("brain.twoCount", 1, counts[DdzBrain.RANK_TWO]);
        // rankIndex(17) == 12, so a 2 lands in the rank bucket between A and the jokers.
        eq("brain.rankOrder", true, DdzBrain.RANK_TWO == 12);
        eq("brain.rank3", 2, counts[0]);
        eq("brain.rank5", 1, counts[2]);
        eq("brain.two", 1, counts[DdzBrain.RANK_TWO]);
        eq("brain.smallJoker", 1, counts[DdzBrain.RANK_SMALL_JOKER]);
        eq("brain.bigJoker", 1, counts[DdzBrain.RANK_BIG_JOKER]);
    }

    private static void testAnalyzeStraight() {
        // 3-4-5-6-7 plus 9 9 9: a straight and a triple, two plays.
        int[] hand = {3, 4, 5, 6, 7, 9, 9, 9};
        DdzBrain.Plan plan = DdzBrain.analyze(hand);
        eq("brain.straightPlays", 2, plan.playsNeeded);
        eq("brain.straightControl", 6, plan.controlRank); // rank index of 7 is 4; 9 is 6
        // A hand that is itself one straight is a single play.
        int[] straight = {3, 4, 5, 6, 7};
        eq("brain.oneStraight", 1, DdzBrain.analyze(straight).playsNeeded);
    }

    private static void testAnalyzeBomb() {
        int[] hand = {4, 4, 4, 4, 8};
        DdzBrain.Plan plan = DdzBrain.analyze(hand);
        eq("brain.bombCount", 1, plan.bombs);
        eq("brain.bombPlays", 2, plan.playsNeeded);
        check("brain.holdsBomb", DdzBrain.holdsBomb(hand), "bomb not detected");
        check("brain.noBombOnSingle", !DdzBrain.holdsBomb(new int[]{4, 4, 4}), "triple is not a bomb");
    }

    private static void testAnalyzePlane() {
        // 7 7 7 8 8 8 is one plane.
        int[] hand = {7, 7, 7, 8, 8, 8};
        eq("brain.planePlays", 1, DdzBrain.analyze(hand).playsNeeded);
        // 7 7 7 9 9 9 is two triples, not a plane (not consecutive).
        int[] split = {7, 7, 7, 9, 9, 9};
        eq("brain.splitPlays", 2, DdzBrain.analyze(split).playsNeeded);
    }

    private static void testSingleUnbeatable() {
        // Nothing hidden above a big joker.
        int[] unseen = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        check("brain.bigJokerUnbeatable",
                DdzBrain.singleUnbeatable(DdzBrain.RANK_BIG_JOKER, unseen),
                "big joker should be unbeatable");
        // A hidden A beats anything below it.
        unseen[8]++;
        check("brain.aceCanBeBeaten",
                !DdzBrain.singleUnbeatable(7, unseen),
                "a hidden A beats a K");
        check("brain.aceAboveSafe",
                DdzBrain.singleUnbeatable(8, new int[15]),
                "an A is safe when nothing above it is hidden");
        // A hidden bomb can beat anything.
        int[] bomb = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        bomb[0] = 4;
        check("brain.bombBreaksSafety",
                !DdzBrain.singleUnbeatable(DdzBrain.RANK_BIG_JOKER, bomb),
                "hidden bomb should defeat a single");
        // The rocket, both jokers hidden, also beats it.
        int[] rocket = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1};
        check("brain.rocketBreaksSafety",
                !DdzBrain.singleUnbeatable(DdzBrain.RANK_TWO, rocket),
                "hidden rocket should defeat a single");
        int[] books = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 0};
        eq("brain.hiddenBeatsCount", 3, DdzBrain.hiddenBeats(9, books));
    }

    private static void testPairUnbeatable() {
        int[] unseen = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 1, 1};
        check("brain.pairUnbeatable",
                !DdzBrain.pairUnbeatable(DdzBrain.RANK_TWO, unseen),
                "hidden rocket should beat a pair");
        unseen[DdzBrain.RANK_TWO] = 0;
        unseen[DdzBrain.RANK_SMALL_JOKER] = 1;
        unseen[DdzBrain.RANK_BIG_JOKER] = 0;
        check("brain.pairSafe",
                DdzBrain.pairUnbeatable(DdzBrain.RANK_TWO, unseen),
                "nothing hidden can beat this pair");
    }

    private static void testHiddenBeats() {
        // Rank 10 (index 7): nothing above it is hidden.
        int[] clear = new int[15];
        eq("brain.hiddenBeatsNone", 0, DdzBrain.hiddenBeats(7, clear));
        // J, Q, Q, K hidden above it: four cards can beat it.
        clear[8] = 1;
        clear[9] = 2;
        clear[10] = 1;
        eq("brain.hiddenBeatsSum", 4, DdzBrain.hiddenBeats(7, clear));
        // A hidden rank below the play does not count.
        int[] below = new int[15];
        below[6] = 4;
        eq("brain.hiddenBeatsBelow", 0, DdzBrain.hiddenBeats(7, below));
    }

    private static void testHandAfter() {
        int[] hand = {3, 4, 5, 6, 7};
        int[] left = DdzBrain.handAfter(hand, new int[]{3, 4});
        eq("brain.afterLength", 3, left.length);
        // 5-6-7 left after playing 3 and 4: three singles.
        eq("brain.afterPlays", 3, DdzBrain.playsAfter(hand, new int[]{3, 4}));
        eq("brain.afterWhole", 0, DdzBrain.playsAfter(hand, hand));
    }
}
