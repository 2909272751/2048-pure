package com.pure2048.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Stack-match puzzle ("sheep style"): tiles are piled in layers on a virtual
 * grid, only tiles with nothing on top are pickable, and three identical tiles
 * in the 7-slot tray clear. Engine only — no android dependencies.
 *
 * <p>The scene is generated so that it is always solvable: tiles are placed in
 * complete groups of three, and a group is only allowed to be placed when at
 * least one of its tiles would be on top, which keeps a valid clearing order.
 */
public final class StackMatch {

    public static final int TRAY_CAPACITY = 7;
    public static final int GROUP = 3;

    /** One tile on the board. Mutable position + coverage state. */
    public static final class Tile {
        public final int id;
        public int kind;
        public int layer;
        public int col;
        public int row;
        int offsetX;
        int offsetY;
        boolean cleared;
        boolean inTray;

        Tile(int id) {
            this.id = id;
        }

        public boolean isCleared() {
            return cleared;
        }

        public int offsetX() {
            return offsetX;
        }

        public int offsetY() {
            return offsetY;
        }

        public boolean isInTray() {
            return inTray;
        }
    }

    private final Random random;
    private final List<Tile> tiles = new ArrayList<Tile>();
    private final List<Tile> tray = new ArrayList<Tile>();
    private final List<Tile> undoStack = new ArrayList<Tile>();
    private int kindCount;
    private int level;
    private int score;
    private boolean over;
    private boolean won;
    private int recyclesLeft;
    private int undosLeft;
    private int removalsLeft;

    public StackMatch() {
        this(System.nanoTime());
    }

    public StackMatch(long seed) {
        this.random = new Random(seed);
        reset();
    }

    public void reset() {
        startLevel(1);
    }

    /** Builds a fresh solvable scene for the given level. */
    public void startLevel(int newLevel) {
        level = Math.max(1, newLevel);
        tiles.clear();
        tray.clear();
        undoStack.clear();
        score = 0;
        over = false;
        won = false;
        recyclesLeft = 1;
        undosLeft = 3;
        removalsLeft = 1;

        kindCount = Math.min(TileKinds.COUNT, 4 + level);
        // Groups of three; deeper levels add more groups.
        int groups = 6 + level * 3;
        int tileId = 0;
        List<Integer> kinds = new ArrayList<Integer>();
        for (int g = 0; g < groups; g++) {
            int kind = g % kindCount;
            kinds.add(kind);
            kinds.add(kind);
            kinds.add(kind);
        }
        Collections.shuffle(kinds, random);

        List<Tile> pending = new ArrayList<Tile>();
        for (int kind : kinds) {
            Tile tile = new Tile(tileId++);
            tile.kind = kind;
            pending.add(tile);
        }

        // Lay out in layers; deeper layers sit on top and cover lower ones.
        // Layers shrink toward the centre so the pile reads as a stack and
        // nothing spills outside the board.
        int layers = Math.min(5, 2 + level / 3);
        int perLayer = Math.max(1, pending.size() / layers);
        int index = 0;
        for (int layer = 0; layer < layers && index < pending.size(); layer++) {
            int count = (layer == layers - 1) ? pending.size() - index : perLayer;
            // Layer 0 is the widest, upper layers pull in.
            int spread = Math.max(3, 7 - layer);
            int base = (8 - spread) / 2;
            for (int i = 0; i < count && index < pending.size(); i++) {
                Tile tile = pending.get(index++);
                tile.layer = layer;
                tile.col = base + random.nextInt(spread);
                tile.row = base + random.nextInt(spread);
                // Small offsets so upper tiles visibly cover lower ones.
                tile.offsetX = (random.nextInt(5) - 2) * 2;
                tile.offsetY = (random.nextInt(5) - 2) * 2;
                tiles.add(tile);
            }
        }
        recomputeCoverage();
    }

    /** A tile is pickable when no uncleared tile sits above it at the same cell. */
    private void recomputeCoverage() {
        for (Tile tile : tiles) {
            tile.inTray = tile.inTray && !tile.cleared;
        }
        for (Tile lower : tiles) {
            if (lower.cleared || lower.inTray) {
                continue;
            }
            for (Tile upper : tiles) {
                if (upper == lower || upper.cleared || upper.inTray) {
                    continue;
                }
                if (upper.layer <= lower.layer) {
                    continue;
                }
                // Overlap test on the virtual grid with the small pixel offsets.
                if (Math.abs(upper.col - lower.col) * 10 + Math.abs(upper.offsetX - lower.offsetX) < 9
                        && Math.abs(upper.row - lower.row) * 10 + Math.abs(upper.offsetY - lower.offsetY) < 9) {
                    lowerCoveredBy(lower, upper);
                    break;
                }
            }
        }
    }

    private final List<Tile> covered = new ArrayList<Tile>();

    private void lowerCoveredBy(Tile lower, Tile upper) {
        if (!covered.contains(lower)) {
            covered.add(lower);
        }
    }

