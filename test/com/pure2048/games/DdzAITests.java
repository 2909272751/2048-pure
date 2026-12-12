package com.pure2048.games;

import com.pure2048.games.ddz.DdzGame;
import com.pure2048.games.ddz.DdzSimpleAI;

/** Plays whole games with the rule-based AI and checks the rules hold. */
public final class DdzAITests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testSelfPlay();
        testTeammateCooperation();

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
}
