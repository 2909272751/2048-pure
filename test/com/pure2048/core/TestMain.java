package com.pure2048.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Random;

/**
 * Plain-JVM test suite for the engine. No third party test framework is
 * available on the build machine, so this is a tiny self contained runner.
 */
public final class TestMain {

    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        long started = System.nanoTime();

        testMergeLeft();
        testMergeChains();
        testDirections();
        testNoOp();
        testUndo();
        testSpawnDistribution();
        testWinDetection();
        testGameOver();
        testRandomPlayInvariants();
        testSerialization();
        testStats();
        testDeterminism();
        testPerformance();

        long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
        System.out.println();
        System.out.println("---------------------------------------------");
        System.out.println("PASSED: " + passed + "   FAILED: " + failed
                + "   TIME: " + elapsedMs + " ms");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ------------------------------------------------------------- utilities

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
        if (!same) {
            failed++;
            System.out.println("FAIL  " + name + "  expected=" + expected + " actual=" + actual);
        } else {
            passed++;
        }
    }

    private static int[] board4(int... values) {
        int[] out = new int[16];
        System.arraycopy(values, 0, out, 0, Math.min(values.length, 16));
        return out;
    }

    private static int[] row(int[] board, int row) {
        return Arrays.copyOfRange(board, row * 4, row * 4 + 4);
    }

    /** Board copy with the newly spawned tile removed, for deterministic asserts. */
    private static int[] sans(Game g, MoveResult r) {
        int[] b = g.cellsCopy();
        if (r != null && r.spawnCell >= 0) {
            b[r.spawnCell] = 0;
        }
        return b;
    }

    private static String str(int[] b) {
        return Arrays.toString(b);
    }

    // ----------------------------------------------------------------- tests

    private static void testMergeLeft() {
        Game g = new Game(4, 7L);
        g.debugSet(board4(2, 2, 4, 4), 0L);
        MoveResult r = g.move(Game.LEFT);
        eq("mergeLeft.moved", true, r.moved());
        eq("mergeLeft.row", Arrays.toString(new int[]{4, 8, 0, 0}), Arrays.toString(row(sans(g, r), 0)));
        eq("mergeLeft.score", 12L, g.score());
        eq("mergeLeft.gained", 12L, r.gained);
        eq("mergeLeft.count", 4, r.count);
        eq("mergeLeft.mergeCount", 2, r.mergeCount);
        eq("mergeLeft.allMerged", true, r.merged[0] && r.merged[1] && r.merged[2] && r.merged[3]);
        eq("mergeLeft.dst0", 0, r.dst[0]);
        eq("mergeLeft.dst1", 0, r.dst[1]);
        eq("mergeLeft.dst2", 1, r.dst[2]);
        eq("mergeLeft.dst3", 1, r.dst[3]);
        eq("mergeLeft.src", "[0, 1, 2, 3]", "[" + r.src[0] + ", " + r.src[1] + ", " + r.src[2] + ", " + r.src[3] + "]");
    }

    private static void testMergeChains() {
        Game g = new Game(4, 11L);
        g.debugSet(board4(2, 2, 2, 2), 0L);
        MoveResult r = g.move(Game.LEFT);
        eq("chain2222", "[4, 4, 0, 0]", Arrays.toString(row(sans(g, r), 0)));
        eq("chain2222.score", 8L, g.score());

        g.debugSet(board4(4, 4, 4, 0), 0L);
        r = g.move(Game.LEFT);
        eq("chain444", "[8, 4, 0, 0]", Arrays.toString(row(sans(g, r), 0)));

        g.debugSet(board4(2, 0, 2, 4), 0L);
        r = g.move(Game.LEFT);
        eq("gap2024", "[4, 4, 0, 0]", Arrays.toString(row(sans(g, r), 0)));

        g.debugSet(board4(2, 2, 4, 0), 0L);
        r = g.move(Game.LEFT);
        eq("chain224", "[4, 4, 0, 0]", Arrays.toString(row(sans(g, r), 0)));

        g.debugSet(board4(4, 2, 2, 0), 0L);
        r = g.move(Game.LEFT);
        eq("chain422", "[4, 4, 0, 0]", Arrays.toString(row(sans(g, r), 0)));

        // A merged tile may not merge again in the same move.
        g.debugSet(board4(2, 2, 4, 0), 0L);
        r = g.move(Game.LEFT);
        eq("noDoubleMerge", "[4, 4, 0, 0]", Arrays.toString(row(sans(g, r), 0)));
        eq("noDoubleMerge.score", 4L, r.gained);
    }

    private static void testDirections() {
        Game g = new Game(4, 3L);

        g.debugSet(board4(2, 2, 4, 4), 0L);
        MoveResult r = g.move(Game.RIGHT);
        eq("right", "[0, 0, 4, 8]", Arrays.toString(row(sans(g, r), 0)));

        int[] vertical = new int[16];
        vertical[0] = 2;
        vertical[4] = 2;
        vertical[8] = 4;
        vertical[12] = 4;
        g.debugSet(vertical, 0L);
        r = g.move(Game.UP);
        int[] up = sans(g, r);
        eq("up.col0", "[4, 8, 0, 0]",
                "[" + up[0] + ", " + up[4] + ", " + up[8] + ", " + up[12] + "]");

        g.debugSet(vertical, 0L);
        r = g.move(Game.DOWN);
        int[] down = sans(g, r);
        eq("down.col0", "[0, 0, 4, 8]",
                "[" + down[0] + ", " + down[4] + ", " + down[8] + ", " + down[12] + "]");
    }

    private static void testNoOp() {
        Game g = new Game(4, 5L);
        g.debugSet(board4(2, 4, 2, 4), 10L);
        int before = g.historySize();
        MoveResult r = g.move(Game.LEFT);
        eq("noop.sameInstance", true, r == MoveResult.NONE);
        eq("noop.history", before, g.historySize());
        eq("noop.score", 10L, g.score());
        eq("noop.row", "[2, 4, 2, 4]", Arrays.toString(row(g.cellsCopy(), 0)));
        eq("noop.moves", 1, g.moves());
    }

    private static void testUndo() {
        Game g = new Game(4, 99L);
        g.debugSet(board4(2, 0, 0, 0), 0L);

        ArrayDeque<int[]> boards = new ArrayDeque<int[]>();
        ArrayDeque<Long> scores = new ArrayDeque<Long>();
        int applied = 0;
        for (int i = 0; i < 5000; i++) {
            if (g.isOver()) {
                break;
            }
            int[] before = g.cellsCopy();
            long scoreBefore = g.score();
            MoveResult r = g.move(i % 4);
            if (r != MoveResult.NONE) {
                boards.addLast(before);
                scores.addLast(scoreBefore);
                applied++;
            }
        }
        eq("undo.applied", true, applied > 20);
        eq("undo.historySize", applied, g.historySize());

        int undone = 0;
        while (g.undo()) {
            int[] expected = boards.pollLast();
            long expectedScore = scores.pollLast();
            if (!Arrays.equals(expected, g.cellsCopy()) || expectedScore != g.score()) {
                failed++;
                System.out.println("FAIL  undo.mismatch at step " + undone);
                return;
            }
            undone++;
        }
        eq("undo.count", applied, undone);
        eq("undo.emptyReturnsFalse", false, g.undo());
        eq("undo.historyEmpty", 0, g.historySize());
        eq("undo.undoUsed", applied, g.undoUsed());
        eq("undo.undoAgainFalse", false, g.undo());
    }

    private static void testSpawnDistribution() {
        Game g = new Game(4, 12345L);
        int twos = 0;
        int fours = 0;
        for (int i = 0; i < 20000; i++) {
            g.reset();
            int[] cells = g.cellsCopy();
            for (int value : cells) {
                if (value == 2) {
                    twos++;
                } else if (value == 4) {
                    fours++;
                }
            }
            eq("spawn.twoTiles", 2, countNonZero(cells));
        }
        double ratio = fours / (double) (twos + fours);
        check("spawn.fourRatio", ratio > 0.085 && ratio < 0.115,
                "four ratio=" + ratio + " (twos=" + twos + ", fours=" + fours + ")");
    }

    private static int countNonZero(int[] cells) {
        int n = 0;
        for (int value : cells) {
            if (value != 0) {
                n++;
            }
        }
        return n;
    }

    private static void testWinDetection() {
        Game g = new Game(4, 21L);
        int[] b = new int[16];
        b[0] = 1024;
        b[1] = 1024;
        b[5] = 2;
        b[6] = 2;
        g.debugSet(b, 0L);
        eq("win.before", false, g.isWon());
        g.move(Game.LEFT);
        eq("win.found", true, g.isWon());
        eq("win.keepPlaying", false, g.isKeepPlaying());

        boolean over = g.continueAfterWin();
        eq("win.keepPlayingNow", true, g.isKeepPlaying());
        eq("win.overAfterContinue", false, over);

        // Different board sizes use different targets.
        eq("target.3", 512, Game.targetFor(3));
        eq("target.4", 2048, Game.targetFor(4));
        eq("target.5", 4096, Game.targetFor(5));
        eq("target.6", 8192, Game.targetFor(6));
    }

    private static void testGameOver() {
        Game g = new Game(3, 5L);
        // 3x3 checkerboard: no empty cells, no equal neighbours.
        int[] full = new int[]{
                2, 4, 2,
                4, 2, 4,
                2, 4, 2
        };
        g.debugSet(full, 100L);
        eq("over.canMove", false, g.canMove());
        eq("over.flag", true, g.isOver());
        eq("over.moveRejected", true, g.move(Game.LEFT) == MoveResult.NONE);

        // Still movable when one merge exists.
        int[] mergeable = new int[]{
                2, 4, 2,
                4, 2, 4,
                2, 4, 2
        };
        mergeable[8] = 4;
        g.debugSet(mergeable, 100L);
        eq("over.mergeable", true, g.canMove());
        eq("over.flagFalse", false, g.isOver());
    }

    private static void testRandomPlayInvariants() {
        int[] sizes = {3, 4, 5, 6};
        long totalMoves = 0;
        for (int size : sizes) {
            for (int seed = 0; seed < 25; seed++) {
                Game g = new Game(size, seed * 31L + size);
                Random rnd = new Random(seed * 7L + 1);
                for (int step = 0; step < 600; step++) {
                    int dir = rnd.nextInt(4);
                    long scoreBefore = g.score();
                    int movesBefore = g.moves();
                    MoveResult r = g.move(dir);
                    int[] cells = g.cellsCopy();

                    for (int value : cells) {
                        if (!Game.isTileValue(value)) {
                            failed++;
                            System.out.println("FAIL  invariant.badTile " + value + " size=" + size);
                            return;
                        }
                    }
                    if (g.score() < scoreBefore) {
                        failed++;
                        System.out.println("FAIL  invariant.scoreDecreased");
                        return;
                    }
                    check("invariant.count", countNonZero(cells) <= size * size, "too many tiles");
                    if (r != MoveResult.NONE) {
                        totalMoves++;
                        if (g.moves() != movesBefore + 1) {
                            failed++;
                            System.out.println("FAIL  invariant.moveCounter");
                            return;
                        }
                        if (r.spawnCell < 0 || r.spawnValue == 0) {
                            failed++;
                            System.out.println("FAIL  invariant.spawn");
                            return;
                        }
                    }
                    if (g.isOver() && g.canMove()) {
                        failed++;
                        System.out.println("FAIL  invariant.overButMovable");
                        return;
                    }
                    if (g.isOver()) {
                        break;
                    }
                }
                // Undo everything, board must return to the initial two tiles.
                while (g.undo()) {
                    // drain
                }
                eq("invariant.undoEmpty." + size, 0, g.historySize());
                eq("invariant.initialTiles." + size, 2, countNonZero(g.cellsCopy()));
                eq("invariant.initialScore." + size, 0L, g.score());
            }
        }
        check("invariant.totalMoves", totalMoves > 5000, "only " + totalMoves + " moves ran");
    }

    private static void testSerialization() throws RuntimeException {
        try {
            Game g = new Game(4, 424242L);
            g.debugSet(board4(2, 0, 0, 0), 0L);
            Random rnd = new Random(9L);
            for (int i = 0; i < 5000 && !g.isOver(); i++) {
                g.move(rnd.nextInt(4));
            }
            eq("serialize.history", true, g.historySize() > 20);

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            g.write(out, Game.PERSISTED_HISTORY);
            out.flush();

            Game loaded = Game.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
            eq("serialize.size", g.size(), loaded.size());
            eq("serialize.cells", str(g.cellsCopy()), str(loaded.cellsCopy()));
            eq("serialize.score", g.score(), loaded.score());
            eq("serialize.moves", g.moves(), loaded.moves());
            eq("serialize.won", g.isWon(), loaded.isWon());
            eq("serialize.over", g.isOver(), loaded.isOver());
            eq("serialize.persistedHistory", Math.min(g.historySize(), Game.PERSISTED_HISTORY),
                    loaded.historySize());

            // Undo on both copies must stay identical.
            for (int i = 0; i < 50; i++) {
                boolean a = g.undo();
                boolean b = loaded.undo();
                eq("serialize.undo." + i, a, b);
                eq("serialize.undoCells." + i, str(g.cellsCopy()), str(loaded.cellsCopy()));
                eq("serialize.undoScore." + i, g.score(), loaded.score());
            }

            // Corrupt data must be rejected, not crash.
            boolean rejected = false;
            try {
                byte[] bad = bytes.toByteArray();
                bad[0] = 0;
                Game.read(new DataInputStream(new ByteArrayInputStream(bad)));
            } catch (Exception expected) {
                rejected = true;
            }
            eq("serialize.corruptRejected", true, rejected);
        } catch (Exception e) {
            failed++;
            System.out.println("FAIL  serialize.exception " + e);
        }
    }

    private static void testStats() {
        Stats stats = new Stats();
        stats.gameStarted();
        stats.gameStarted();
        stats.won();
        stats.moved(16L, 32, 4);
        stats.moved(0L, 64, 4);
        stats.undo();
        stats.addPlayTime(1234L);
        stats.scoreObserved(4, 500L);
        stats.scoreObserved(4, 400L);

        Stats copy = Stats.decode(stats.encode());
        eq("stats.gamesStarted", 2L, copy.gamesStarted);
        eq("stats.gamesWon", 1L, copy.gamesWon);
        eq("stats.totalMoves", 2L, copy.totalMoves);
        eq("stats.totalScore", 16L, copy.totalScore);
        eq("stats.undos", 1L, copy.undos);
        eq("stats.playMillis", 1234L, copy.playMillis);
        eq("stats.bestScore", 500L, copy.bestScore(4));
        eq("stats.bestTile", 64, copy.bestTile(4));

        Stats corrupt = Stats.decode(new byte[]{1, 2, 3});
        eq("stats.corruptReset", 0L, corrupt.gamesStarted);
        eq("stats.nullSafe", 0L, Stats.decode(null).totalMoves);

        stats.clear();
        eq("stats.clearBest", 0L, stats.bestScore(4));
        eq("stats.clearGames", 0L, stats.gamesStarted);
    }

    private static void testDeterminism() {
        Game a = new Game(4, 777L);
        Game b = new Game(4, 777L);
        for (int i = 0; i < 300; i++) {
            a.move(i % 4);
            b.move(i % 4);
        }
        eq("determinism.cells", str(a.cellsCopy()), str(b.cellsCopy()));
        eq("determinism.score", a.score(), b.score());
    }

    private static void testPerformance() {
        Game g = new Game(4, 1L);
        Random rnd = new Random(3L);
        long start = System.nanoTime();
        int n = 0;
        for (int game = 0; game < 40; game++) {
            g.reset();
            for (int step = 0; step < 1500; step++) {
                g.move(rnd.nextInt(4));
                n++;
                if (g.isOver()) {
                    break;
                }
            }
        }
        long nanos = System.nanoTime() - start;
        double microsPerMove = nanos / 1000.0 / n;
        check("perf.moveCost", microsPerMove < 60.0,
                String.format("%.2f us/move over %d moves", microsPerMove, n));
        System.out.println(String.format("perf: %d moves, %.2f us/move", n, microsPerMove));
    }
}

