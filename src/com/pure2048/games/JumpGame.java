package com.pure2048.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * "Jump jump": hold to charge, release to hop to the next platform. The engine
 * is one dimensional (x only) and deterministic for a given seed, which keeps
 * it testable; the view adds the parabola and camera.
 */
public final class JumpGame {

    public static final float MIN_DISTANCE = 40f;
    public static final float MAX_DISTANCE = 260f;
    public static final float PERFECT_TOLERANCE = 10f;

    public static final class Platform {
        public final float centerX;
        public final float width;

        Platform(float centerX, float width) {
            this.centerX = centerX;
            this.width = width;
        }

        public float left() {
            return centerX - width / 2f;
        }

        public float right() {
            return centerX + width / 2f;
        }
    }

    public static final class JumpResult {
        public final boolean landed;
        public final boolean over;
        public final boolean perfect;
        public final float fromX;
        public final float toX;
        public final int platformIndex;
        public final int gained;

        JumpResult(boolean landed, boolean over, boolean perfect, float fromX, float toX,
                   int platformIndex, int gained) {
            this.landed = landed;
            this.over = over;
            this.perfect = perfect;
            this.fromX = fromX;
            this.toX = toX;
            this.platformIndex = platformIndex;
            this.gained = gained;
        }
    }

    private final Random random;
    private final List<Platform> platforms = new ArrayList<Platform>();
    private float playerX;
    private int currentIndex;
    private int score;
    private boolean over;

    public JumpGame() {
        this(System.nanoTime());
    }

    public JumpGame(long seed) {
        this.random = new Random(seed);
        reset();
    }

    public void reset() {
        platforms.clear();
        platforms.add(new Platform(0f, 130f));
        playerX = 0f;
        currentIndex = 0;
        score = 0;
        over = false;
        ensureAhead();
    }

    private void ensureAhead() {
        while (platforms.size() < currentIndex + 6) {
            Platform last = platforms.get(platforms.size() - 1);
            float width = 62f + random.nextFloat() * 58f;
            float gap = 55f + random.nextFloat() * 150f;
            float center = last.right() + gap + width / 2f;
            platforms.add(new Platform(center, width));
        }
    }

    /** @param charge 0..1 from the hold duration. */
    public JumpResult jump(float charge) {
        if (over) {
            return new JumpResult(false, true, false, playerX, playerX, currentIndex, 0);
        }
        float clamped = Math.max(0f, Math.min(1f, charge));
        float distance = MIN_DISTANCE + clamped * (MAX_DISTANCE - MIN_DISTANCE);
        float landing = playerX + distance;
        float from = playerX;

        for (int i = currentIndex; i < platforms.size(); i++) {
            Platform platform = platforms.get(i);
            if (landing >= platform.left() && landing <= platform.right()) {
                boolean perfect = i > currentIndex
                        && Math.abs(landing - platform.centerX) <= PERFECT_TOLERANCE;
                int gained = i == currentIndex ? 0 : (perfect ? 2 : 1);
                score += gained;
                playerX = landing;
                currentIndex = i;
                ensureAhead();
                return new JumpResult(true, false, perfect, from, landing, i, gained);
            }
        }

        // Overshoot or undershoot: the character falls off.
        over = true;
        playerX = landing;
        return new JumpResult(false, true, false, from, landing, currentIndex, 0);
    }

    public List<Platform> platforms() {
        return Collections.unmodifiableList(platforms);
    }

    public float playerX() {
        return playerX;
    }

    public int currentIndex() {
        return currentIndex;
    }

    public int score() {
        return score;
    }

    public boolean isOver() {
        return over;
    }
}
