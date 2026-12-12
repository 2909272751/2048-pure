package com.pure2048.games;

import java.util.Random;

/**
 * Tetris rules: a 10x20 field, seven tetrominoes, clockwise rotation with simple
 * wall kicks, line clearing, and a level curve that speeds gravity up.
 *
 * The engine owns no timing and no drawing, so it can be driven from tests as well
 * as from the view.
 */
public final class Tetris {

    public static final int COLS = 10;
    public static final int ROWS = 20;
    public static final int PIECES = 7;

    /** Pressing the "next" hint or the hard drop button counts as a deliberate drop. */
    private static final long[] GRAVITY_MS = {
            800, 720, 630, 550, 470, 380, 300, 220, 160, 120,
            90, 70, 50, 40, 30
    };

    private static final int[][][] BASE = {
            // I
            {{0, 0, 0, 0}, {1, 1, 1, 1}, {0, 0, 0, 0}, {0, 0, 0, 0}},
            // O
            {{1, 1}, {1, 1}},
            // T
            {{0, 1, 0}, {1, 1, 1}, {0, 0, 0}},
            // S
            {{0, 1, 1}, {1, 1, 0}, {0, 0, 0}},
            // Z
            {{1, 1, 0}, {0, 1, 1}, {0, 0, 0}},
            // J
            {{1, 0, 0}, {1, 1, 1}, {0, 0, 0}},
            // L
            {{0, 0, 1}, {1, 1, 1}, {0, 0, 0}}
    };

    /** ROT[piece][rotation] is the occupied-cell matrix for that orientation. */
    private static final int[][][][] ROT;

    static {
        ROT = new int[PIECES][4][][];
        for (int piece = 0; piece < PIECES; piece++) {
            int[][] matrix = BASE[piece];
            ROT[piece][0] = matrix;
            for (int rot = 1; rot < 4; rot++) {
                matrix = rotateClockwise(matrix);
                ROT[piece][rot] = matrix;
            }
        }
    }

