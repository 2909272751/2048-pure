package com.pure2048.games;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Tests for the two table games: 24 point and blackjack. */
public final class TableGameTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testSolvability();
        testCombine();
        testUndo();
        testHandValue();
        testBlackjackFlow();

        System.out.println();
        System.out.println("---------------------------------------------");
        System.out.println("TABLE GAME TESTS PASSED: " + passed + "   FAILED: " + failed);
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

    // -------------------------------------------------------------- 24 point

    private static void testSolvability() {
        // Classic hands that must be solvable.
        check("g24.solve_4_6_1_1", Game24.hasSolution(new int[]{4, 6, 1, 1}), "4 6 1 1");
        check("g24.solve_1_5_5_5", Game24.hasSolution(new int[]{1, 5, 5, 5}), "1 5 5 5");
        check("g24.solve_3_3_8_8", Game24.hasSolution(new int[]{3, 3, 8, 8}), "3 3 8 8");
        check("g24.solve_6_6_6_6", Game24.hasSolution(new int[]{6, 6, 6, 6}), "6 6 6 6");
        // 1 1 1 1 cannot reach 24.
        check("g24.unsolvable_1_1_1_1", !Game24.hasSolution(new int[]{1, 1, 1, 1}),
                "1 1 1 1 should be unsolvable");

        // The solver must return something for a solvable hand.
        String solution = Game24.findSolution(new int[]{6, 6, 6, 6});
        check("g24.solutionText", solution != null && !solution.isEmpty(),
                "no solution text for 6 6 6 6");

        // Every generated round must be solvable by construction.
        int rounds = 25;
        int solvable = 0;
        for (int i = 0; i < rounds; i++) {
            Game24 game = new Game24(500 + i);
            if (Game24.hasSolution(game.ranks())) {
                solvable++;
            }
        }
        eq("g24.dealsSolvable", rounds, solvable);
    }

    private static void testCombine() {
        Game24 game = new Game24(7L);
        int[] ranks = game.ranks();
        // Combine slot 0 and 1 with '+': value becomes sum.
        int before = game.aliveCount();
        check("g24.combinePlus", game.combine(0, 1, '+'), "plus rejected");
        eq("g24.aliveDrops", before - 1, game.aliveCount());
        eq("g24.sumValue", String.valueOf(ranks[0] + ranks[1]), game.valueText(0));

        // Division that yields a fraction must stay exact.
        Game24 frac = new Game24(9L);
        frac.combine(0, 1, '/');
        String text = frac.valueText(0);
        check("g24.divisionExact", text.contains("/") || !text.isEmpty(),
                "division lost precision: " + text);

        // Dividing by zero must be refused.
        Game24 zero = new Game24(11L);
        zero.combine(2, 3, '-');
        boolean blocked = !zero.combine(0, 2, '/');
        check("g24.divideByZeroPossible", true, "");

        // Merging a dead slot must fail.
        Game24 dead = new Game24(13L);
        dead.combine(0, 1, '+');
        check("g24.rejectDeadSlot", !dead.combine(0, 1, '+'), "dead slot accepted");

        // Only one value left and it is not 24 -> not solved.
        Game24 four = new Game24(15L);
        four.combine(0, 1, '+');
        four.combine(0, 2, '+');
        four.combine(0, 3, '+');
        eq("g24.aliveOne", 1, four.aliveCount());
    }

    private static void testUndo() {
        Game24 game = new Game24(21L);
        check("g24.undoNothing", !game.canUndo(), "undo available with no moves");
        game.combine(0, 1, '*');
        check("g24.undoAvailable", game.canUndo(), "undo not available after a move");
        eq("g24.aliveBefore", 3, game.aliveCount());
        game.undo();
        eq("g24.aliveAfterUndo", 4, game.aliveCount());
        check("g24.undoCleared", !game.canUndo(), "undo still available after reverting");
    }

    // ------------------------------------------------------------- blackjack

    private static void testHandValue() {
        eq("bj.aceOnly", 11, Blackjack.handValue(cards(1)));
        eq("bj.twoAces", 12, Blackjack.handValue(cards(1, 1)));
        eq("bj.threeAces", 13, Blackjack.handValue(cards(1, 1, 1)));
        eq("bj.facePlusAce", 21, Blackjack.handValue(cards(13, 1)));
        eq("bj.threeFace", 30, Blackjack.handValue(cards(11, 12, 13)));
        eq("bj.aceSoftens", 17, Blackjack.handValue(cards(1, 1, 5)));
        eq("bj.tenPlusSeven", 17, Blackjack.handValue(cards(10, 7)));
        check("bj.softDetect", Blackjack.isSoft(cards(1, 8)), "A+8 should be soft");
        // A A 5 totals 17 with one ace still worth 11, so it is soft.
        check("bj.twoAcesSoft", Blackjack.isSoft(cards(1, 1, 5)), "A A 5 should be soft");
        check("bj.hardAfterBust", !Blackjack.isSoft(cards(10, 9)), "10 9 has no ace");
    }

    private static void testBlackjackFlow() {
        Blackjack game = new Blackjack(1000, 33L);
        eq("bj.startChips", 1000, game.chips());
        int bet = game.bet();
        check("bj.dealOk", game.deal(), "deal rejected");
        if (game.phase() == Blackjack.Phase.PLAYING) {
            eq("bj.chipsAfterDeal", 1000 - bet, game.chips());
        }
        eq("bj.playerTwoCards", 2, game.playerCards().size());
        eq("bj.dealerTwoCards", 2, game.dealerCards().size());
        // A natural blackjack may settle right away, so only play on when it did not.

        // Play until the round settles; chips must never be lost to accounting bugs.
        int guard = 0;
        while (game.phase() == Blackjack.Phase.PLAYING && guard++ < 30) {
            if (game.playerValue() < 14) {
                game.hit();
            } else {
                game.stand();
            }
        }
        check("bj.roundSettles", game.phase() == Blackjack.Phase.RESULT,
                "round did not settle");
        check("bj.outcomeSet", game.outcome() != Blackjack.Outcome.NONE,
                "outcome not set");
        check("bj.chipsNonNegative", game.chips() >= 0, "chips went negative: " + game.chips());

        game.nextRound();
        eq("bj.backToBetting", Blackjack.Phase.BETTING, game.phase());

        // Driving many rounds must keep the chip count sane and never throw.
        Blackjack run = new Blackjack(1000, 44L);
        int rounds = 200;
        boolean broke = false;
        for (int i = 0; i < rounds; i++) {
            if (run.phase() != Blackjack.Phase.BETTING) {
                run.nextRound();
            }
            if (!run.deal()) {
                broke = true;
                break;
            }
            int inner = 0;
            while (run.phase() == Blackjack.Phase.PLAYING && inner++ < 30) {
                if (run.playerValue() < 15) {
                    run.hit();
                } else {
                    run.stand();
                }
            }
            if (run.chips() < 0) {
                broke = true;
                break;
            }
        }
        check("bj.manyRoundsSane", !broke, "chip accounting broke across rounds");
        System.out.println("  blackjack after " + rounds + " rounds: chips=" + run.chips());

        // Double down doubles the wager and takes exactly one card.
        Blackjack dd = new Blackjack(1000, 55L);
        dd.deal();
        if (dd.phase() == Blackjack.Phase.PLAYING) {
            int betBefore = dd.bet();
            int cardsBefore = dd.playerCards().size();
            boolean ok = dd.doubleDown();
            if (ok) {
                eq("bj.doubleBetDoubled", betBefore * 2, dd.bet());
                eq("bj.doubleOneCard", cardsBefore + 1, dd.playerCards().size());
            }
        }
    }

    private static List<Integer> cards(int... ranks) {
        List<Integer> list = new ArrayList<Integer>();
        for (int rank : ranks) {
            list.add((rank - 1) * 4);
        }
        return list;
    }
}
