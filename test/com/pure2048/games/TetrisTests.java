package com.pure2048.games;

/** Rules tests for the Tetris engine. */
public final class TetrisTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testInitialState();
        testHorizontalMoves();
        testRotationRestores();
        testHardDropLocks();
        testLineClear();
        testGravityTick();
        testStackOverflows();

        System.out.println();
        System.out.println("---------------------------------------------");
        System.out.println("TETRIS TESTS PASSED: " + passed + "   FAILED: " + failed);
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

    private static void eq(String name, int expected, int actual) {
        check(name, expected == actual, "expected=" + expected + " actual=" + actual);
    }

    private static int filledCells(Tetris game) {
        int count = 0;
        for (int row = 0; row < Tetris.ROWS; row++) {
            for (int col = 0; col < Tetris.COLS; col++) {
                if (game.cell(col, row) != 0) {
                    count++;
                }
            }
        }
        return count;
    }

    private static void testInitialState() {
        Tetris game = new Tetris(11L);
        check("tetris.freshGame", !game.isOver(), "a new game should be playable");
        eq("tetris.emptyField", 0, filledCells(game));
        eq("tetris.noLines", 0, game.lines());
        eq("tetris.noScore", 0, game.score());
        eq("tetris.levelOne", 1, game.level());
        int shapeCells = 0;
        for (int row = 0; row < Tetris.ROWS; row++) {
            for (int col = 0; col < Tetris.COLS; col++) {
                shapeCells += game.pieceCell(col, row);
            }
        }
        eq("tetris.pieceHasFourCells", 4, shapeCells);
        check("tetris.nextPieceInRange",
                game.nextPiece() >= 0 && game.nextPiece() < Tetris.PIECES,
                "next piece out of range");
    }

    private static void testHorizontalMoves() {
        Tetris game = new Tetris(12L);
        // Walking left must stop at the wall rather than wrap or escape.
        int guard = 0;
        while (game.move(-1) && guard++ < 20) {
            check("tetris.moveLeftBounds",
                    game.pieceX() >= 0, "piece left the field at x=" + game.pieceX());
        }
        check("tetris.blockedByWall", game.pieceX() >= 0, "x went negative");
        // And the mirrored walk.
        guard = 0;
        while (game.move(1) && guard++ < 20) {
            check("tetris.moveRightBounds",
                    game.pieceX() < Tetris.COLS, "piece escaped at x=" + game.pieceX());
        }
        check("tetris.blockedByRightWall",
                game.pieceX() < Tetris.COLS, "x exceeded the field");
    }

    private static void testRotationRestores() {
        Tetris game = new Tetris(13L);
        int before = game.rotation();
        for (int i = 0; i < 4; i++) {
            game.rotate();
        }
        eq("tetris.rotationCyclesBack", before, game.rotation());
        // Rotation must never move the piece outside the walls.
        for (int i = 0; i < 8; i++) {
            game.rotate();
            check("tetris.rotationInBounds",
                    game.pieceX() >= 0 && game.pieceX() < Tetris.COLS,
                    "rotation pushed the piece out at x=" + game.pieceX());
        }
    }

    private static void testHardDropLocks() {
        Tetris game = new Tetris(14L);
        game.hardDrop();
        check("tetris.hardDropLands", filledCells(game) >= 4,
                "expected at least four locked cells, got " + filledCells(game));
        // Landing low on an empty field must not clear anything.
        eq("tetris.hardDropNoLines", 0, game.lines());
        check("tetris.hardDropScores", game.score() > 0,
                "hard drop should award distance points");
        // The next piece is spawned near the top again.
        check("tetris.spawnsAtTop", game.pieceY() <= 2,
                "new piece spawned too low at y=" + game.pieceY());
    }

    private static void testLineClear() {
        Tetris game = new Tetris(15L);
        game.fillRowForTest(Tetris.ROWS - 1, 1);
        int before = game.score();
        game.hardDrop();
        eq("tetris.lineCleared", 1, game.lines());
        check("tetris.lineScoreAwarded", game.score() >= before + 100,
                "score did not jump: before=" + before + " after=" + game.score());
        // The cleared row must be gone, not left behind full.
        for (int col = 0; col < Tetris.COLS; col++) {
            eq("tetris.rowClearedAt" + col, 0, game.cell(col, Tetris.ROWS - 1));
        }
    }

    private static void testGravityTick() {
        Tetris game = new Tetris(16L);
        int startY = game.pieceY();
        game.tick(game.gravityMs());
        check("tetris.gravityAdvances",
                game.pieceY() > startY || filledCells(game) >= 4,
                "one gravity step neither moved nor locked the piece");
        // Short ticks must not be enough to move a cell.
        Tetris patient = new Tetris(17L);
        int y = patient.pieceY();
        patient.tick(1L);
        eq("tetris.shortTickDoesNotMove", y, patient.pieceY());
    }

    private static void testStackOverflows() {
        Tetris game = new Tetris(18L);
        int guard = 0;
        while (!game.isOver() && guard++ < 400) {
            game.hardDrop();
        }
        check("tetris.overflowEnds", game.isOver(),
                "stacking forever never ended the game");
        check("tetris.overflowScores", game.score() > 0,
                "a long game should have some score");
    }
}
