package com.pure2048.core;

/**
 * A single, already committed move.
 *
 * <p>Every pre-existing tile gets one entry in {@link #src},
 * {@link #dst}, {@link #values} and {@link #merged}. A merge produces two
 * entries that point at the same destination cell, so the view can slide both
 * tiles into the same spot and then pop the merged value.
 */
public final class MoveResult {

    /** Returned when a gesture does not change the board. */
    public static final MoveResult NONE = new MoveResult(
            new int[0], new int[0], new int[0], new boolean[0], 0,
            new int[0], 0, -1, 0, 0L, false, false);

    public final int[] src;
    public final int[] dst;
    public final int[] values;
    public final boolean[] merged;
    /** Number of valid entries in the arrays above. */
    public final int count;

    public final int[] mergeDsts;
    public final int mergeCount;

    /** Cell of the freshly spawned tile, or -1 when the board is full. */
    public final int spawnCell;
    public final int spawnValue;

    public final long gained;
    public final boolean won;
    public final boolean over;

    MoveResult(int[] src, int[] dst, int[] values, boolean[] merged, int count,
               int[] mergeDsts, int mergeCount, int spawnCell, int spawnValue,
               long gained, boolean won, boolean over) {
        this.src = src;
        this.dst = dst;
        this.values = values;
        this.merged = merged;
        this.count = count;
        this.mergeDsts = mergeDsts;
        this.mergeCount = mergeCount;
        this.spawnCell = spawnCell;
        this.spawnValue = spawnValue;
        this.gained = gained;
        this.won = won;
        this.over = over;
    }

    /** @return true when this describes a real move rather than {@link #NONE}. */
    public boolean moved() {
        return this != NONE;
    }

    /** @return true when the tile that ends up in {@code cell} is a merge. */
    public boolean isMergedDestination(int cell) {
        for (int i = 0; i < mergeCount; i++) {
            if (mergeDsts[i] == cell) {
                return true;
            }
        }
        return false;
    }
}
