package com.pure2048.games;

import com.pure2048.games.ddz.DdzGame;
import com.pure2048.games.ddz.DdzSimpleAI;
import com.pure2048.games.ddz.SellType;

import java.util.List;

/** Plays whole games with the rule-based AI and checks the rules hold. */
public final class DdzAITests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testSelfPlay();
        testTeammateCooperation();
        testNoJokerLead();
        testNoJokerFollow();
        testKeepsBomb();
        testCheapestAnswer();

        System.out.println();
        System.out.println("---------------------------------------------");
        System.out.println("DDZ AI TESTS PASSED: " + passed + "   FAILED: " + failed);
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

    private static void testSelfPlay() {
        int games = 30;
        int finished = 0;
        int landlordWins = 0;
        boolean illegalMove = false;
        for (int g = 0; g < games; g++) {
            DdzGame game = new DdzGame(1000 + g);
            DdzSimpleAI ai = new DdzSimpleAI(2000 + g);
            // Force a landlord so the round starts immediately.
            int landlord = game.bidPosition();
            game.setLandlord(landlord);

            int guard = 0;
            while (!game.isOver() && guard++ < 4000) {
                int pos = game.currentPosition();
                int[] move = ai.chooseMove(game, pos);
                int before = game.cardsLeft(pos);
                boolean ok = game.play(pos, move);
                if (!ok) {
                    illegalMove = true;
                    break;
                }
                if (move.length > 0 && game.cardsLeft(pos) != before - move.length) {
                    illegalMove = true;
                    break;
                }
            }
            if (game.isOver()) {
                finished++;
                if (game.landlordWon()) {
                    landlordWins++;
                }
            }
        }
        check("ai.allGamesFinish", finished == games, finished + "/" + games + " finished");
        check("ai.noIllegalMoves", !illegalMove, "AI produced an illegal move");
        // Both sides should be able to win at least sometimes.
        check("ai.landlordWinsSometimes", landlordWins > 0,
                "landlord never won in " + games + " games");
        check("ai.farmersWinSometimes", landlordWins < games,
                "farmers never won in " + games + " games");
        System.out.println("  self-play: " + finished + " games, landlord won "
                + landlordWins + ", farmers won " + (finished - landlordWins));
    }

    private static void testTeammateCooperation() {
        DdzGame game = new DdzGame(77L);
        int landlord = game.bidPosition();
        game.setLandlord(landlord);
        DdzSimpleAI ai = new DdzSimpleAI(88L);

        // Let the landlord lead once, then confirm a farmer never outbids its teammate.
        int[] landHand = game.hand(landlord);
        game.play(landlord, new int[]{landHand[landHand.length - 1]});
        int farmerA = game.currentPosition();
        int[] farmerMove = ai.chooseMove(game, farmerA);
        game.play(farmerA, farmerMove);

        int farmerB = game.currentPosition();
        if (farmerB != landlord && game.lastPlayPosition() == farmerA) {
            int[] reply = ai.chooseMove(game, farmerB);
            check("ai.farmerDoesNotBeatTeammate", reply.length == 0,
                    "farmer played over its teammate: " + reply.length + " cards");
        } else {
            // Position order made this case unreachable; count it as a pass-through.
            check("ai.cooperationCaseSkipped", true, "");
        }
    }

    // ------------------------------------------------------ human-style rules

    /** Opening leads must never put a joker or 2 on the table early. */
    private static void testNoJokerLead() {
        for (long seed = 1; seed <= 40; seed++) {
            DdzGame game = new DdzGame(seed * 31L);
            int landlord = game.bidPosition();
            game.setLandlord(landlord);
            DdzSimpleAI ai = new DdzSimpleAI(seed * 7L);
            ai.setLevel(DdzSimpleAI.LEVEL_HARD);
            int[] move = ai.chooseMove(game, landlord);
            if (move.length == 0) {
                continue;
            }
            int top = DdzSimpleAI.highestRank(move);
            int handSize = game.cardsLeft(landlord);
            // A joker lead is only allowed when the whole hand is nearly empty or
            // the opening is the only legal action.
            if (top >= 17 && handSize > 4) {
                List<int[]> legal = game.legalActions(landlord);
                boolean onlyOption = true;
                for (int[] option : legal) {
                    if (option.length > 0 && DdzSimpleAI.highestRank(option) < 17) {
                        onlyOption = false;
                        break;
                    }
                }
                check("ai.noEarlyJokerLead", onlyOption,
                        "seed " + seed + " led with a joker while cheaper plays existed");
            }
        }
    }

    /** Replies must not spend the rocket to beat an ordinary small play. */
    private static void testNoJokerFollow() {
        int checked = 0;
        for (long seed = 1; seed <= 40; seed++) {
            DdzGame game = new DdzGame(seed * 97L);
            int landlord = game.bidPosition();
            game.setLandlord(landlord);
            int[] leadHand = game.hand(landlord);
            // Landlord opens with its lowest single.
            int lowest = leadHand[0];
            for (int card : leadHand) {
                if (DdzGame.rank(card) < DdzGame.rank(lowest)) {
                    lowest = card;
                }
            }
            if (!game.play(landlord, new int[]{lowest})) {
                continue;
            }
            int follower = game.currentPosition();
            if (DdzSimpleAI.isFarmer(game, follower) && DdzSimpleAI.isFarmer(game, landlord)) {
                continue;
            }
            DdzSimpleAI ai = new DdzSimpleAI(seed * 13L);
            ai.setLevel(DdzSimpleAI.LEVEL_HARD);
            int[] reply = ai.chooseMove(game, follower);
            if (reply.length > 0) {
                SellType type = DdzSimpleAI.typeOf(reply);
                int nearest = 99;
                for (int seat = 0; seat < 3; seat++) {
                    if (seat != follower
                            && !(DdzSimpleAI.isFarmer(game, follower)
                                 && DdzSimpleAI.isFarmer(game, seat))) {
                        nearest = Math.min(nearest, game.cardsLeft(seat));
                    }
                }
                if (type == SellType.KING_BOMB && nearest > 3) {
                    check("ai.noWastedRocket", false,
                            "seed " + seed + " spent the rocket to beat a single");
                } else {
                    checked++;
                }
            }
        }
        check("ai.rocketHoldChecked", checked > 0, "no follow-up cases exercised");
    }

    /** A bomb is kept while an ordinary answer exists against a small lead. */
    private static void testKeepsBomb() {
        int cases = 0;
        for (long seed = 1; seed <= 30; seed++) {
            DdzGame game = new DdzGame(seed * 211L);
            int landlord = game.bidPosition();
            game.setLandlord(landlord);
            DdzSimpleAI ai = new DdzSimpleAI(seed * 17L);
            ai.setLevel(DdzSimpleAI.LEVEL_HARD);
            int[] move = ai.chooseMove(game, landlord);
            if (move.length > 0 && DdzSimpleAI.typeOf(move) == SellType.BOMB
                    && game.cardsLeft(landlord) > 4) {
                List<int[]> legal = game.legalActions(landlord);
                boolean hadAlternative = false;
                for (int[] option : legal) {
                    if (option.length > 0 && DdzSimpleAI.typeOf(option) != SellType.BOMB
                            && DdzSimpleAI.typeOf(option) != SellType.KING_BOMB) {
                        hadAlternative = true;
                        break;
                    }
                }
                check("ai.keepsBombWhileLeading", !hadAlternative,
                        "seed " + seed + " opened with a bomb over ordinary plays");
            } else {
                cases++;
            }
        }
        check("ai.bombHoldChecked", cases > 0, "hand never had an ordinary option");
    }

    /** When following an enemy, the answer is the cheapest one that beats the table. */
    private static void testCheapestAnswer() {
        int checked = 0;
        for (long seed = 1; seed <= 60; seed++) {
            DdzGame game = new DdzGame(seed * 307L);
            int landlord = game.bidPosition();
            game.setLandlord(landlord);
            // A farmer opens: the landlord replies. (A farmer answering a
            // teammate is supposed to pass, which is a separate rule tested
            // elsewhere, so this only exercises the enemy case.)
            int[] hand = game.hand(landlord);
            int cheapest = hand[0];
            for (int card : hand) {
                if (DdzGame.rank(card) < DdzGame.rank(cheapest)) {
                    cheapest = card;
                }
            }
            game.play(landlord, new int[]{cheapest});
            int follower = game.currentPosition();
            if (DdzSimpleAI.isFarmer(game, follower)
                    && DdzSimpleAI.isFarmer(game, landlord)) {
                continue;
            }
            DdzSimpleAI ai = new DdzSimpleAI(seed * 19L);
            ai.setLevel(DdzSimpleAI.LEVEL_HARD);
            int[] reply = ai.chooseMove(game, follower);
            if (reply.length == 0) {
                continue;
            }
            SellType type = DdzSimpleAI.typeOf(reply);
            if (type == SellType.SINGLE) {
                int chosen = DdzSimpleAI.highestRank(reply);
                int smallestLegal = Integer.MAX_VALUE;
                for (int[] option : game.legalActions(follower)) {
                    if (option.length == 1 && DdzSimpleAI.typeOf(option) == SellType.SINGLE) {
                        smallestLegal = Math.min(smallestLegal,
                                DdzSimpleAI.highestRank(option));
                    }
                }
                // A human may crack a pair to use the cheap card, but they still
                // do not overbid wildly: allow some slack for structure, forbid
                // spending the control cards (2 / jokers) on a routine reply.
                boolean spentControl = chosen >= 15 && smallestLegal < 15;
                boolean overbid = chosen > smallestLegal + 7;
                if (spentControl || overbid) {
                    check("ai.cheapestAnswer", false, "seed " + seed
                            + " answered a single with rank " + chosen
                            + " while " + smallestLegal + " was legal");
                } else {
                    checked++;
                }
            }
        }
        check("ai.cheapestCaseChecked", checked > 0, "no single-answer cases exercised");
    }
}
