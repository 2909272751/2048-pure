package com.pure2048.games;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Plain JVM tests for the four mini games. */
public final class GameTests {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        testSokobanRules();
        testSokobanLevelsAreSolvable();
        testNumberPuzzle();
        testJump();
        testBallDrop();

        System.out.println();
        System.out.println("---------------------------------------------");
        System.out.println("GAME TESTS PASSED: " + passed + "   FAILED: " + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String name, boolean condition, String detail) {
        if (condition) {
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

    // ------------------------------------------------------------- sokoban

    private static void testSokobanRules() {
        Sokoban game = Sokoban.parse(SokobanLevels.level(0));
        eq("sokoban.startSolved", false, game.isSolved());
        eq("sokoban.playerX", 4, game.playerX());
        check("sokoban.pushLeft", game.move(Sokoban.LEFT), "move rejected");
        eq("sokoban.solved", true, game.isSolved());
        eq("sokoban.moves", 1, game.moves());
        eq("sokoban.pushes", 1, game.pushes());

        game.restart();
        eq("sokoban.restartSolved", false, game.isSolved());
        eq("sokoban.restartMoves", 0, game.moves());

        Sokoban vertical = Sokoban.parse(SokobanLevels.level(1));
        check("sokoban.pushUp", vertical.move(Sokoban.UP), "move rejected");
        eq("sokoban.verticalSolved", true, vertical.isSolved());
        check("sokoban.undo", vertical.undo(), "undo failed");
        eq("sokoban.undoSolved", false, vertical.isSolved());

        Sokoban wall = Sokoban.parse(SokobanLevels.level(0));
        check("sokoban.firstUp", wall.move(Sokoban.UP), "first step up rejected");
        int before = wall.moves();
        check("sokoban.wallRejected", !wall.move(Sokoban.UP), "walked through wall");
        eq("sokoban.wallMoves", before, wall.moves());
    }

    private static void testSokobanLevelsAreSolvable() {
        for (int i = 0; i < SokobanLevels.count(); i++) {
            Sokoban level = Sokoban.parse(SokobanLevels.level(i));
            check("sokoban.levelSolvable." + i, solve(level), "no solution found");
        }
    }

    /** Small BFS solver; only used by the tests. */
    private static boolean solve(Sokoban level) {
        int width = level.width();
        int height = level.height();
        int[] startBoxes = new int[0];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (level.isBox(x, y)) {
                    int[] grown = Arrays.copyOf(startBoxes, startBoxes.length + 1);
                    grown[grown.length - 1] = y * width + x;
                    startBoxes = grown;
                }
            }
        }
        int player = level.playerY() * width + level.playerX();
        Set<String> seen = new HashSet<String>();
        ArrayDeque<int[]> queue = new ArrayDeque<int[]>();
        queue.add(encode(player, startBoxes));
        seen.add(key(player, startBoxes));

        int[] dx = {0, 1, 0, -1};
        int[] dy = {-1, 0, 1, 0};
        int states = 0;
        while (!queue.isEmpty() && states < 400000) {
            int[] state = queue.poll();
            states++;
            int currentPlayer = state[0];
            int[] boxes = Arrays.copyOfRange(state, 1, state.length);
            if (allOnTarget(level, boxes)) {
                return true;
            }
            int px = currentPlayer % width;
            int py = currentPlayer / width;
            for (int d = 0; d < 4; d++) {
                int nx = px + dx[d];
                int ny = py + dy[d];
                if (level.isWall(nx, ny)) {
                    continue;
                }
                int dest = ny * width + nx;
                int boxIndex = indexOf(boxes, dest);
                int[] nextBoxes = boxes;
                if (boxIndex >= 0) {
                    int bx = nx + dx[d];
                    int by = ny + dy[d];
                    if (level.isWall(bx, by) || indexOf(boxes, by * width + bx) >= 0) {
                        continue;
                    }
                    nextBoxes = boxes.clone();
                    nextBoxes[boxIndex] = by * width + bx;
                }
                String key = key(dest, nextBoxes);
                if (seen.add(key)) {
                    queue.add(encode(dest, nextBoxes));
                }
            }
        }
        return false;
    }

    private static boolean allOnTarget(Sokoban level, int[] boxes) {
        for (int box : boxes) {
            if (!level.isTarget(box % level.width(), box / level.width())) {
                return false;
            }
        }
        return true;
    }

    private static int indexOf(int[] boxes, int value) {
        for (int i = 0; i < boxes.length; i++) {
            if (boxes[i] == value) {
                return i;
            }
        }
        return -1;
    }

    private static int[] encode(int player, int[] boxes) {
        int[] state = new int[boxes.length + 1];
        state[0] = player;
        System.arraycopy(boxes, 0, state, 1, boxes.length);
        return state;
    }

    private static String key(int player, int[] boxes) {
        int[] sorted = boxes.clone();
        Arrays.sort(sorted);
        return player + ":" + Arrays.toString(sorted);
    }

    // ------------------------------------------------------- number puzzle

