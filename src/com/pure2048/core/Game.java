package com.pure2048.core;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Random;

/**
 * Platform independent 2048 engine.
 *
 * <p>Design notes:
 * <ul>
 *   <li>The whole state (board, score, win/lose flags and the complete undo
 *       history) is serialisable, so a game survives process death.</li>
 *   <li>Undo history is unbounded during a session (memory is the only limit);
 *       {@link #write(DataOutputStream)} persists the most recent entries so the
 *       history is still there after a cold start.</li>
 *   <li>Every successful move produces a {@link MoveResult} with the exact
 *       per-tile source/destination mapping. The view uses it to animate tiles
 *       instead of guessing.</li>
 *   <li>No Android dependencies: the engine is unit tested on a plain JVM.</li>
 * </ul>
 */
public final class Game {

    public static final int LEFT = 0;
    public static final int RIGHT = 1;
    public static final int UP = 2;
    public static final int DOWN = 3;

    /** Hard safety cap so a runaway history can never exhaust memory. */
    public static final int MAX_HISTORY = 250_000;

    /** Entries persisted to disk, newest last. In-memory history is unlimited. */
    public static final int PERSISTED_HISTORY = 600;

    private static final int MAGIC = 0x32303438; // "2048"
    private static final int FORMAT = 3;

    private final int size;
    private final int target;
    private final Random random;
    /** lines[direction][line][position] -> cell index, ordered towards the move. */
    private final int[][][] lines;

    private int[] cells;
    private long score;
    private int moves;
    private boolean won;
    private boolean keepPlaying;
    private boolean over;
    private int undoUsed;

    private final ArrayDeque<Snapshot> history = new ArrayDeque<Snapshot>();

    public Game(int size) {
        this(size, System.nanoTime());
    }

    public Game(int size, long seed) {
        this(size, seed, true);
    }

    private Game(int size, long seed, boolean fresh) {
        checkSize(size);
        this.size = size;
        this.target = targetFor(size);
        this.random = new Random(seed);
        this.cells = new int[size * size];
        this.lines = buildLines(size);
        if (fresh) {
            reset();
        }
    }

    private static void checkSize(int size) {
        if (size < 3 || size > 8) {
            throw new IllegalArgumentException("unsupported board size: " + size);
        }
    }

    /** The tile value that counts as a win for the given board size. */
    public static int targetFor(int size) {
        switch (size) {
            case 3:
                return 512;
            case 5:
                return 4096;
            case 6:
                return 8192;
            case 7:
                return 16384;
            case 8:
                return 32768;
            case 4:
            default:
                return 2048;
        }
    }