    private static int[][] rotateClockwise(int[][] in) {
        int n = in.length;
        int[][] out = new int[n][n];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                out[y][x] = in[n - 1 - x][y];
            }
        }
        return out;
    }

    private final int[] field = new int[COLS * ROWS];
    private final Random random;
    private final int[] bag = new int[PIECES];

    private int piece;
    private int nextPiece;
    private int rotation;
    private int px;
    private int py;
    private int lines;
    private int score;
    private int level = 1;
    private int bagCursor = PIECES;
    private boolean over;
    private long gravityAccum;

    public Tetris(long seed) {
        random = new Random(seed);
        refillBag();
        nextPiece = takeFromBag();
        spawn();
    }

    private void refillBag() {
        for (int i = 0; i < PIECES; i++) {
            bag[i] = i;
        }
        // Fisher-Yates so every piece appears once per bag, which keeps runs fair.
        for (int i = PIECES - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int tmp = bag[i];
            bag[i] = bag[j];
            bag[j] = tmp;
        }
        bagCursor = 0;
    }

    private int takeFromBag() {
        if (bagCursor >= PIECES) {
            refillBag();
        }
        return bag[bagCursor++];
    }

    private void spawn() {
        piece = nextPiece;
        nextPiece = takeFromBag();
        rotation = 0;
        px = 3;
        py = 0;
        gravityAccum = 0L;
        if (collides(piece, rotation, px, py)) {
            // No room at the top: the stack reached the ceiling.
            over = true;
        }
    }

    public int cell(int col, int row) {
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) {
            return 0;
        }
        return field[row * COLS + col];
    }

    public int pieceCell(int col, int row) {
        if (over) {
            return 0;
        }
        int[][] matrix = ROT[piece][rotation];
        int n = matrix.length;
        int mx = col - px;
        int my = row - py;
        if (mx < 0 || my < 0 || mx >= n || my >= n) {
            return 0;
        }
        return matrix[my][mx];
    }

    public int piece() {
        return piece;
    }

    public int nextPiece() {
        return nextPiece;
    }

    public int score() {
        return score;
    }

    public int lines() {
        return lines;
    }

    public int level() {
        return level;
    }

    public boolean isOver() {
        return over;
    }

    /** Drop interval for the current level, in milliseconds. */
    public long gravityMs() {
        int index = Math.min(GRAVITY_MS.length - 1, Math.max(0, level - 1));
        return GRAVITY_MS[index];
    }

    private boolean collides(int pieceIndex, int rot, int x, int y) {
        int[][] matrix = ROT[pieceIndex][rot];
        int n = matrix.length;
        for (int my = 0; my < n; my++) {
            for (int mx = 0; mx < n; mx++) {
                if (matrix[my][mx] == 0) {
                    continue;
                }
                int col = x + mx;
                int row = y + my;
                // Walls and floor block; a cell above the top is allowed while spawning.
                if (col < 0 || col >= COLS || row >= ROWS) {
                    return true;
                }
                if (row >= 0 && field[row * COLS + col] != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean move(int dx) {
        if (over) {
            return false;
        }
        if (!collides(piece, rotation, px + dx, py)) {
            px += dx;
            return true;
        }
        return false;
    }

    /** Rotates clockwise, nudging sideways when flush against a wall. */
    public boolean rotate() {
        if (over) {
            return false;
        }
        int next = (rotation + 1) % 4;
        int[] kicks = {0, -1, 1, -2, 2};
        for (int kick : kicks) {
            if (!collides(piece, next, px + kick, py)) {
                rotation = next;
                px += kick;
                return true;
            }
        }
        return false;
    }

    /** Advances one cell downwards; returns false when it locks. */
    public boolean step() {
        if (over) {
            return false;
        }
        if (!collides(piece, rotation, px, py + 1)) {
            py++;
            return true;
        }
        lock();
        return false;
    }

    /** Advances by elapsed time, dropping as many cells as the level allows. */
    public void tick(long elapsedMs) {
        if (over) {
            return;
        }
        gravityAccum += elapsedMs;
        long limit = gravityMs();
        while (gravityAccum >= limit && !over) {
            gravityAccum -= limit;
            if (!step()) {
                break;
            }
        }
    }

    public void hardDrop() {
        if (over) {
            return;
        }
        int dropped = 0;
        while (!collides(piece, rotation, px, py + 1)) {
            py++;
            dropped++;
        }
        score += dropped * 2;
        lock();
    }

    private void lock() {
        int[][] matrix = ROT[piece][rotation];
        int n = matrix.length;
        for (int my = 0; my < n; my++) {
            for (int mx = 0; mx < n; mx++) {
                if (matrix[my][mx] == 0) {
                    continue;
                }
                int col = px + mx;
                int row = py + my;
                if (row >= 0 && row < ROWS && col >= 0 && col < COLS) {
                    field[row * COLS + col] = piece + 1;
                }
            }
        }
        int cleared = clearLines();
        if (cleared > 0) {
            lines += cleared;
            score += scoreFor(cleared) * level;
            int newLevel = lines / 10 + 1;
            if (newLevel > level) {
                level = newLevel;
            }
        }
        spawn();
    }

    private static int scoreFor(int lines) {
        switch (lines) {
            case 1:
                return 100;
            case 2:
                return 300;
            case 3:
                return 500;
            case 4:
                return 800;
            default:
                return 0;
        }
    }

    private int clearLines() {
        int cleared = 0;
        int writeRow = ROWS - 1;
        for (int readRow = ROWS - 1; readRow >= 0; readRow--) {
            boolean full = true;
            for (int col = 0; col < COLS; col++) {
                if (field[readRow * COLS + col] == 0) {
                    full = false;
                    break;
                }
            }
            if (full) {
                cleared++;
                continue;
            }
            if (writeRow != readRow) {
                for (int col = 0; col < COLS; col++) {
                    field[writeRow * COLS + col] = field[readRow * COLS + col];
                }
            }
            writeRow--;
        }
        // Everything above writeRow is empty after the compaction above.
        for (int row = 0; row <= writeRow && row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                field[row * COLS + col] = 0;
            }
        }
        return cleared;
    }

    // ------------------------------------------------------ package-private seams
    // Used by the JVM tests to build deterministic scenarios; not part of the
    // gameplay API and never called from the view.

    /** Marks a whole row as filled so the clearing path can be exercised. */
    void fillRowForTest(int row, int value) {
        if (row < 0 || row >= ROWS) {
            return;
        }
        for (int col = 0; col < COLS; col++) {
            field[row * COLS + col] = value;
        }
    }

    /** Forces the upcoming piece so shape-specific scenarios are reproducible. */
    void forceNextPieceForTest(int pieceIndex) {
        if (pieceIndex >= 0 && pieceIndex < PIECES) {
            nextPiece = pieceIndex;
        }
    }

    /** Lowest row the current piece would occupy, for a landing preview. */
    public int ghostRow() {
        if (over) {
            return py;
        }
        int row = py;
        while (!collides(piece, rotation, px, row + 1)) {
            row++;
        }
        return row;
    }

    public int pieceX() {
        return px;
    }

    public int pieceY() {
        return py;
    }

    public int rotation() {
        return rotation;
    }
}
