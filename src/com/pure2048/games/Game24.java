package com.pure2048.games;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 24-point puzzle engine: four cards must be combined with + - * / into exactly 24.
 *
 * <p>The player merges two live cards at a time (the classic pairwise style), so
 * every move halves the number of visible values. Arithmetic is exact rational,
 * never floating point, so results like 1/3 stay precise.
 */
public final class Game24 {

    /** Ranks are 1..13 (A, 2..10, J, Q, K). */
    public static final int MIN_RANK = 1;
    public static final int MAX_RANK = 13;
    public static final int TARGET = 24;

    private final Random random;

    private final int[] ranks = new int[4];
    private int[] nums = new int[4];
    private int[] dens = new int[4];
    private boolean[] alive = new boolean[4];
    private String[] expr = new String[4];

    private final List<int[]> snapshots = new ArrayList<int[]>();
    private final List<String[]> exprSnapshots = new ArrayList<String[]>();
    private boolean solved;

    public Game24() {
        this(System.nanoTime());
    }

    public Game24(long seed) {
        this.random = new Random(seed);
        newRound();
    }

    /** Deals a fresh four-card hand that is guaranteed solvable. */
    public void newRound() {
        int guard = 0;
        do {
            for (int i = 0; i < 4; i++) {
                ranks[i] = MIN_RANK + random.nextInt(MAX_RANK - MIN_RANK + 1);
            }
        } while (!hasSolution(ranks) && guard++ < 400);
        reset();
    }

    private void reset() {
        for (int i = 0; i < 4; i++) {
            nums[i] = ranks[i];
            dens[i] = 1;
            alive[i] = true;
            expr[i] = rankLabel(ranks[i]);
        }
        snapshots.clear();
        exprSnapshots.clear();
        solved = false;
    }

    public int[] ranks() {
        return ranks.clone();
    }

    public int aliveCount() {
        int count = 0;
        for (boolean a : alive) {
            if (a) {
                count++;
            }
        }
        return count;
    }

    public boolean isSolved() {
        return solved;
    }

    /** Whether the card at this slot is still in play. */
    public boolean isAlive(int slot) {
        return alive[slot];
    }

    /** Current exact value of a slot as a readable string. */
    public String valueText(int slot) {
        return fractionText(nums[slot], dens[slot]);
    }

    /** The expression built so far for a slot. */
    public String exprText(int slot) {
        return expr[slot];
    }

    /**
     * Merges two slots with an operator. The first argument is the left operand.
     *
     * @return true when the merge was legal; false for a dead slot, division by
     *         zero, or when only one value would remain without reaching 24.
     */
    public boolean combine(int leftSlot, int rightSlot, char op) {
        if (solved || leftSlot == rightSlot) {
            return false;
        }
        if (leftSlot < 0 || leftSlot >= 4 || rightSlot < 0 || rightSlot >= 4) {
            return false;
        }
        if (!alive[leftSlot] || !alive[rightSlot]) {
            return false;
        }
        if (aliveCount() <= 1) {
            return false;
        }
        int ln = nums[leftSlot];
        int ld = dens[leftSlot];
        int rn = nums[rightSlot];
        int rd = dens[rightSlot];

        int outN;
        int outD;
        switch (op) {
            case '+':
                outN = ln * rd + rn * ld;
                outD = ld * rd;
                break;
            case '-':
                outN = ln * rd - rn * ld;
                outD = ld * rd;
                break;
            case '*':
                outN = ln * rn;
                outD = ld * rd;
                break;
            case '/':
                if (rn == 0) {
                    return false;
                }
                outN = ln * rd;
                outD = ld * rn;
                break;
            default:
                return false;
        }
        if (outD == 0) {
            return false;
        }
        // Reduce so texts stay short.
        int gcd = gcd(Math.abs(outN), Math.abs(outD));
        if (gcd > 1) {
            outN /= gcd;
            outD /= gcd;
        }
        if (outD < 0) {
            outN = -outN;
            outD = -outD;
        }

        saveSnapshot();
        nums[leftSlot] = outN;
        dens[leftSlot] = outD;
        expr[leftSlot] = "(" + expr[leftSlot] + " " + op + " " + expr[rightSlot] + ")";
        alive[rightSlot] = false;

        if (aliveCount() == 1) {
            solved = outD == 1 && outN == TARGET;
        }
        return true;
    }

