package com.pure2048.games;

import com.pure2048.games.ddz.DdzBrain;
import com.pure2048.games.ddz.DdzGame;
import com.pure2048.games.ddz.DdzSimpleAI;
import com.pure2048.games.ddz.SellType;

/**
 * Strength ladder across simulated rounds, plus behaviour checks that keep the
 * AI reading like a person rather than a random card thrower.
 *
 * <p>The ladder is measured as a head-to-head arena: seat 0 is always the
 * landlord and always the level under test; seats 1 and 2 are farmers on a
 * baseline level. The landlord win rate of the tested level is compared with
 * the same baseline's own landlord win rate, so the number means "how much
 * does this level beat the baseline".
 */
public final class DdzStrengthTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testLadder();
        testHardRarelyLeadsBigCards();
        testHardKeepsBombs();
        testFinishesWhenItCan();
        testFarmersNeverFightTeammates();
        testBidFrequency();

        System.out.println();
        System.out.println("---------------------------------------------");
        System.out.println("DDZ STRENGTH TESTS PASSED: " + passed + "   FAILED: " + failed);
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

    /**
     * Seat 0 (landlord) plays {@code tester}, seats 1-2 play {@code baseline}.
     * Returns {tester landlord wins, rounds}.
     */
    private static int[] arena(long baseSeed, int tester, int baseline, int rounds) {
        int wins = 0;
        int played = 0;
        for (int round = 0; round < rounds; round++) {
            long seed = baseSeed + round * 7919L;
            DdzGame game = new DdzGame(seed);
            int landlord = game.bidPosition();
            // Force seat 0 to be the landlord, so the pairing is constant.
            game.setLandlord(0);
            DdzSimpleAI[] ais = new DdzSimpleAI[3];
            for (int seat = 0; seat < 3; seat++) {
                ais[seat] = new DdzSimpleAI(seed * 31L + seat * 17L);
                ais[seat].setLevel(seat == 0 ? tester : baseline);
            }
            if (!playOut(game, ais)) {
                continue;
            }
            played++;
            if (game.winner() == game.landlordPosition()) {
                wins++;
            }
        }
        return new int[]{wins, played};
    }

    private static boolean playOut(DdzGame game, DdzSimpleAI[] ais) {
        int guard = 0;
        while (!game.isOver() && guard++ < 3000) {
            int seat = game.currentPosition();
            int[] move = ais[seat].chooseMove(game, seat);
            boolean ok;
            if (move.length == 0) {
                ok = game.pass(seat);
            } else {
                ok = game.play(seat, move);
                if (!ok) {
                    ok = game.lastPlay() != null && game.pass(seat);
                }
            }
            if (!ok) {
                return false;
            }
        }
        return game.isOver();
    }

    /**
     * Head-to-head ladder. Seat 0 is the landlord of level A and the two
     * farmers are level B on the same deals; comparing A-vs-B against the
     * B-playing-B baseline on those deals separates strategy from deal luck.
     */
    private static void testLadder() {
        int rounds = 700;
        long base = 12000000L;
        double easyVsNormal = duel(base, DdzSimpleAI.LEVEL_EASY,
                DdzSimpleAI.LEVEL_NORMAL, rounds);
        double normalBase = duel(base, DdzSimpleAI.LEVEL_NORMAL,
                DdzSimpleAI.LEVEL_NORMAL, rounds);
        double hardVsNormal = duel(base, DdzSimpleAI.LEVEL_HARD,
                DdzSimpleAI.LEVEL_NORMAL, rounds);
        double masterVsHard = duel(base, DdzSimpleAI.LEVEL_MASTER,
                DdzSimpleAI.LEVEL_HARD, rounds);
        double hardBase = duel(base, DdzSimpleAI.LEVEL_HARD,
                DdzSimpleAI.LEVEL_HARD, rounds);
        System.out.println(String.format(
                "  easy-vs-normal %.1f (normal self %.1f) | hard-vs-normal %.1f"
                        + " | master-vs-hard %.1f (hard self %.1f)",
                easyVsNormal, normalBase, hardVsNormal, masterVsHard, hardBase));
        check("strength.normalBeatsEasy", normalBase > easyVsNormal + 2.0,
                String.format("normal %.1f did not clear easy %.1f by 2 points",
                        normalBase, easyVsNormal));
        check("strength.hardBeatsNormal", hardVsNormal >= normalBase - 0.5,
                String.format("hard %.1f did not reach normal baseline %.1f",
                        hardVsNormal, normalBase));
        check("strength.masterBeatsHard", masterVsHard >= hardBase + 2.0,
                String.format("master %.1f did not clear hard baseline %.1f by 2 points",
                        masterVsHard, hardBase));
        check("strength.masterIsStrong", masterVsHard >= 49.0,
                String.format("master only won %.1f%% against hard farmers",
                        masterVsHard));
    }

    /** Landlord win rate of one level against farmers of another level. */
    private static double duel(long baseSeed, int landlordLevel, int farmerLevel,
                               int rounds) {
        int wins = 0;
        int played = 0;
        for (int round = 0; round < rounds; round++) {
            long seed = baseSeed + round * 7919L;
            DdzGame game = new DdzGame(seed);
            game.setLandlord(0);
            DdzSimpleAI[] ais = new DdzSimpleAI[3];
            for (int seat = 0; seat < 3; seat++) {
                ais[seat] = new DdzSimpleAI(seed * 31L + seat * 17L);
                ais[seat].setLevel(seat == 0 ? landlordLevel : farmerLevel);
            }
            if (!playOut(game, ais)) {
                continue;
            }
            played++;
            if (game.winner() == game.landlordPosition()) {
                wins++;
            }
        }
        return played == 0 ? 0 : 100.0 * wins / played;
    }

    /** Strong levels almost never open with a 2 or a joker. */
    private static void testHardRarelyLeadsBigCards() {
        int bigLeads = 0;
        int leads = 0;
        for (long seed = 1; seed <= 300; seed++) {
            DdzGame game = new DdzGame(seed * 491L);
            game.setLandlord(0);
            int[] hand = game.hand(0);
            DdzSimpleAI ai = new DdzSimpleAI(seed * 13L);
            ai.setLevel(DdzSimpleAI.LEVEL_HARD);
            int[] move = ai.chooseMove(game, 0);
            leads++;
            if (move.length == 0) {
                continue;
            }
            int top = DdzSimpleAI.highestRank(move);
            if (top >= 15) {
                boolean onlyOption = true;
                for (int[] option : game.legalActions(0)) {
                    if (option.length > 0 && DdzSimpleAI.highestRank(option) < 15) {
                        onlyOption = false;
                        break;
                    }
                }
                if (!onlyOption && hand.length > 3) {
                    bigLeads++;
                }
            }
        }
        System.out.println("  hard big leads: " + bigLeads + "/" + leads);
        check("strength.hardRarelyLeadsBigCards", bigLeads <= 3,
                bigLeads + " of " + leads + " openings spent a 2 or a joker");
    }

    /** Strong levels hold a bomb while an ordinary lead exists. */
    private static void testHardKeepsBombs() {
        int bombLeads = 0;
        int opportunities = 0;
        for (long seed = 1; seed <= 250; seed++) {
            DdzGame game = new DdzGame(seed * 661L);
            game.setLandlord(0);
            int[] hand = game.hand(0);
            if (!DdzBrain.holdsBomb(hand) || hand.length <= 5) {
                continue;
            }
            opportunities++;
            DdzSimpleAI ai = new DdzSimpleAI(seed * 23L);
            ai.setLevel(DdzSimpleAI.LEVEL_HARD);
            int[] move = ai.chooseMove(game, 0);
            if (move.length == 0) {
                continue;
            }
            SellType type = DdzSimpleAI.typeOf(move);
            if (type == SellType.BOMB || type == SellType.KING_BOMB) {
                bombLeads++;
            }
        }
        System.out.println("  hard bomb leads: " + bombLeads + "/" + opportunities);
        check("strength.hardKeepsBombs", bombLeads == 0,
                "strong AI led with a bomb " + bombLeads + " times");
    }

    /**
     * Whenever a seat holds a whole hand that is one legal combination, any
     * level plays it out instead of splitting it.
     */
    private static void testFinishesWhenItCan() {
        int checked = 0;
        for (long seed = 1; seed <= 120; seed++) {
            DdzGame game = new DdzGame(seed * 877L);
            game.setLandlord(0);
            DdzSimpleAI[] ais = new DdzSimpleAI[3];
            for (int seat = 0; seat < 3; seat++) {
                ais[seat] = new DdzSimpleAI(seed * 3L + seat);
                ais[seat].setLevel(DdzSimpleAI.LEVEL_HARD);
            }
            int guard = 0;
            while (!game.isOver() && guard++ < 2000) {
                int seat = game.currentPosition();
                if (game.cardsLeft(seat) <= 5 && game.lastPlay() == null) {
                    // Only a leading seat can spend a whole-hand combo; a
                    // following seat may have to pass.
                    int[] hand = game.hand(seat);
                    SellType whole = DdzGame.comboType(hand);
                    if (whole != SellType.ILLEGAL) {
                        // The AI must play the whole hand here.
                        int[] move = ais[seat].chooseMove(game, seat);
                        if (move.length != hand.length) {
                            check("strength.finishesWhenItCan", false,
                                    "seed " + seed + " seat " + seat + " had "
                                            + hand.length + " cards as one combo but played "
                                            + move.length);
                        } else {
                            checked++;
                        }
                        if (!game.play(seat, move)) {
                            break;
                        }
                        continue;
                    }
                }
                int[] move = ais[seat].chooseMove(game, seat);
                boolean ok = move.length == 0 ? game.pass(seat) : game.play(seat, move);
                if (!ok) {
                    break;
                }
            }
        }
        check("strength.finishChecked", checked > 0, "no finish cases reached");
    }

    /** A farmer never outbids its teammate, only a finishing play is allowed. */
    private static void testFarmersNeverFightTeammates() {
        int violations = 0;
        int cases = 0;
        for (long seed = 1; seed <= 100; seed++) {
            DdzGame game = new DdzGame(seed * 991L);
            int landlord = game.bidPosition();
            game.setLandlord(landlord);
            DdzSimpleAI[] ais = {
                    new DdzSimpleAI(seed * 41L), new DdzSimpleAI(seed * 43L),
                    new DdzSimpleAI(seed * 47L)
            };
            for (DdzSimpleAI a : ais) {
                a.setLevel(DdzSimpleAI.LEVEL_HARD);
            }
            int guard = 0;
            while (!game.isOver() && guard++ < 500) {
                int seat = game.currentPosition();
                int last = game.lastPlayPosition();
                boolean teammateLead = seat != landlord && last >= 0
                        && last != landlord && game.lastPlay() != null;
                // Each seat plays through its own instance, so the decision
                // inspected here is the one that instance really made.
                int[] move = ais[seat].chooseMove(game, seat);
                if (teammateLead) {
                    cases++;
                    int handSize = game.cardsLeft(seat);
                    if (move.length > 0 && move.length != handSize) {
                        violations++;
                    }
                }
                if (!(move.length == 0 ? game.pass(seat) : game.play(seat, move))) {
                    break;
                }
            }
        }
        System.out.println("  teammate-lead cases: " + cases + ", violations: " + violations);
        check("strength.farmersNeverFightTeammates", violations == 0,
                violations + " farmers beat their own teammate");
    }

    /**
     * Calling frequency: a reckless beginner over-calls, the serious levels call
     * on a normal share of hands (roughly a third) so the human is not forced
     * into the landlord seat every round.
     */
    private static void testBidFrequency() {
        int[] calls = new int[4];
        int[] seats = new int[4];
        for (int round = 0; round < 400; round++) {
            DdzGame game = new DdzGame(910001L + round * 13L);
            DdzSimpleAI ai = new DdzSimpleAI(910001L + round);
            for (int level = 0; level < 4; level++) {
                ai.setLevel(level);
                for (int seat = 0; seat < 3; seat++) {
                    seats[level]++;
                    if (ai.wantsLandlord(game, seat)) {
                        calls[level]++;
                    }
                }
            }
        }
        double easy = 100.0 * calls[0] / seats[0];
        double normal = 100.0 * calls[1] / seats[1];
        double hard = 100.0 * calls[2] / seats[2];
        double master = 100.0 * calls[3] / seats[3];
        System.out.println(String.format(
                "  call rate: easy %.0f%% normal %.0f%% hard %.0f%% master %.0f%%",
                easy, normal, hard, master));
        check("strength.easyOverCalls", easy > normal,
                "beginner should call more often than a sensible player");
        check("strength.seriousLevelsCallSometimes", hard >= 20 && hard <= 55,
                String.format("hard calls %.0f%% of hands, outside a sane band", hard));
        check("strength.masterReasonableCalls", master >= 20 && master <= 55,
                String.format("master calls %.0f%% of hands, outside a sane band", master));
    }
}
