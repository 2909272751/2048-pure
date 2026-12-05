package com.pure2048.games;

import java.util.ArrayList;
import java.util.List;

/**
 * Sokoban: push every box onto a target. Small, deterministic and easy to
 * unit test, so the whole ruleset lives here instead of in the view.
 */
public final class Sokoban {

    public static final int UP = 0;
    public static final int RIGHT = 1;
    public static final int DOWN = 2;
    public static final int LEFT = 3;

    private final int width;
    private final int height;
    private final boolean[] walls;
    private final boolean[] targets;
    private final int[] initialBoxes;
    private final int initialPlayer;

    private int[] boxes;
    private int player;
    private int moves;
    private int pushes;
    private boolean solved;
    private final List<int[]> history = new ArrayList<int[]>();

    private Sokoban(int width, int height, boolean[] walls, boolean[] targets,
                    int[] boxes, int player) {
        this.width = width;
        this.height = height;
        this.walls = walls;
        this.targets = targets;
        this.initialBoxes = boxes.clone();
        this.initialPlayer = player;
        this.boxes = boxes.clone();
        this.player = player;
        this.solved = computeSolved();
    }

    public static Sokoban parse(String[] map) {
        int height = map.length;
        int width = 0;
        for (String line : map) {
            width = Math.max(width, line.length());
        }
        boolean[] walls = new boolean[width * height];
        boolean[] targets = new boolean[width * height];
        List<Integer> boxList = new ArrayList<Integer>();
        int player = -1;

        for (int y = 0; y < height; y++) {
            String line = map[y];
            for (int x = 0; x < width; x++) {
                char c = x < line.length() ? line.charAt(x) : ' ';
                int index = y * width + x;
                switch (c) {
                    case '#':
                        walls[index] = true;
                        break;
                    case '.':
                        targets[index] = true;
                        break;
                    case '$':
                        boxList.add(index);
                        break;
                    case '*':
                        boxList.add(index);
                        targets[index] = true;
                        break;
                    case '@':
                        player = index;
                        break;
                    case '+':
                        player = index;
                        targets[index] = true;
                        break;
                    default:
                        break;
                }
            }
        }
        if (player < 0) {
            throw new IllegalArgumentException("level has no player");
        }
        int[] boxes = new int[boxList.size()];
        for (int i = 0; i < boxes.length; i++) {
            boxes[i] = boxList.get(i);
        }
        Sokoban sokoban = new Sokoban(width, height, walls, targets, boxes, player);
        if (sokoban.boxes.length != sokoban.countTargets()) {
            throw new IllegalArgumentException("boxes and targets do not match");
        }
        return sokoban;
    }

    private int countTargets() {
        int count = 0;
        for (boolean target : targets) {
            if (target) {
                count++;
            }
        }
        return count;
    }

    public boolean move(int direction) {
        if (solved) {
            return false;
        }
        int dx = 0;
        int dy = 0;
        switch (direction) {
            case UP:
                dy = -1;
                break;
            case DOWN:
                dy = 1;
                break;
            case LEFT:
                dx = -1;
                break;
            case RIGHT:
                dx = 1;
                break;
            default:
                return false;
        }
        int px = player % width;
        int py = player / width;
        int nx = px + dx;
        int ny = py + dy;
        if (!inside(nx, ny) || walls[ny * width + nx]) {
            return false;
        }
        int target = ny * width + nx;
        int boxIndex = boxAt(target);
        if (boxIndex >= 0) {
            int bx = nx + dx;
            int by = ny + dy;
            if (!inside(bx, by) || walls[by * width + bx]) {
                return false;
            }
            int boxTarget = by * width + bx;
            if (boxAt(boxTarget) >= 0) {
                return false;
            }
            recordHistory();
            boxes[boxIndex] = boxTarget;
            player = target;
            moves++;
            pushes++;
            solved = computeSolved();
            return true;
        }
        recordHistory();
        player = target;
        moves++;
        solved = computeSolved();
        return true;
    }

    private void recordHistory() {
        int[] snapshot = new int[boxes.length + 3];
        snapshot[0] = player;
        snapshot[1] = moves;
        snapshot[2] = pushes;
        System.arraycopy(boxes, 0, snapshot, 3, boxes.length);
        history.add(snapshot);
        if (history.size() > 5000) {
            history.remove(0);
        }
    }

    public boolean undo() {
        if (history.isEmpty()) {
            return false;
        }
        int[] snapshot = history.remove(history.size() - 1);
        player = snapshot[0];
        moves = snapshot[1];
        pushes = snapshot[2];
        System.arraycopy(snapshot, 3, boxes, 0, boxes.length);
        solved = computeSolved();
        return true;
    }

    public void restart() {
        boxes = initialBoxes.clone();
        player = initialPlayer;
        moves = 0;
        pushes = 0;
        solved = computeSolved();
        history.clear();
    }

    private boolean computeSolved() {
        for (int i = 0; i < boxes.length; i++) {
            if (!targets[boxes[i]]) {
                return false;
            }
        }
        return true;
    }

    private int boxAt(int index) {
        for (int i = 0; i < boxes.length; i++) {
            if (boxes[i] == index) {
                return i;
            }
        }
        return -1;
    }

    private boolean inside(int x, int y) {
        return x >= 0 && x < width && y >= 0 && y < height;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean isWall(int x, int y) {
        return !inside(x, y) || walls[y * width + x];
    }

    public boolean isTarget(int x, int y) {
        return inside(x, y) && targets[y * width + x];
    }

    public boolean isBox(int x, int y) {
        return inside(x, y) && boxAt(y * width + x) >= 0;
    }

    public int playerX() {
        return player % width;
    }

    public int playerY() {
        return player / width;
    }

    /** Box positions as flat indexes; order stays stable while playing. */
    public int[] boxPositions() {
        return boxes.clone();
    }

    public int boxX(int index) {
        return boxes[index] % width;
    }

    public int boxY(int index) {
        return boxes[index] / width;
    }

    public int boxCount() {
        return boxes.length;
    }

    public int moves() {
        return moves;
    }

    public int pushes() {
        return pushes;
    }

    public boolean isSolved() {
        return solved;
    }
}