    private static void testNumberPuzzle() {
        NumberPuzzle solved = NumberPuzzle.solved(3);
        check("number.solvedBoard", solved.isSolved(), "solved board not detected");
        eq("number.blankStart", 8, solved.blank());

        NumberPuzzle puzzle = NumberPuzzle.solved(3);
        check("number.slideRight", puzzle.slide(NumberPuzzle.RIGHT), "slide rejected");
        eq("number.moves", 1, puzzle.moves());
        eq("number.notSolved", false, puzzle.isSolved());
        check("number.undo", puzzle.undo(), "undo failed");
        check("number.undoSolved", puzzle.isSolved(), "undo did not restore");

        NumberPuzzle tapped = NumberPuzzle.solved(3);
        check("number.tapTile", tapped.tapTile(7), "adjacent tile tap rejected");
        check("number.tapFarRejected", !tapped.tapTile(0), "distant tile accepted");

        for (int size = 3; size <= 5; size++) {
            NumberPuzzle shuffled = NumberPuzzle.shuffled(size, 1000 + size);
            check("number.shuffleNotSolved." + size, !shuffled.isSolved(), "shuffle produced solved board");
            int[] state = shuffled.cellsCopy();
            NumberPuzzle restored = NumberPuzzle.fromState(size, state, 7);
            check("number.roundTrip." + size, restored != null, "valid state rejected");
            if (restored != null) {
                eq("number.roundTripMoves." + size, 7, restored.moves());
            }
        }

        // The 3x3 state space is small enough to prove solvability by search.
        NumberPuzzle small = NumberPuzzle.shuffled(3, 42L);
        check("number.solvableBySearch", NumberPuzzle.solvableBySearch(small, 400000),
                "3x3 shuffle is not solvable");

        int[] illegal = NumberPuzzle.solved(3).cellsCopy();
        int tmp = illegal[0];
        illegal[0] = illegal[1];
        illegal[1] = tmp;
        eq("number.rejectUnsolvable", null, NumberPuzzle.fromState(3, illegal, 0));
    }
    // --------------------------------------------------------------- jump

    private static void testJump() {
        JumpGame game = new JumpGame(42L);
        eq("jump.scoreStart", 0, game.score());
        check("jump.platforms", game.platforms().size() >= 7, "not enough platforms");

        JumpGame.JumpResult stay = game.jump(0f);
        check("jump.stayLands", stay.landed, "small jump did not land");
        eq("jump.stayGain", 0, stay.gained);

        JumpGame.Platform next = game.platforms().get(1);
        float distance = next.centerX - game.playerX();
        float charge = (distance - JumpGame.MIN_DISTANCE)
                / (JumpGame.MAX_DISTANCE - JumpGame.MIN_DISTANCE);
        JumpGame.JumpResult result = game.jump(charge);
        check("jump.nextLands", result.landed, "jump to next platform missed");
        eq("jump.nextIndex", 1, game.currentIndex());
        check("jump.scored", game.score() >= 1, "no score for landing");
        check("jump.perfect", result.perfect, "centre landing should be perfect");
        eq("jump.combo", 1, result.combo);
        check("jump.perfectGain", result.gained >= 2, "perfect gain too small");

        // Landing in the gap between two platforms ends the run.
        JumpGame falling = new JumpGame(42L);
        JumpGame.Platform first = falling.platforms().get(0);
        JumpGame.Platform second = falling.platforms().get(1);
        if (second.left() > first.right() + 5f) {
            float gapCentre = (first.right() + second.left()) / 2f;
            float gapCharge = (gapCentre - jumpingStart(falling) - JumpGame.MIN_DISTANCE)
                    / (JumpGame.MAX_DISTANCE - JumpGame.MIN_DISTANCE);
            JumpGame.JumpResult miss = falling.jump(gapCharge);
            check("jump.gapOver", miss.over, "landing in the gap should end the run");
        }
    }

    private static float jumpingStart(JumpGame game) {
        return game.playerX();
    }
    // ----------------------------------------------------------- ball drop

    private static void testBallDrop() {
        BallDrop game = new BallDrop(7L);
        eq("ball.indexStart", 0, game.index());
        eq("ball.scoreStart", 0, game.score());
        check("ball.notOver", !game.isOver(), "started dead");

        // Rotate the first ring until its gap is under the ball.
        BallDrop.Layer layer = game.current();
        float gap = (float) Math.toRadians(layer.gapCenterDegrees());
        float delta = (float) (-Math.PI / 2.0) - gap;
        game.rotate(delta);
        check("ball.passedOne", game.index() >= 1, "ball did not pass the first ring");
        check("ball.scored", game.score() >= 1, "no score after passing");

        // Keep aligning whatever ring the ball rests on; never throw.
        for (int i = 0; i < 40 && !game.isOver(); i++) {
            BallDrop.Layer current = game.current();
            float gapAngle = (float) Math.toRadians(current.gapCenterDegrees());
            game.rotate((float) (-Math.PI / 2.0) - gapAngle);
        }
        check("ball.advanced", game.index() >= 2, "did not advance through rings");
        check("ball.scoreGrows", game.score() >= 2, "score did not grow");
        check("ball.layersGenerated", game.layers().size() >= 7, "layers not generated");
    }
}