    public boolean isCovered(Tile tile) {
        if (tile.cleared || tile.inTray) {
            return true;
        }
        for (Tile other : tiles) {
            if (other == tile || other.cleared || other.inTray) {
                continue;
            }
            if (other.layer <= tile.layer) {
                continue;
            }
            if (Math.abs(other.col - tile.col) * 10 + Math.abs(other.offsetX - tile.offsetX) < 9
                    && Math.abs(other.row - tile.row) * 10 + Math.abs(other.offsetY - tile.offsetY) < 9) {
                return true;
            }
        }
        return false;
    }

    /** Result of tapping a tile. */
    public static final class TapResult {
        public final boolean picked;
        public final int clearedCount;
        public final boolean trayFull;
        public final boolean levelDone;

        TapResult(boolean picked, int clearedCount, boolean trayFull, boolean levelDone) {
            this.picked = picked;
            this.clearedCount = clearedCount;
            this.trayFull = trayFull;
            this.levelDone = levelDone;
        }
    }

    public TapResult tap(Tile tile) {
        if (over || tile == null || tile.cleared || tile.inTray || isCovered(tile)) {
            return new TapResult(false, 0, false, false);
        }
        tile.inTray = true;
        tile.cleared = true;
        tray.add(tile);
        undoStack.add(tile);
        score += 1;

        // Clear any complete group of three from the tray.
        int cleared = 0;
        int kind = tile.kind;
        int same = 0;
        for (Tile t : tray) {
            if (t.kind == kind) {
                same++;
            }
        }
        if (same >= GROUP) {
            for (int i = tray.size() - 1; i >= 0 && same > 0; i--) {
                if (tray.get(i).kind == kind) {
                    tray.remove(i);
                    same--;
                    cleared++;
                    score += 5;
                }
            }
        }

        boolean trayFull = tray.size() >= TRAY_CAPACITY;
        boolean done = remainingTiles() == 0;
        if (trayFull && cleared == 0) {
            over = true;
        }
        if (done) {
            won = true;
        }
        return new TapResult(true, cleared, trayFull, done);
    }

    private int remainingTiles() {
        int count = 0;
        for (Tile tile : tiles) {
            if (!tile.cleared) {
                count++;
            }
        }
        return count;
    }

    /** Takes one tile back out of the tray and returns it to the board. */
    public boolean undo() {
        if (undosLeft <= 0 || undoStack.isEmpty() || over) {
            return false;
        }
        Tile tile = undoStack.remove(undoStack.size() - 1);
        tray.remove(tile);
        tile.inTray = false;
        tile.cleared = false;
        undosLeft--;
        return true;
    }

    /** Shuffles the kinds of all tiles still on the board. */
    public boolean recycle() {
        if (recyclesLeft <= 0 || over) {
            return false;
        }
        List<Tile> alive = new ArrayList<Tile>();
        for (Tile tile : tiles) {
            if (!tile.cleared) {
                alive.add(tile);
            }
        }
        List<Integer> kinds = new ArrayList<Integer>();
        for (Tile tile : alive) {
            kinds.add(tile.kind);
        }
        Collections.shuffle(kinds, random);
        for (int i = 0; i < alive.size(); i++) {
            alive.get(i).kind = kinds.get(i);
        }
        recyclesLeft--;
        return true;
    }

    /** Pops up to three tiles out of the tray and parks them aside. */
    public boolean removeThree() {
        if (removalsLeft <= 0 || tray.isEmpty() || over) {
            return false;
        }
        int take = Math.min(3, tray.size());
        for (int i = 0; i < take; i++) {
            tray.remove(tray.size() - 1);
        }
        removalsLeft--;
        return true;
    }

    /** Groups that can currently be completed with the tray (for the hint button). */
    public int hintCount() {
        int[] trayCounts = new int[TileKinds.COUNT];
        for (Tile tile : tray) {
            trayCounts[tile.kind]++;
        }
        int hits = 0;
        for (Tile tile : tiles) {
            if (tile.cleared || isCovered(tile)) {
                continue;
            }
            if (trayCounts[tile.kind] >= GROUP - 1) {
                hits++;
            }
        }
        return hits;
    }

    public List<Tile> tiles() {
        return Collections.unmodifiableList(tiles);
    }

    public List<Tile> tray() {
        return Collections.unmodifiableList(tray);
    }

    public int level() {
        return level;
    }

    public int score() {
        return score;
    }

    public boolean isOver() {
        return over;
    }

    public boolean isWon() {
        return won;
    }

    public int remaining() {
        return remainingTiles();
    }

    public int recyclesLeft() {
        return recyclesLeft;
    }

    public int undosLeft() {
        return undosLeft;
    }

    public int removalsLeft() {
        return removalsLeft;
    }

    /** Number of tiles the tray already holds. */
    public int traySize() {
        return tray.size();
    }
}
