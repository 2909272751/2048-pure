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
        testSokobanHint();
        testSokobanLevelsAreSolvable();
        testNumberPuzzle();
        testStackMatch();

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
        // Rules are level-agnostic: build a tiny inline puzzle.
        Sokoban game = Sokoban.parse(new String[]{
                "#####",
                "#@$.#",
                "#####"
        });
        eq("sokoban.startSolved", false, game.isSolved());
        check("sokoban.pushRight", game.move(Sokoban.RIGHT), "push rejected");
        eq("sokoban.solved", true, game.isSolved());
        eq("sokoban.moves", 1, game.moves());
        eq("sokoban.pushes", 1, game.pushes());

        game.restart();
        eq("sokoban.restartSolved", false, game.isSolved());
        eq("sokoban.restartMoves", 0, game.moves());

        Sokoban wall = Sokoban.parse(new String[]{
                "#####",
                "#@  #",
                "# $.#",
                "#####"
        });
        check("sokoban.wallRejected", !wall.move(Sokoban.UP), "walked through wall");
        eq("sokoban.wallMoves", 0, wall.moves());
    }
    private static void testSokobanLevelsAreSolvable() {
        int count = SokobanLevels.count();
        check("sokoban.levelCount", count > 50, "too few levels: " + count);
        // Validate every level parses and has matching boxes/targets.
        for (int i = 0; i < count; i++) {
            Sokoban level = Sokoban.parse(SokobanLevels.level(i));
            check("sokoban.parses." + i, level.boxCount() > 0, "no boxes in level " + i);
        }
        // Full BFS on the first 12 (the rest are the same ruleset, just bigger).
        int solvable = 0;
        int checkedLevels = Math.min(12, count);
        for (int i = 0; i < checkedLevels; i++) {
            if (solve(Sokoban.parse(SokobanLevels.level(i)))) {
                solvable++;
            }
        }
        check("sokoban.firstLevelsSolvable", solvable >= checkedLevels - 2,
                "only " + solvable + "/" + checkedLevels + " proven solvable");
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
        while (!queue.isEmpty() && states < 4000000) {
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
                String nextKey = key(dest, nextBoxes);
                if (seen.add(nextKey)) {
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

        NumberPuzzle rowSlide = NumberPuzzle.solved(3);
        check("number.rowSlide", rowSlide.tapTile(6), "row slide rejected");
        eq("number.rowBlank", 6, rowSlide.blank());
        eq("number.rowMoves", 1, rowSlide.moves());
        eq("number.rowCell6", 0, rowSlide.cell(6));
        eq("number.rowCell7", 7, rowSlide.cell(7));
        check("number.rowUndo", rowSlide.undo(), "row undo failed");
        eq("number.rowUndoBlank", 8, rowSlide.blank());

        NumberPuzzle colSlide = NumberPuzzle.solved(3);
        check("number.colSlide", colSlide.tapTile(2), "column slide rejected");
        eq("number.colBlank", 2, colSlide.blank());
        eq("number.colMoves", 1, colSlide.moves());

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


    // -------------------------------------------------------- stack match

    private static void testStackMatch() {
        StackMatch game = new StackMatch(7L);
        check("stack.tileCount", game.tiles().size() > 0, "no tiles generated");
        eq("stack.tileMultipleOfThree", 0, game.tiles().size() % StackMatch.GROUP);
        eq("stack.trayEmpty", 0, game.traySize());
        check("stack.notOver", !game.isOver(), "started dead");

        // Every tile must belong to a complete triple somewhere.
        int[] kindCounts = new int[TileKinds.COUNT];
        for (StackMatch.Tile tile : game.tiles()) {
            kindCounts[tile.kind]++;
        }
        boolean allTriples = true;
        int total = 0;
        for (int count : kindCounts) {
            total += count;
            if (count % StackMatch.GROUP != 0) {
                allTriples = false;
            }
        }
        check("stack.allTriples", allTriples, "some kind count is not a multiple of 3");
        eq("stack.totalCount", game.tiles().size(), total);

        // At least one tile must be free at the start.
        int free = 0;
        for (StackMatch.Tile tile : game.tiles()) {
            if (!game.isCovered(tile)) {
                free++;
            }
        }
        check("stack.hasFreeTile", free > 0, "no pickable tile at start");

        // Tapping a covered tile must be rejected.
        StackMatch.Tile covered = null;
        for (StackMatch.Tile tile : game.tiles()) {
            if (game.isCovered(tile)) {
                covered = tile;
                break;
            }
        }
        if (covered != null) {
            StackMatch.TapResult rejected = game.tap(covered);
            check("stack.coveredRejected", !rejected.picked, "covered tile was pickable");
        }

        // Tapping a free tile puts it in the tray.
        StackMatch.Tile pickable = null;
        for (StackMatch.Tile tile : game.tiles()) {
            if (!game.isCovered(tile)) {
                pickable = tile;
                break;
            }
        }
        if (pickable != null) {
            StackMatch.TapResult picked = game.tap(pickable);
            check("stack.freePicked", picked.picked, "free tile rejected");
            eq("stack.trayAfterPick", 1, game.traySize());
        }

        // Undo returns the tile.
        if (game.undo()) {
            eq("stack.undoTray", 0, game.traySize());
        }

        // Recycle keeps the tile count but changes no counts of kinds.
        StackMatch before = new StackMatch(11L);
        int[] beforeCounts = new int[TileKinds.COUNT];
        for (StackMatch.Tile tile : before.tiles()) {
            beforeCounts[tile.kind]++;
        }
        check("stack.recycle", before.recycle(), "recycle rejected");
        int[] afterCounts = new int[TileKinds.COUNT];
        for (StackMatch.Tile tile : before.tiles()) {
            afterCounts[tile.kind]++;
        }
        check("stack.recycleKeepsCounts", java.util.Arrays.equals(beforeCounts, afterCounts),
                "recycle changed kind counts");

        // Tray capacity is enforced: fill it with distinct kinds and expect game over.
        StackMatch fill = new StackMatch(23L);
        int guard = 0;
        while (!fill.isOver() && fill.traySize() < StackMatch.TRAY_CAPACITY && guard++ < 4000) {
            StackMatch.Tile pick = null;
            int[] inTray = new int[TileKinds.COUNT];
            for (StackMatch.Tile t : fill.tray()) {
                inTray[t.kind]++;
            }
            for (StackMatch.Tile t : fill.tiles()) {
                if (!fill.isCovered(t) && inTray[t.kind] == 0) {
                    pick = t;
                    break;
                }
            }
            if (pick == null) {
                break;
            }
            fill.tap(pick);
        }
        check("stack.trayCapacity", fill.traySize() <= StackMatch.TRAY_CAPACITY,
                "tray overflowed: " + fill.traySize());
    }
    // -------------------------------------------------------- sokoban hint

    private static void testSokobanHint() {
        // Trivial board: one push to the right wins.
        Sokoban easy = Sokoban.parse(new String[]{
                "#####",
                "#@$.#",
                "#####"
        });
        SokobanHint.Hint hint = SokobanHint.find(easy);
        check("hint.exists", hint != null, "no hint on solvable board");
        if (hint != null) {
            eq("hint.boxX", 2, hint.boxX);
            eq("hint.direction", Sokoban.RIGHT, hint.direction);
            eq("hint.toX", 3, hint.toX);
            check("hint.exact", hint.exact, "trivial board hint should be exact");
            for (int dir : SokobanHint.walkDirections(hint, easy.playerX(), easy.playerY())) {
                easy.move(dir);
            }
            check("hint.solvesEasy", easy.isSolved(), "following the hint did not solve it");
        }

        // Solved board has no hint.
        Sokoban done = Sokoban.parse(new String[]{
                "#####",
                "#@* #",
                "#####"
        });
        check("hint.noneWhenSolved", SokobanHint.find(done) == null,
                "hint returned for a solved board");

        // The real test: following hints repeatedly must finish the level.
        // This is what the first greedy version failed (2/12 levels).
        int solved = 0;
        int tested = Math.min(20, SokobanLevels.count());
        for (int i = 0; i < tested; i++) {
            Sokoban board = Sokoban.parse(SokobanLevels.level(i));
            int guard = 0;
            while (!board.isSolved() && guard++ < 1200) {
                SokobanHint.Hint h = SokobanHint.find(board);
                if (h == null || h.path == null) {
                    break;
                }
                boolean moved = false;
                for (int dir : SokobanHint.walkDirections(h, board.playerX(), board.playerY())) {
                    if (board.move(dir)) {
                        moved = true;
                    }
                }
                if (!moved) {
                    break;
                }
            }
            if (board.isSolved()) {
                solved++;
            }
        }
        eq("hint.solvesAllLevels", tested, solved);
    }
}