    /** Steps the last merge back. */
    public boolean undo() {
        if (snapshots.isEmpty()) {
            return false;
        }
        int[] state = snapshots.remove(snapshots.size() - 1);
        String[] texts = exprSnapshots.remove(exprSnapshots.size() - 1);
        for (int i = 0; i < 4; i++) {
            nums[i] = state[i * 2];
            dens[i] = state[i * 2 + 1];
            alive[i] = state[8 + i] == 1;
            expr[i] = texts[i];
        }
        solved = false;
        return true;
    }

    public boolean canUndo() {
        return !snapshots.isEmpty();
    }

    private void saveSnapshot() {
        int[] state = new int[12];
        for (int i = 0; i < 4; i++) {
            state[i * 2] = nums[i];
            state[i * 2 + 1] = dens[i];
            state[8 + i] = alive[i] ? 1 : 0;
        }
        snapshots.add(state);
        exprSnapshots.add(expr.clone());
    }

    /** Restarts the same four cards. */
    public void restart() {
        reset();
    }

    // ------------------------------------------------------------- solver

    public static String rankLabel(int rank) {
        switch (rank) {
            case 1: return "A";
            case 11: return "J";
            case 12: return "Q";
            case 13: return "K";
            default: return String.valueOf(rank);
        }
    }

    /** True when some arrangement reaches 24. */
    public static boolean hasSolution(int[] ranks) {
        return findSolution(ranks) != null;
    }

    /**
     * Finds one solution, returned as a parenthesised expression, or null.
     * Enumerates all permutations, the five parenthetical shapes and all
     * operator triples with exact rational arithmetic.
     */
    public static String findSolution(int[] ranks) {
        int[] order = {0, 1, 2, 3};
        char[] ops = {'+', '-', '*', '/'};
        boolean[] used = new boolean[4];
        long[] seq = new long[4];
        return permute(ranks, used, seq, 0, ops);
    }

    private static String permute(int[] ranks, boolean[] used, long[] seq, int depth, char[] ops) {
        if (depth == 4) {
            return tryShapes(seq, ops);
        }
        for (int i = 0; i < 4; i++) {
            if (used[i]) {
                continue;
            }
            used[i] = true;
            seq[depth] = pack(ranks[i], 1);
            String found = permute(ranks, used, seq, depth + 1, ops);
            used[i] = false;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static String tryShapes(long[] seq, char[] ops) {
        long a = seq[0];
        long b = seq[1];
        long c = seq[2];
        long d = seq[3];
        int[] o0 = {0, 1, 2, 3};
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                for (int k = 0; k < 4; k++) {
                    char x = ops[i];
                    char y = ops[j];
                    char z = ops[k];
                    // ((a b) c) d
                    String r = shape1(a, b, c, d, x, y, z);
                    if (r != null) {
                        return r;
                    }
                    // (a (b c)) d
                    r = shape2(a, b, c, d, x, y, z);
                    if (r != null) {
                        return r;
                    }
                    // a ((b c) d)
                    r = shape3(a, b, c, d, x, y, z);
                    if (r != null) {
                        return r;
                    }
                    // a (b (c d))
                    r = shape4(a, b, c, d, x, y, z);
                    if (r != null) {
                        return r;
                    }
                    // (a b) (c d)
                    r = shape5(a, b, c, d, x, y, z);
                    if (r != null) {
                        return r;
                    }
                }
            }
        }
        return null;
    }

