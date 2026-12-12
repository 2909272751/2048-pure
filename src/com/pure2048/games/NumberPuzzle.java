package com.pure2048.games;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Sliding number puzzle ("数字华容道"): tiles 1..N*N-1 and one blank, arranged
 * in a square. Shuffling is done by legal moves only, so every board is
 * guaranteed to be solvable.
 */
public final class NumberPuzzle {

    public static final int UP = 0;
    public static final int RIGHT = 1;
    public static final int DOWN = 2;
    public static final int LEFT = 3;

    private final int size;
    private final int[] cells;
    private final int[] initial;
    private int blank;
    private int moves;
    private final List<int[]> history = new ArrayList<int[]>();

    private NumberPuzzle(int size, int[] cells, int moves) {
        this.size = size;
        this.cells = cells.clone();
        this.initial = cells.clone();
        this.moves = moves;
        this.blank = indexOfBlank(this.cells);
    }

    public static NumberPuzzle solved(int size) {
        int[] cells = new int[size * size];
        for (int i = 0; i < cells.length - 1; i++) {
            cells[i] = i + 1;
        }
        return new NumberPuzzle(size, cells, 0);
    }

    public static NumberPuzzle shuffled(int size, long seed) {
        NumberPuzzle puzzle = solved(size);
        Random random = new Random(seed);
        int last = -1;
        int steps = size * size * 80;
        for (int i = 0; i < steps; i++) {
            List<Integer> options = new ArrayList<Integer>(4);
            for (int dir = 0; dir < 4; dir++) {
                if (dir != opposite(last) && puzzle.canSlide(dir)) {
                    options.add(dir);
                }
            }
            if (options.isEmpty()) {
                continue;
            }
            int dir = options.get(random.nextInt(options.size()));
            puzzle.slide(dir, false);
            last = dir;
        }
        // Extremely unlikely, but never hand out an already solved board.
        if (puzzle.isSolved()) {
            puzzle.slide(puzzle.firstLegal(), false);
        }
        puzzle.moves = 0;
        puzzle.history.clear();
        System.arraycopy(puzzle.cells, 0, puzzle.initial, 0, puzzle.cells.length);
        return puzzle;
    }

    private static int opposite(int dir) {
        switch (dir) {
            case UP: return DOWN;
            case DOWN: return UP;
            case LEFT: return RIGHT;
            case RIGHT: return LEFT;
            default: return -1;
        }
    }

    private int firstLegal() {
        for (int dir = 0; dir < 4; dir++) {
            if (canSlide(dir)) {
                return dir;
            }
        }
        return UP;
    }

    /** Direction is the way the *tiles* move; the blank moves the other way. */
    public boolean canSlide(int direction) {
        int row = blank / size;
        int col = blank % size;
        switch (direction) {
            case LEFT:
                return col + 1 < size;
            case RIGHT:
                return col - 1 >= 0;
            case UP:
                return row + 1 < size;
            case DOWN:
                return row - 1 >= 0;
            default:
                return false;
        }
    }

    public boolean slide(int direction) {
        return slide(direction, true);
    }

    private boolean slide(int direction, boolean record) {
        if (!canSlide(direction)) {
            return false;
        }
        int row = blank / size;
        int col = blank % size;
        int targetRow = row;
        int targetCol = col;
        switch (direction) {
            case LEFT:
                targetCol = col + 1;
                break;
            case RIGHT:
                targetCol = col - 1;
                break;
            case UP:
                targetRow = row + 1;
                break;
            case DOWN:
                targetRow = row - 1;
                break;
            default:
                return false;
        }
        int from = targetRow * size + targetCol;
        return swap(from, record);
    }

    /**
     * Tapping a tile in the same row or column as the blank slides that whole
     * row/column one cell towards the blank, so a long row can be moved at once.
     */
    public boolean tapTile(int index) {
        if (index < 0 || index >= cells.length || index == blank) {
            return false;
        }
        int row = index / size;
        int col = index % size;
        int blankRow = blank / size;
        int blankCol = blank % size;

        if (row == blankRow) {
            recordHistory();
            if (col > blankCol) {
                for (int c = blankCol; c < col; c++) {
                    cells[row * size + c] = cells[row * size + c + 1];
                }
            } else {
                for (int c = blankCol; c > col; c--) {
                    cells[row * size + c] = cells[row * size + c - 1];
                }
            }
            cells[row * size + col] = 0;
            blank = row * size + col;
            moves++;
            return true;
        }

        if (col == blankCol) {
            recordHistory();
            if (row > blankRow) {
                for (int r = blankRow; r < row; r++) {
                    cells[r * size + col] = cells[(r + 1) * size + col];
                }
            } else {
                for (int r = blankRow; r > row; r--) {
                    cells[r * size + col] = cells[(r - 1) * size + col];
                }
            }
            cells[row * size + col] = 0;
            blank = row * size + col;
            moves++;
            return true;
        }

        return false;
    }

