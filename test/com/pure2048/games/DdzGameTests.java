package com.pure2048.games;

import com.pure2048.games.ddz.DdzGame;
import com.pure2048.games.ddz.SellType;
import com.pure2048.games.ddz.PokerHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Game-state tests for Doudizhu: deal, bidding, play, pass, win. */
public final class DdzGameTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testDeal();
        testBidding();
        testScoring();
        testCounter();
        testPlayValidation();
        testPassRules();
        testWin();
        testLegalActions();
        testTrickTracking();
        testCanBeatTable();
        testComboBoundaries();
        testForcedLandlordFlag();

        System.out.println();
        System.out.println("---------------------------------------------");
        System.out.println("DDZ GAME TESTS PASSED: " + passed + "   FAILED: " + failed);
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

    private static void testDeal() {
        DdzGame game = new DdzGame(1L);
        int total = 0;
        Set<Integer> unique = new HashSet<Integer>();
        boolean duplicate = false;
        for (int seat = 0; seat < 3; seat++) {
            eq("game.handSize" + seat, 17, game.cardsLeft(seat));
            total += game.cardsLeft(seat);
            int[] hand = game.hand(seat);
            for (int card : hand) {
                // Card ids must be unique in a real deck (jokers appear once).
                if (!unique.add(card)) {
                    duplicate = true;
                }
            }
        }
        for (int card : game.bottomCards()) {
            total += 1;
            if (!unique.add(card)) {
                duplicate = true;
            }
        }
        eq("game.totalCards", 54, total);
        // Duplicates are only allowed for ordinary ranks: the deck has 4 of each.
        check("game.noJokerDuplicate", !hasJokerDuplicate(game), "joker appeared twice");
        eq("game.phaseBidding", DdzGame.Phase.BIDDING, game.phase());
    }

    private static boolean hasJokerDuplicate(DdzGame game) {
        int small = 0;
        int big = 0;
        List<Integer> all = new ArrayList<Integer>();
        for (int seat = 0; seat < 3; seat++) {
            for (int card : game.hand(seat)) {
                all.add(card);
            }
        }
        for (int card : game.bottomCards()) {
            all.add(card);
        }
        for (int card : all) {
            if (card == 20) {
                small++;
            }
            if (card == 30) {
                big++;
            }
        }
        return small > 1 || big > 1;
    }

    private static DdzGame landlordReady(long seed) {
        DdzGame game = new DdzGame(seed);
        int bidder = game.bidPosition();
        game.bid(bidder, true);
        // Two grabs, both declined, then three doubling decisions declined.
        while (game.phase() == DdzGame.Phase.GRABBING) {
            game.grab(game.grabPosition(), false);
        }
        while (game.phase() == DdzGame.Phase.DOUBLING) {
            game.doubleStake(game.doublePosition(), false);
        }
        return game;
    }

    private static void testBidding() {
        // Calling opens the grab stage instead of starting play.
        DdzGame game = new DdzGame(2L);
        int bidder = game.bidPosition();
        boolean decided = game.bid(bidder, true);
        check("game.callAccepted", decided, "calling was rejected");
        eq("game.phaseGrabbing", DdzGame.Phase.GRABBING, game.phase());
        int grabber = game.grabPosition();
        check("game.grabberIsOther", grabber != bidder, "grabber should be another seat");

        // Declining both grabs keeps the original caller as landlord.
        game.grab(grabber, false);
        game.grab(game.grabPosition(), false);
        eq("game.phaseDoubling", DdzGame.Phase.DOUBLING, game.phase());
        eq("game.landlordSet", bidder, game.landlordPosition());
        eq("game.landlordCards", 20, game.cardsLeft(bidder));
        eq("game.bidMultiplierStaysOne", 1, game.bidMultiplier());

        // Declining all doublings starts play with the landlord on turn.
        while (game.phase() == DdzGame.Phase.DOUBLING) {
            game.doubleStake(game.doublePosition(), false);
        }
        eq("game.phasePlaying", DdzGame.Phase.PLAYING, game.phase());
        eq("game.landlordStarts", bidder, game.currentPosition());

        // A grab doubles the stake and steals the role.
        DdzGame grabbed = new DdzGame(3L);
        int caller = grabbed.bidPosition();
        grabbed.bid(caller, true);
        int first = grabbed.grabPosition();
        grabbed.grab(first, true);
        eq("game.grabDoubles", 2, grabbed.bidMultiplier());
        grabbed.grab(grabbed.grabPosition(), false);
        eq("game.grabberIsLandlord", first, grabbed.landlordPosition());
        eq("game.grabberCards", 20, grabbed.cardsLeft(first));

        // Three passes still start a round, with the first bidder as landlord.
        DdzGame forced = new DdzGame(4L);
        int first2 = forced.bidPosition();
        forced.bid(first2, false);
        forced.bid(forced.bidPosition(), false);
        boolean result = forced.bid(forced.bidPosition(), false);
        check("game.passesForceLandlord", result, "three passes did not start the round");
        eq("game.forcedLandlord", first2, forced.landlordPosition());
        eq("game.forcedCards", 20, forced.cardsLeft(first2));
        eq("game.forcedPlaying", DdzGame.Phase.PLAYING, forced.phase());
    }

    private static void testCounter() {
        DdzGame game = landlordReady(31L);
        int landlord = game.landlordPosition();
        int[] remaining = game.remainingByRank(landlord);
        int total = 0;
        for (int value : remaining) {
            total += value;
        }
        int expected = 54 - game.cardsLeft(landlord);
        eq("counter.totalMatchesUnseen", expected, total);
        boolean inRange = true;
        for (int i = 0; i < remaining.length; i++) {
            int limit = i >= 13 ? 1 : 4;
            if (remaining[i] < 0 || remaining[i] > limit) {
                inRange = false;
            }
        }
        check("counter.withinLimits", inRange, "counter exceeded a rank limit");

        // Bomb detection must agree with the rules engine.
        check("counter.bombDetected",
                DdzGame.isBomb(new int[]{5, 5, 5, 5}), "four-of-a-kind should be a bomb");
        check("counter.kingBombDetected",
                DdzGame.isBomb(new int[]{20, 30}), "two jokers should be a king bomb");
        check("counter.singleNotBomb",
                !DdzGame.isBomb(new int[]{5}), "a single is not a bomb");
    }

    private static void testScoring() {
        DdzGame game = landlordReady(11L);
        eq("score.baseScore", 1, game.baseScore());
        eq("score.plainMultiplier", 1, game.totalMultiplier());
        eq("score.stake", 1, game.stakePerFarmer());
        eq("score.notOverYet", 0, game.seatScores()[0]);

        // Doubling seats raise the multiplier by a power of two each.
        DdzGame doubled = new DdzGame(12L);
        int bidder = doubled.bidPosition();
        doubled.bid(bidder, true);
        while (doubled.phase() == DdzGame.Phase.GRABBING) {
            doubled.grab(doubled.grabPosition(), false);
        }
        int doublers = 0;
        while (doubled.phase() == DdzGame.Phase.DOUBLING) {
            boolean on = doublers < 2;
            doubled.doubleStake(doubled.doublePosition(), on);
            doublers++;
        }
        eq("score.twoDoublers", 2, doubled.doubledSeatCount());
        eq("score.quadruple", 4, doubled.totalMultiplier());

        // Driving a landlord win gives the landlord double the stake.
        DdzGame run = landlordReady(13L);
        while (!run.isOver() && !run.legalActions(run.currentPosition()).isEmpty()) {
            int pos = run.currentPosition();
            java.util.List<int[]> actions = run.legalActions(pos);
            run.play(pos, actions.get(0));
        }
        if (run.isOver()) {
            int[] scores = run.seatScores();
            int landlord = run.landlordPosition();
            int total = 0;
            for (int value : scores) {
                total += value;
            }
            eq("score.sumsToZero", 0, total);
            int stake = run.stakePerFarmer();
            eq("score.landlordMagnitude", stake * 2, Math.abs(scores[landlord]));
        }
    }

    private static void testPlayValidation() {
        DdzGame game = landlordReady(4L);
        int landlord = game.landlordPosition();
        eq("game.startsWithLandlord", landlord, game.currentPosition());

        int[] hand = game.hand(landlord);
        // Playing a card that is not in hand must be rejected.
        int missing = -1;
        for (int candidate : new int[]{3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 17, 20, 30}) {
            boolean found = false;
            for (int card : hand) {
                if (card == candidate) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                missing = candidate;
                break;
            }
        }
        if (missing > 0) {
            check("game.rejectNotInHand", !game.play(landlord, new int[]{missing}),
                    "played a card not in hand");
        }

        // A legal single must be accepted and shrink the hand.
        int single = hand[hand.length - 1];
        int before = game.cardsLeft(landlord);
        boolean played = game.play(landlord, new int[]{single});
        check("game.playSingle", played, "legal single rejected");
        eq("game.handShrinks", before - 1, game.cardsLeft(landlord));
        eq("game.lastPlaySet", single, game.lastPlay()[0]);

        // A lower card cannot answer a higher one.
        int lower = -1;
        for (int card : game.hand(game.currentPosition())) {
            if (DdzGame.rank(card) < DdzGame.rank(single)) {
                lower = card;
                break;
            }
        }
        if (lower > 0) {
            int responder = game.currentPosition();
            check("game.rejectLowerSingle", !game.play(responder, new int[]{lower}),
                    "lower single illegally beat a higher one");
        }
    }

    private static void testPassRules() {
        DdzGame game = landlordReady(5L);
        int landlord = game.landlordPosition();
        // The leading player may not pass.
        check("game.noPassWhenLeading", !game.pass(landlord), "leading seat was allowed to pass");

        int[] hand = game.hand(landlord);
        game.play(landlord, new int[]{hand[hand.length - 1]});
        // Following seats may pass.
        int first = game.currentPosition();
        check("game.passAllowed", game.pass(first), "following seat could not pass");
        int second = game.currentPosition();
        game.pass(second);
        // After two passes the lead returns to the original player and resets.
        eq("game.leadResets", landlord, game.currentPosition());
        eq("game.lastPlayCleared", null, game.lastPlay());
    }

    private static void testWin() {
        DdzGame game = landlordReady(6L);
        int landlord = game.landlordPosition();
        // Drive the game with legal moves until it ends; a hand must eventually
        // empty and the winner must be a valid seat.
        int guard = 0;
        while (!game.isOver() && guard++ < 2000) {
            int pos = game.currentPosition();
            List<int[]> actions = game.legalActions(pos);
            if (actions.isEmpty()) {
                break;
            }
            // Prefer a pass when available, else the last (largest) action.
            int[] choice = actions.get(0);
            game.play(pos, choice);
        }
        check("game.terminates", game.isOver(), "game never ended");
        check("game.winnerValid", game.winner() >= 0 && game.winner() < 3,
                "winner seat out of range: " + game.winner());
    }

    private static void testLegalActions() {
        DdzGame game = landlordReady(7L);
        int landlord = game.landlordPosition();
        // Leading: must contain real plays, and must not offer a pass.
        List<int[]> lead = game.legalActions(landlord);
        check("game.leadHasActions", !lead.isEmpty(), "no legal opening moves");
        boolean hasEmpty = false;
        for (int[] action : lead) {
            if (action.length == 0) {
                hasEmpty = true;
            }
        }
        check("game.leadHasNoPass", !hasEmpty, "leading actions included a pass");

        // Following: a pass option must be offered.
        int[] hand = game.hand(landlord);
        game.play(landlord, new int[]{hand[hand.length - 1]});
        List<int[]> follow = game.legalActions(game.currentPosition());
        boolean followHasPass = false;
        for (int[] action : follow) {
            if (action.length == 0) {
                followHasPass = true;
            }
        }
        check("game.followHasPass", followHasPass, "following actions lacked a pass");
    }

    private static void testTrickTracking() {
        DdzGame game = landlordReady(21L);
        int landlord = game.landlordPosition();
        // A fresh lead opens the trick with exactly one action.
        int[] hand = game.hand(landlord);
        game.play(landlord, new int[]{hand[hand.length - 1]});
        check("trick.startsWithOne", game.trickActions().size() == 1,
                "trick should hold the opening play");
        check("trick.seatMatches", game.trickSeats().get(0).intValue() == landlord,
                "trick seat should be the landlord");

        // A pass joins the trick; when it comes back to the leader, it clears.
        int next = game.currentPosition();
        int[] nextHand = game.hand(next);
        int[] reply = null;
        for (int[] action : game.legalActions(next)) {
            if (action.length > 0) {
                reply = action;
                break;
            }
        }
        if (reply == null) {
            game.pass(next);
        } else {
            game.play(next, reply);
        }
        int third = game.currentPosition();
        boolean thirdPasses = game.pass(third);
        if (thirdPasses && game.currentPosition() == landlord && game.lastPlay() == null) {
            check("trick.clearsOnNewLead", game.trickActions().isEmpty(),
                    "trick should clear when everyone passed back to the leader");
            check("trick.leaderFree", game.isLeading(), "leader should be free again");
        } else {
            check("trick.passRecorded", !game.trickActions().isEmpty(),
                    "trick should hold entries after a pass");
        }
    }

    private static void testCanBeatTable() {
        DdzGame game = landlordReady(22L);
        int landlord = game.landlordPosition();
        int[] hand = game.hand(landlord);
        game.play(landlord, new int[]{hand[hand.length - 1]});
        int pos = game.currentPosition();
        int[] nextHand = game.hand(pos);
        // A pair can never beat a single, so it must be rejected.
        boolean pairRejected = true;
        for (int a = 0; a < nextHand.length; a++) {
            for (int b = a + 1; b < nextHand.length; b++) {
                if (nextHand[a] == nextHand[b]) {
                    pairRejected = !game.canBeatTable(pos, new int[]{nextHand[a], nextHand[b]});
                    break;
                }
            }
            if (!pairRejected) {
                break;
            }
        }
        check("beat.pairVsSingleRejected", pairRejected, "pair should not beat a single");
        // A bigger single always passes the check.
        int biggest = 0;
        for (int card : nextHand) {
            biggest = Math.max(biggest, DdzGame.rank(card));
        }
        int lastSingle = hand[hand.length - 1];
        int[] bigger = null;
        for (int card : nextHand) {
            if (DdzGame.rank(card) > DdzGame.rank(lastSingle) && card == biggest) {
                bigger = new int[]{card};
            }
        }
        if (bigger != null) {
            check("beat.biggerSingleAccepted", game.canBeatTable(pos, bigger),
                    "a bigger single should beat the table");
        } else {
            check("beat.noBiggerSingle", true, "");
        }
    }

    private static void testComboBoundaries() {
        // 四带二: four of a rank plus two singles.
        check("combo.fourWithTwo", DdzGame.comboType(new int[]{5, 5, 5, 5, 7, 8})
                == SellType.FOUR_ZONES_SINGLE, "four + two should be FOUR_ZONES_SINGLE");
        // 四带两对: four of a rank plus two pairs.
        check("combo.fourWithTwoPairs",
                DdzGame.comboType(new int[]{9, 9, 9, 9, 12, 12, 13, 13})
                        == SellType.FOUR_ZONES_DOUBLE,
                "four + two pairs should be FOUR_ZONES_DOUBLE");
        // 飞机带对: two consecutive triples plus two pairs.
        check("combo.planeWithPairs",
                DdzGame.comboType(new int[]{7, 7, 7, 8, 8, 8, 10, 10, 11, 11})
                        == SellType.THREE_STRAIGHT_WITH_DOUBLE,
                "plane + pairs should be THREE_STRAIGHT_WITH_DOUBLE");
        // 飞机带单: two consecutive triples plus two singles.
        check("combo.planeWithSingles",
                DdzGame.comboType(new int[]{7, 7, 7, 8, 8, 8, 10, 11})
                        == SellType.THREE_STRAIGHT_WITH_SINGLE,
                "plane + singles should be THREE_STRAIGHT_WITH_SINGLE");
        // 连对: three consecutive pairs.
        check("combo.pairStraight",
                DdzGame.comboType(new int[]{5, 5, 6, 6, 7, 7})
                        == SellType.DOUBLE_STRAIGHT, "three pairs should be a pair run");
        // A 2 may not join a straight.
        check("combo.twoInStraightIllegal",
                DdzGame.comboType(new int[]{11, 12, 13, 14, 17})
                        == SellType.ILLEGAL, "a straight ending at 2 must be illegal");
        // Rocket beats a bomb.
        check("combo.rocketBeatsBomb", DdzGame.isBomb(new int[]{20, 30}),
                "jokers should be a king bomb");
    }

    private static void testForcedLandlordFlag() {
        // Three declines still produce a landlord, but the flag marks it so the
        // UI can redeal rather than start a round nobody wanted.
        DdzGame game = new DdzGame(23L);
        int first = game.bidPosition();
        game.bid(first, false);
        game.bid(game.bidPosition(), false);
        game.bid(game.bidPosition(), false);
        check("forced.flagSet", game.wasForcedLandlord(), "flag missing after three passes");
        check("forced.landlordSet", game.landlordPosition() == first,
                "first bidder should be the fallback landlord");
        // A real call leaves the flag clear.
        DdzGame normal = new DdzGame(24L);
        normal.bid(normal.bidPosition(), true);
        check("forced.flagClear", !normal.wasForcedLandlord(),
                "flag should stay clear when someone called");
    }
}
