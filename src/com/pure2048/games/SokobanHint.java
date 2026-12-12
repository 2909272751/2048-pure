package com.pure2048.games;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Solves a Sokoban board with BFS over player-position + box-layout states and
 * reports the first move of the shortest known solution.
 *
 * <p>Search is bounded by a node budget so the UI never blocks for long; when
 * the budget runs out the solver falls back to the cheapest heuristic step that
 * does not immediately deadlock a box in a corner.
 */
public final class SokobanHint {

    /** A suggested action: walk to the push square, then push. */
    public static final class Hint {
        public final List<int[]> path;
        public final int boxX;
        public final int boxY;
        public final int direction;
        public final int toX;
        public final int toY;
        /** True when this step is part of a proven solution. */
        public final boolean exact;

        Hint(List<int[]> path, int boxX, int boxY, int direction, int toX, int toY, boolean exact) {
            this.path = path;
            this.boxX = boxX;
            this.boxY = boxY;
            this.direction = direction;
            this.toX = toX;
            this.toY = toY;
            this.exact = exact;
        }
    }

    private SokobanHint() {
    }

    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};
    private static final int NODE_BUDGET = 240000;

    /**
     * BFS over (player, boxes) states. Returns the first push of a solution, or
     * null when solved / unsolvable within the budget.
     */
    public static Hint find(Sokoban game) {
        if (game == null || game.isSolved()) {
            return null;
        }
        int w = game.width();
        int h = game.height();
        boolean[] walls = new boolean[w * h];
        boolean[] goals = new boolean[w * h];
        boolean[] boxes = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                walls[i] = game.isWall(x, y);
                goals[i] = game.isTarget(x, y);
                boxes[i] = game.isBox(x, y);
            }
        }
        int player = game.playerY() * w + game.playerX();

        Hint solved = bfs(w, h, walls, goals, boxes, player, game.playerX(), game.playerY());
        if (solved != null) {
            return solved;
        }
        // Budget exhausted: fall back to a safe greedy step.
        return greedy(w, h, walls, goals, boxes, player, game.playerX(), game.playerY());
    }

    // ---------------------------------------------------------------- exact BFS

    /** Search node: player cell, box layout and the first push that led here. */
    private static final class Node {
        final int player;
        final int[] boxes;
        final int firstBoxX;
        final int firstBoxY;
        final int firstDir;
        final int firstToX;
        final int firstToY;
        final List<int[]> walkBeforeFirst;

        Node(int player, int[] boxes, int firstBoxX, int firstBoxY, int firstDir,
             int firstToX, int firstToY, List<int[]> walkBeforeFirst) {
            this.player = player;
            this.boxes = boxes;
            this.firstBoxX = firstBoxX;
            this.firstBoxY = firstBoxY;
            this.firstDir = firstDir;
            this.firstToX = firstToX;
            this.firstToY = firstToY;
            this.walkBeforeFirst = walkBeforeFirst;
        }
    }

    private static Hint bfs(int w, int h, boolean[] walls, boolean[] goals,
                            boolean[] boxes, int player, int playerX, int playerY) {
        int[] startBoxes = toArray(boxes);
        Map<String, Boolean> seen = new HashMap<String, Boolean>();
        StringBuilder keyBuilder = new StringBuilder();
        ArrayDeque<Node> queue = new ArrayDeque<Node>();
        // The player may first walk anywhere reachable before the first push, so
        // seed the queue with the start position and no recorded push yet.
        queue.add(new Node(player, startBoxes, -1, -1, -1, -1, -1, null));
        seen.put(key(startBoxes, player, keyBuilder), Boolean.TRUE);
        int nodes = 0;

        while (!queue.isEmpty() && nodes < NODE_BUDGET) {
            Node node = queue.poll();
            nodes++;
            if (allOnGoal(node.boxes, goals)) {
                if (node.firstDir < 0) {
                    return null; // already solved
                }
                return new Hint(node.walkBeforeFirst, node.firstBoxX, node.firstBoxY,
                        node.firstDir, node.firstToX, node.firstToY, true);
            }
            boolean[] occupied = new boolean[w * h];
            for (int box : node.boxes) {
                occupied[box] = true;
            }
            int px = node.player % w;
            int py = node.player / w;
            for (int d = 0; d < 4; d++) {
                int nx = px + DX[d];
                int ny = py + DY[d];
                if (!inside(nx, ny, w, h)) {
                    continue;
                }
                int ni = ny * w + nx;
                if (walls[ni]) {
                    continue;
                }
                int[] nextBoxes = node.boxes;
                int pushedBoxX = node.firstBoxX;
                int pushedBoxY = node.firstBoxY;
                int pushedDir = node.firstDir;
                int pushedToX = node.firstToX;
                int pushedToY = node.firstToY;
                List<int[]> walk = node.walkBeforeFirst;

                if (occupied[ni]) {
                    int bx = nx + DX[d];
                    int by = ny + DY[d];
                    if (!inside(bx, by, w, h)) {
                        continue;
                    }
                    int bi = by * w + bx;
                    if (walls[bi] || occupied[bi]) {
                        continue;
                    }
                    if (!goals[bi] && isCornerDead(bi, w, h, walls, goals)) {
                        continue;
                    }
                    int boxIndex = indexOf(node.boxes, ni);
                    if (boxIndex < 0) {
                        continue;
                    }
                    nextBoxes = node.boxes.clone();
                    nextBoxes[boxIndex] = bi;
                    if (node.firstDir < 0) {
                        // This is the first push of the whole solution; the player
                        // must first walk from the start to the pushing square.
                        pushedBoxX = nx;
                        pushedBoxY = ny;
                        pushedDir = d;
                        pushedToX = bx;
                        pushedToY = by;
                        walk = pathBetween(w, h, walls, startBoxes, player, px - DX[d] * 0,
                                py - DY[d] * 0, nx - DX[d], ny - DY[d]);
                    }
                }

                String nextKey = key(nextBoxes, ni, keyBuilder);
                if (seen.containsKey(nextKey)) {
                    continue;
                }
                seen.put(nextKey, Boolean.TRUE);
                queue.add(new Node(ni, nextBoxes, pushedBoxX, pushedBoxY, pushedDir,
                        pushedToX, pushedToY, walk));
            }
        }
        return null;
    }
    // ------------------------------------------------------------ greedy fallback

    private static Hint greedy(int w, int h, boolean[] walls, boolean[] goals,
                               boolean[] boxes, int player, int playerX, int playerY) {
        int[] reach = reachable(w, h, walls, boxes, player);
        Hint best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < w * h; i++) {
            if (!boxes[i]) {
                continue;
            }
            int bx = i % w;
            int by = i / w;
            for (int d = 0; d < 4; d++) {
                int tx = bx + DX[d];
                int ty = by + DY[d];
                int px = bx - DX[d];
                int py = by - DY[d];
                if (!inside(tx, ty, w, h) || !inside(px, py, w, h)) {
                    continue;
                }
                int ti = ty * w + tx;
                int pi = py * w + px;
                if (walls[ti] || boxes[ti] || walls[pi] || boxes[pi]) {
                    continue;
                }
                if (reach[pi] < 0) {
                    continue;
                }
                if (!goals[ti] && isCornerDead(ti, w, h, walls, goals)) {
                    continue;
                }
                int score = goals[ti] ? 200 : 0;
                score += 40 - 4 * targetDistance(w, h, goals, tx, ty);
                if (goals[i]) {
                    score -= 150;
                }
                if (score <= bestScore) {
                    continue;
                }
                bestScore = score;
                List<int[]> path = new ArrayList<int[]>();
                int walker = pi;
                while (walker >= 0 && walker != player) {
                    path.add(0, new int[]{walker % w, walker / w});
                    walker = reach[walker];
                }
                best = new Hint(path, bx, by, d, tx, ty, false);
            }
        }
        return best;
    }

    /** Shortest walk from `fromCell` to `toCell` avoiding walls and boxes. */
    private static List<int[]> pathBetween(int w, int h, boolean[] walls, int[] boxes,
                                           int fromCell, int ignoredX, int ignoredY,
                                           int toX, int toY) {
        boolean[] blocked = new boolean[w * h];
        for (int box : boxes) {
            blocked[box] = true;
        }
        int target = toY * w + toX;
        int[] parent = new int[w * h];
        Arrays.fill(parent, -2);
        parent[fromCell] = -1;
        ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
        queue.add(fromCell);
        while (!queue.isEmpty()) {
            int cur = queue.poll();
            if (cur == target) {
                break;
            }
            int cx = cur % w;
            int cy = cur / w;
            for (int d = 0; d < 4; d++) {
                int nx = cx + DX[d];
                int ny = cy + DY[d];
                if (!inside(nx, ny, w, h)) {
                    continue;
                }
                int ni = ny * w + nx;
                if (walls[ni] || blocked[ni] || parent[ni] != -2) {
                    continue;
                }
                parent[ni] = cur;
                queue.add(ni);
            }
        }
        if (parent[target] == -2) {
            return null;
        }
        ArrayDeque<int[]> stack = new ArrayDeque<int[]>();
        int cur = target;
        while (cur != fromCell && cur >= 0) {
            stack.push(new int[]{cur % w, cur / w});
            cur = parent[cur];
        }
        List<int[]> path = new ArrayList<int[]>();
        while (!stack.isEmpty()) {
            path.add(stack.pop());
        }
        return path;
    }

    // ------------------------------------------------------------------ helpers

    private static boolean allOnGoal(int[] boxes, boolean[] goals) {
        for (int box : boxes) {
            if (!goals[box]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isCornerDead(int cell, int w, int h, boolean[] walls, boolean[] goals) {
        if (goals[cell]) {
            return false;
        }
        int x = cell % w;
        int y = cell / w;
        boolean up = !inside(x, y - 1, w, h) || walls[(y - 1) * w + x];
        boolean down = !inside(x, y + 1, w, h) || walls[(y + 1) * w + x];
        boolean left = !inside(x - 1, y, w, h) || walls[y * w + x - 1];
        boolean right = !inside(x + 1, y, w, h) || walls[y * w + x + 1];
        return (up || down) && (left || right);
    }

    private static int targetDistance(int w, int h, boolean[] goals, int tx, int ty) {
        int best = Integer.MAX_VALUE;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (goals[y * w + x]) {
                    best = Math.min(best, Math.abs(x - tx) + Math.abs(y - ty));
                }
            }
        }
        return best == Integer.MAX_VALUE ? 99 : best;
    }

    private static int[] reachable(int w, int h, boolean[] walls, boolean[] boxes, int start) {
        int[] parent = new int[w * h];
        Arrays.fill(parent, -2);
        parent[start] = -1;
        ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
        queue.add(start);
        while (!queue.isEmpty()) {
            int cur = queue.poll();
            int cx = cur % w;
            int cy = cur / w;
            for (int d = 0; d < 4; d++) {
                int nx = cx + DX[d];
                int ny = cy + DY[d];
                if (!inside(nx, ny, w, h)) {
                    continue;
                }
                int ni = ny * w + nx;
                if (walls[ni] || boxes[ni] || parent[ni] != -2) {
                    continue;
                }
                parent[ni] = cur;
                queue.add(ni);
            }
        }
        return parent;
    }

    private static int[] toArray(boolean[] boxes) {
        int count = 0;
        for (boolean box : boxes) {
            if (box) {
                count++;
            }
        }
        int[] out = new int[count];
        int i = 0;
        for (int c = 0; c < boxes.length; c++) {
            if (boxes[c]) {
                out[i++] = c;
            }
        }
        return out;
    }

    private static int[] encode(int player, int[] boxes) {
        int[] state = new int[boxes.length + 1];
        state[0] = player;
        System.arraycopy(boxes, 0, state, 1, boxes.length);
        return state;
    }

    private static String key(int[] boxes, int player, StringBuilder builder) {
        builder.setLength(0);
        builder.append(player).append(':');
        int[] sorted = boxes.clone();
        Arrays.sort(sorted);
        for (int box : sorted) {
            builder.append(box).append(',');
        }
        return builder.toString();
    }

    private static int indexOf(int[] boxes, int value) {
        for (int i = 0; i < boxes.length; i++) {
            if (boxes[i] == value) {
                return i;
            }
        }
        return -1;
    }

    private static boolean inside(int x, int y, int w, int h) {
        return x >= 0 && y >= 0 && x < w && y < h;
    }

    /** Directions the player must walk to follow the hint path, for tests. */
    public static List<Integer> walkDirections(Hint hint, int startX, int startY) {
        List<Integer> dirs = new ArrayList<Integer>();
        int px = startX;
        int py = startY;
        for (int[] step : hint.path) {
            int dx = step[0] - px;
            int dy = step[1] - py;
            if (dx == 1) {
                dirs.add(Sokoban.RIGHT);
            } else if (dx == -1) {
                dirs.add(Sokoban.LEFT);
            } else if (dy == 1) {
                dirs.add(Sokoban.DOWN);
            } else if (dy == -1) {
                dirs.add(Sokoban.UP);
            }
            px = step[0];
            py = step[1];
        }
        dirs.add(hint.direction);
        return dirs;
    }
}
