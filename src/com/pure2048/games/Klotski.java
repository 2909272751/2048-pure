package com.pure2048.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Klotski ("Huarong Dao"), classic 4x5 "横刀立马" layout.
 *
 * <p>Blocks slide one cell at a time into empty space; the goal is to walk the
 * 2x2 曹操 block down to the exit at the bottom middle.
 */
public final class Klotski {

    public static final int COLS = 4;
    public static final int ROWS = 5;
    public static final int CAOCAO = 0;

    public static final class Block {
        public final int id;
        public final int w;
        public final int h;
        public final String name;
        int x;
        int y;

        Block(int id, int x, int y, int w, int h, String name) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.name = name;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }
    }

    private final List<Block> blocks = new ArrayList<Block>();
    private final List<int[]> history = new ArrayList<int[]>();
    private int moves;
    private boolean solved;

    public Klotski() {
        restart();
    }

    public void restart() {
        blocks.clear();
        // 张 曹 曹 马
        // 张 曹 曹 马
        // 赵 关 关 黄
        // 赵 兵 兵 黄
        // 兵 空 空 兵
        blocks.add(new Block(0, 1, 0, 2, 2, "曹操"));
        blocks.add(new Block(1, 0, 0, 1, 2, "张飞"));
        blocks.add(new Block(2, 3, 0, 1, 2, "马超"));
        blocks.add(new Block(3, 0, 2, 1, 2, "赵云"));
        blocks.add(new Block(4, 3, 2, 1, 2, "黄忠"));
        blocks.add(new Block(5, 1, 2, 2, 1, "关羽"));
        blocks.add(new Block(6, 1, 3, 1, 1, "兵"));
        blocks.add(new Block(7, 2, 3, 1, 1, "兵"));
        blocks.add(new Block(8, 0, 4, 1, 1, "兵"));
        blocks.add(new Block(9, 3, 4, 1, 1, "兵"));
        moves = 0;
        solved = false;
        history.clear();
    }

    public List<Block> blocks() {
        return Collections.unmodifiableList(blocks);
    }

    public Block block(int id) {
        for (Block block : blocks) {
            if (block.id == id) {
                return block;
            }
        }
        return null;
    }

    public boolean canMove(int id, int dx, int dy) {
        Block moving = block(id);
        if (moving == null) {
            return false;
        }
        if (Math.abs(dx) + Math.abs(dy) != 1) {
            return false;
        }
        int nx = moving.x + dx;
        int ny = moving.y + dy;
        if (nx < 0 || ny < 0 || nx + moving.w > COLS || ny + moving.h > ROWS) {
            return false;
        }
        for (Block other : blocks) {
            if (other == moving) {
                continue;
            }
            if (overlaps(nx, ny, moving.w, moving.h, other.x, other.y, other.w, other.h)) {
                return false;
            }
        }
        return true;
    }

    /** @return true when the block actually moved. */
    public boolean move(int id, int dx, int dy) {
        if (solved || !canMove(id, dx, dy)) {
            return false;
        }
        recordHistory();
        Block moving = block(id);
        moving.x += dx;
        moving.y += dy;
        moves++;
        solved = block(CAOCAO).x == 1 && block(CAOCAO).y == 3;
        return true;
    }

    private static boolean overlaps(int ax, int ay, int aw, int ah,
                                    int bx, int by, int bw, int bh) {
        return ax < bx + bw && bx < ax + aw && ay < by + bh && by < ay + ah;
    }

    private void recordHistory() {
        int[] snapshot = new int[blocks.size() * 2 + 1];
        snapshot[0] = moves;
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            snapshot[1 + i * 2] = block.x;
            snapshot[2 + i * 2] = block.y;
        }
        history.add(snapshot);
        if (history.size() > 2000) {
            history.remove(0);
        }
    }

    public boolean undo() {
        if (history.isEmpty()) {
            return false;
        }
        int[] snapshot = history.remove(history.size() - 1);
        moves = snapshot[0];
        for (int i = 0; i < blocks.size(); i++) {
            blocks.get(i).x = snapshot[1 + i * 2];
            blocks.get(i).y = snapshot[2 + i * 2];
        }
        solved = false;
        return true;
    }

    public int moves() {
        return moves;
    }

    public boolean isSolved() {
        return solved;
    }

    public boolean canUndo() {
        return !history.isEmpty();
    }
}