    private static String shape1(long a, long b, long c, long d, char x, char y, char z) {
        long t = apply(a, b, x);
        if (t == INVALID) {
            return null;
        }
        t = apply(t, c, y);
        if (t == INVALID) {
            return null;
        }
        t = apply(t, d, z);
        if (t == INVALID) {
            return null;
        }
        return isTarget(t) ? "((" + txt(a) + x + txt(b) + ")" + y + txt(c) + ")" + z + txt(d) : null;
    }

    private static String shape2(long a, long b, long c, long d, char x, char y, char z) {
        long t = apply(b, c, y);
        if (t == INVALID) {
            return null;
        }
        t = apply(a, t, x);
        if (t == INVALID) {
            return null;
        }
        t = apply(t, d, z);
        if (t == INVALID) {
            return null;
        }
        return isTarget(t) ? "(" + txt(a) + x + "(" + txt(b) + y + txt(c) + "))" + z + txt(d) : null;
    }

    private static String shape3(long a, long b, long c, long d, char x, char y, char z) {
        long t = apply(b, c, y);
        if (t == INVALID) {
            return null;
        }
        t = apply(t, d, z);
        if (t == INVALID) {
            return null;
        }
        t = apply(a, t, x);
        if (t == INVALID) {
            return null;
        }
        return isTarget(t) ? txt(a) + x + "((" + txt(b) + y + txt(c) + ")" + z + txt(d) + ")" : null;
    }

    private static String shape4(long a, long b, long c, long d, char x, char y, char z) {
        long t = apply(c, d, z);
        if (t == INVALID) {
            return null;
        }
        t = apply(b, t, y);
        if (t == INVALID) {
            return null;
        }
        t = apply(a, t, x);
        if (t == INVALID) {
            return null;
        }
        return isTarget(t) ? txt(a) + x + "(" + txt(b) + y + "(" + txt(c) + z + txt(d) + "))" : null;
    }

    private static String shape5(long a, long b, long c, long d, char x, char y, char z) {
        long left = apply(a, b, x);
        if (left == INVALID) {
            return null;
        }
        long right = apply(c, d, z);
        if (right == INVALID) {
            return null;
        }
        long t = apply(left, right, y);
        if (t == INVALID) {
            return null;
        }
        return isTarget(t) ? "(" + txt(a) + x + txt(b) + ")" + y + "(" + txt(c) + z + txt(d) + ")" : null;
    }

    private static final long INVALID = Long.MIN_VALUE;

    /** Rational apply; result is packed as num<<32 (signed) with den in low bits. */
    private static long apply(long left, long right, char op) {
        int ln = (int) (left >> 32);
        int ld = (int) (left & 0xFFFFFFFFL);
        int rn = (int) (right >> 32);
        int rd = (int) (right & 0xFFFFFFFFL);
        int n;
        int d;
        switch (op) {
            case '+':
                n = ln * rd + rn * ld;
                d = ld * rd;
                break;
            case '-':
                n = ln * rd - rn * ld;
                d = ld * rd;
                break;
            case '*':
                n = ln * rn;
                d = ld * rd;
                break;
            case '/':
                if (rn == 0) {
                    return INVALID;
                }
                n = ln * rd;
                d = ld * rn;
                break;
            default:
                return INVALID;
        }
        if (d == 0) {
            return INVALID;
        }
        int gcd = gcd(Math.abs(n), Math.abs(d));
        if (gcd > 0) {
            n /= gcd;
            d /= gcd;
        }
        if (d < 0) {
            n = -n;
            d = -d;
        }
        return pack(n, d);
    }

    private static long pack(int num, int den) {
        return ((long) num << 32) | (den & 0xFFFFFFFFL);
    }

    private static boolean isTarget(long value) {
        int n = (int) (value >> 32);
        int d = (int) (value & 0xFFFFFFFFL);
        return n == TARGET && d == 1;
    }

    private static String txt(long value) {
        int n = (int) (value >> 32);
        int d = (int) (value & 0xFFFFFFFFL);
        return fractionText(n, d);
    }

    static String fractionText(int n, int d) {
        if (d == 1) {
            return String.valueOf(n);
        }
        return n + "/" + d;
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return a == 0 ? 1 : a;
    }
}
