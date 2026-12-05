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
        testKlotski();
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

    // ------------------------------------------------------------- klotski

    private static void testKlotski() {
        Klotski game = new Klotski();
        eq("klotski.blocks", 10, game.blocks().size());
        eq("klotski.moves", 0, game.moves());
        check("klotski.caocaoBlocked", !game.canMove(Klotski.CAOCAO, 0, 1), "caocao moved through blocks");
        check("klotski.soldierDown", game.move(6, 0, 1), "soldier could not move down");
        eq("klotski.movesAfter", 1, game.moves());
        check("klotski.undo", game.undo(), "undo failed");
        eq("klotski.undoMoves", 0, game.moves());
        eq("klotski.undoY", 3, game.block(6).y());
        check("klotski.noDiagonal", !game.canMove(6, 1, 1), "diagonal move allowed");
    }

    // --------------------------------------------------------------- jump

    private static void testJump() {
        JumpGame game = new JumpGame(42L);
        eq("jump.scoreStart", 0, game.score());
        check("jump.platforms", game.platforms().size() >= 6, "not enough platforms");

        JumpGame.Platform first = game.platforms().get(0);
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

        JumpGame.JumpResult overshoot = game.jump(1f);
        check("jump.overshootOver", overshoot.over, "overshoot should end the run");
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