    private boolean swap(int from, boolean record) {
        if (record) {
            recordHistory();
        }
        cells[blank] = cells[from];
        cells[from] = 0;
        blank = from;
        if (record) {
            moves++;
        }
        return true;
    }

    private void recordHistory() {
        int[] snapshot = cells.clone();
        snapshot = append(snapshot, moves);
        history.add(snapshot);
        if (history.size() > 3000) {
            history.remove(0);
        }
    }

    private static int[] append(int[] array, int value) {
        int[] out = new int[array.length + 1];
        System.arraycopy(array, 0, out, 0, array.length);
        out[array.length] = value;
        return out;
    }

    public boolean undo() {
        if (history.isEmpty()) {
            return false;
        }
        int[] snapshot = history.remove(history.size() - 1);
        System.arraycopy(snapshot, 0, cells, 0, cells.length);
        moves = snapshot[snapshot.length - 1];
        blank = indexOfBlank(cells);
        return true;
    }

    public void restart() {
        System.arraycopy(initial, 0, cells, 0, cells.length);
        blank = indexOfBlank(cells);
        moves = 0;
        history.clear();
    }

    public boolean isSolved() {
        for (int i = 0; i < cells.length - 1; i++) {
            if (cells[i] != i + 1) {
                return false;
            }
        }
        return cells[cells.length - 1] == 0;
    }

    private static int indexOfBlank(int[] cells) {
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == 0) {
                return i;
            }
        }
        return cells.length - 1;
    }

    /** Builds a puzzle from a saved state; returns null when the state is invalid. */
    public static NumberPuzzle fromState(int size, int[] cells, int moves) {
        if (size < 3 || size > 5 || cells == null || cells.length != size * size) {
            return null;
        }
        boolean[] seen = new boolean[size * size];
        for (int value : cells) {
            if (value < 0 || value >= size * size || seen[value]) {
                return null;
            }
            seen[value] = true;
        }
        NumberPuzzle puzzle = new NumberPuzzle(size, cells, Math.max(0, moves));
        if (!isSolvable(puzzle.cells, size)) {
            return null;
        }
        return puzzle;
    }

    private static boolean isSolvable(int[] cells, int size) {
        int inversions = 0;
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == 0) {
                continue;
            }
            for (int j = i + 1; j < cells.length; j++) {
                if (cells[j] != 0 && cells[j] < cells[i]) {
                    inversions++;
                }
            }
        }
        if (size % 2 == 1) {
            return inversions % 2 == 0;
        }
        int blankRowFromBottom = size - indexOfBlank(cells) / size;
        return (inversions + blankRowFromBottom) % 2 == 1;
    }

    public int size() {
        return size;
    }

    public int moves() {
        return moves;
    }

    public int blank() {
        return blank;
    }

    public int cell(int index) {
        return cells[index];
    }

    public int[] cellsCopy() {
        return cells.clone();
    }

    public boolean canUndo() {
        return !history.isEmpty();
    }

    /** Test helper: reachable state count check is not needed, but expose BFS solve. */
    static boolean solvableBySearch(NumberPuzzle puzzle, int maxStates) {
        int n = puzzle.size;
        String goal = goalKey(n);
        String start = key(puzzle.cells);
        ArrayDeque<int[]> queue = new ArrayDeque<int[]>();
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        queue.add(puzzle.cells.clone());
        seen.add(start);
        while (!queue.isEmpty() && seen.size() < maxStates) {
            int[] state = queue.poll();
            if (key(state).equals(goal)) {
                return true;
            }
            int blank = indexOfBlank(state);
            int row = blank / n;
            int col = blank % n;
            int[][] offsets = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
            for (int[] offset : offsets) {
                int nr = row + offset[0];
                int nc = col + offset[1];
                if (nr < 0 || nc < 0 || nr >= n || nc >= n) {
                    continue;
                }
                int[] next = state.clone();
                int from = nr * n + nc;
                next[blank] = next[from];
                next[from] = 0;
                String nextKey = key(next);
                if (seen.add(nextKey)) {
                    queue.add(next);
                }
            }
        }
        return false;
    }

    private static String goalKey(int n) {
        int[] goal = new int[n * n];
        for (int i = 0; i < goal.length - 1; i++) {
            goal[i] = i + 1;
        }
        return key(goal);
    }

    private static String key(int[] cells) {
        StringBuilder builder = new StringBuilder(cells.length * 3);
        for (int value : cells) {
            builder.append(value).append(',');
        }
        return builder.toString();
    }
}