    private static int[][][] buildLines(int n) {
        int[][][] out = new int[4][n][n];
        for (int line = 0; line < n; line++) {
            for (int pos = 0; pos < n; pos++) {
                out[LEFT][line][pos] = line * n + pos;
                out[RIGHT][line][pos] = line * n + (n - 1 - pos);
                out[UP][line][pos] = pos * n + line;
                out[DOWN][line][pos] = (n - 1 - pos) * n + line;
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ state

    /** Starts a brand new game, discarding the board and the whole history. */
    public void reset() {
        Arrays.fill(cells, 0);
        score = 0L;
        moves = 0;
        won = false;
        keepPlaying = false;
        over = false;
        undoUsed = 0;
        history.clear();
        spawn();
        spawn();
    }

    /**
     * Applies a move.
     *
     * @return the transition description, or {@link MoveResult#NONE} when the
     *         move is not possible (nothing moves or merges).
     */
    public MoveResult move(int direction) {
        if (direction < 0 || direction > 3) {
            throw new IllegalArgumentException("bad direction: " + direction);
        }
        if (over) {
            return MoveResult.NONE;
        }

        final int n = size;
        final int total = n * n;
        int[] next = new int[total];
        int[] src = new int[total];
        int[] dst = new int[total];
        int[] val = new int[total];
        boolean[] merged = new boolean[total];
        int[] mergeDsts = new int[total];
        int tileCount = 0;
        int mergeCount = 0;
        long gained = 0L;
        boolean moved = false;

        int[] lineValues = new int[n];
        int[] linePos = new int[n];

        for (int line = 0; line < n; line++) {
            int[] li = lines[direction][line];

            // Compact the line first: [2, 0, 2, 4] must become [2, 2, 4] so the
            // two 2s can merge. Merging in place without compaction is the
            // classic 2048 bug.
            int count = 0;
            for (int p = 0; p < n; p++) {
                int value = cells[li[p]];
                if (value != 0) {
                    lineValues[count] = value;
                    linePos[count] = p;
                    count++;
                }
            }

            int write = 0;
            int i = 0;
            while (i < count) {
                int v = lineValues[i];
                if (i + 1 < count && lineValues[i + 1] == v) {
                    int mergedValue = v << 1;
                    int dest = li[write];
                    next[dest] = mergedValue;
                    gained += mergedValue;
                    moved = true;

                    src[tileCount] = li[linePos[i]];
                    dst[tileCount] = dest;
                    val[tileCount] = v;
                    merged[tileCount] = true;
                    tileCount++;

                    src[tileCount] = li[linePos[i + 1]];
                    dst[tileCount] = dest;
                    val[tileCount] = v;
                    merged[tileCount] = true;
                    tileCount++;

                    mergeDsts[mergeCount++] = dest;
                    i += 2;
                    write++;
                } else {
                    int dest = li[write];
                    next[dest] = v;
                    if (dest != li[linePos[i]]) {
                        moved = true;
                    }
                    src[tileCount] = li[linePos[i]];
                    dst[tileCount] = dest;
                    val[tileCount] = v;
                    merged[tileCount] = false;
                    tileCount++;
                    i++;
                    write++;
                }
            }
        }

        if (!moved) {
            return MoveResult.NONE;
        }

        history.addLast(new Snapshot(cells, score, moves, won, keepPlaying, over));
        if (history.size() > MAX_HISTORY) {
            history.removeFirst();
        }

        cells = next;
        score += gained;
        moves++;

        int spawnCell = spawn();
        int spawnValue = spawnCell >= 0 ? cells[spawnCell] : 0;

        if (!won) {
            for (int value : cells) {
                if (value >= target) {
                    won = true;
                    break;
                }
            }
        }
        over = !canMove();

        return new MoveResult(src, dst, val, merged, tileCount,
                mergeDsts, mergeCount, spawnCell, spawnValue, gained, won, over);
    }

    private int spawn() {
        int empty = 0;
        for (int value : cells) {
            if (value == 0) {
                empty++;
            }
        }
        if (empty == 0) {
            return -1;
        }
        int picked = random.nextInt(empty);
        int index = -1;
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == 0) {
                if (picked == 0) {
                    index = i;
                    break;
                }
                picked--;
            }
        }
        cells[index] = random.nextInt(10) == 0 ? 4 : 2;
        return index;
    }

    /** @return true when the last move was taken back. */
    public boolean undo() {
        Snapshot snapshot = history.pollLast();
        if (snapshot == null) {
            return false;
        }
        cells = snapshot.cells.clone();
        score = snapshot.score;
        moves = snapshot.moves;
        won = snapshot.won;
        keepPlaying = snapshot.keepPlaying;
        over = snapshot.over;
        undoUsed++;
        return true;
    }

    /** Player keeps playing after reaching the target tile. */
    public boolean continueAfterWin() {
        if (!won) {
            return false;
        }
        keepPlaying = true;
        over = !canMove();
        return over;
    }

    public boolean canMove() {
        for (int value : cells) {
            if (value == 0) {
                return true;
            }
        }
        final int n = size;
        for (int row = 0; row < n; row++) {
            int rowBase = row * n;
            for (int col = 0; col < n; col++) {
                int value = cells[rowBase + col];
                if (col + 1 < n && cells[rowBase + col + 1] == value) {
                    return true;
                }
                if (row + 1 < n && cells[rowBase + n + col] == value) {
                    return true;
                }
            }
        }
        return false;
    }

    public int maxTile() {
        int max = 0;
        for (int value : cells) {
            if (value > max) {
                max = value;
            }
        }
        return max;
    }

    public int size() {
        return size;
    }

    public int target() {
        return target;
    }

    public int[] cellsCopy() {
        return cells.clone();
    }

    public int cell(int row, int col) {
        return cells[row * size + col];
    }

    public long score() {
        return score;
    }

    public int moves() {
        return moves;
    }

    public boolean isWon() {
        return won;
    }

    public boolean isKeepPlaying() {
        return keepPlaying;
    }

    public boolean isOver() {
        return over;
    }

    public int undoUsed() {
        return undoUsed;
    }

    public int historySize() {
        return history.size();
    }

    public boolean canUndo() {
        return !history.isEmpty();
    }

    // ---------------------------------------------------------- persistence

    /** Serialises the game, keeping the most recent {@link #PERSISTED_HISTORY}. */
    public void write(DataOutputStream out) throws IOException {
        write(out, PERSISTED_HISTORY);
    }

    public void write(DataOutputStream out, int maxHistory) throws IOException {
        out.writeInt(MAGIC);
        out.writeByte(FORMAT);
        out.writeByte(size);
        out.writeLong(score);
        out.writeInt(moves);
        out.writeByte(flags());
        for (int value : cells) {
            out.writeInt(value);
        }
        int skip = Math.max(0, history.size() - maxHistory);
        out.writeInt(history.size() - skip);
        Iterator<Snapshot> it = history.iterator();
        for (int i = 0; i < skip; i++) {
            it.next();
        }
        while (it.hasNext()) {
            it.next().write(out);
        }
        out.writeInt(undoUsed);
    }

    public static Game read(DataInputStream in) throws IOException {
        int magic = in.readInt();
        if (magic != MAGIC) {
            throw new IOException("not a 2048 save: bad magic");
        }
        int format = in.readUnsignedByte();
        if (format != FORMAT) {
            throw new IOException("unsupported save format " + format);
        }
        int size = in.readUnsignedByte();
        checkSize(size);
        Game game = new Game(size, 1L, false);

        game.score = in.readLong();
        game.moves = in.readInt();
        int flags = in.readUnsignedByte();
        game.won = (flags & 1) != 0;
        game.keepPlaying = (flags & 2) != 0;
        game.over = (flags & 4) != 0;

        for (int i = 0; i < game.cells.length; i++) {
            int value = in.readInt();
            if (!isTileValue(value)) {
                throw new IOException("corrupt tile " + value + " at " + i);
            }
            game.cells[i] = value;
        }

        int historyCount = in.readInt();
        if (historyCount < 0 || historyCount > MAX_HISTORY) {
            throw new IOException("corrupt history size " + historyCount);
        }
        for (int i = 0; i < historyCount; i++) {
            game.history.addLast(Snapshot.read(in, game.cells.length));
        }
        game.undoUsed = in.readInt();
        return game;
    }

    private int flags() {
        int f = 0;
        if (won) {
            f |= 1;
        }
        if (keepPlaying) {
            f |= 2;
        }
        if (over) {
            f |= 4;
        }
        return f;
    }

    static boolean isTileValue(int value) {
        return value == 0 || (value > 0 && (value & (value - 1)) == 0 && value <= 1 << 30);
    }

    /** Test hook: replaces the board without touching the history. */
    void debugSet(int[] board, long newScore) {
        if (board.length != cells.length) {
            throw new IllegalArgumentException("wrong board length");
        }
        cells = board.clone();
        score = newScore;
        moves = 1;
        won = false;
        keepPlaying = false;
        over = !canMove();
    }

    // -------------------------------------------------------------- snapshot

    static final class Snapshot {
        final int[] cells;
        final long score;
        final int moves;
        final boolean won;
        final boolean keepPlaying;
        final boolean over;

        Snapshot(int[] cells, long score, int moves, boolean won, boolean keepPlaying, boolean over) {
            this.cells = cells.clone();
            this.score = score;
            this.moves = moves;
            this.won = won;
            this.keepPlaying = keepPlaying;
            this.over = over;
        }

        void write(DataOutputStream out) throws IOException {
            for (int value : cells) {
                out.writeInt(value);
            }
            out.writeLong(score);
            out.writeInt(moves);
            int f = 0;
            if (won) {
                f |= 1;
            }
            if (keepPlaying) {
                f |= 2;
            }
            if (over) {
                f |= 4;
            }
            out.writeByte(f);
        }

        static Snapshot read(DataInputStream in, int length) throws IOException {
            int[] cells = new int[length];
            for (int i = 0; i < length; i++) {
                int value = in.readInt();
                if (!isTileValue(value)) {
                    throw new IOException("corrupt history tile");
                }
                cells[i] = value;
            }
            long score = in.readLong();
            int moves = in.readInt();
            int f = in.readUnsignedByte();
            return new Snapshot(cells, score, moves, (f & 1) != 0, (f & 2) != 0, (f & 4) != 0);
        }
    }
}
