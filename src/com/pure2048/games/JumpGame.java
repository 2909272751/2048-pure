package com.pure2048.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * "Jump jump": hold to charge, release to hop to the next platform.
 *
 * <p>Platforms are placed so that every next block is reachable from the
 * current one, and landing anywhere on the top face counts. A landing close to
 * the centre is "perfect" and builds a combo (2, 4, 6 ... points).
 */
public final class JumpGame {

    public static final float MIN_DISTANCE = 30f;
    public static final float MAX_DISTANCE = 300f;
    public static final float PERFECT_TOLERANCE = 9f;

    public static final class Platform {
        public final float centerX;
        public final float width;
        public final float height;

        Platform(float centerX, float width, float height) {
            this.centerX = centerX;
            this.width = width;
            this.height = height;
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
        public final int combo;

        JumpResult(boolean landed, boolean over, boolean perfect, float fromX, float toX,
                   int platformIndex, int gained, int combo) {
            this.landed = landed;
            this.over = over;
            this.perfect = perfect;
            this.fromX = fromX;
            this.toX = toX;
            this.platformIndex = platformIndex;
            this.gained = gained;
            this.combo = combo;
        }
    }

    private final Random random;
    private final List<Platform> platforms = new ArrayList<Platform>();
    private float playerX;
    private int currentIndex;
    private int score;
    private int perfectStreak;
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
        platforms.add(new Platform(0f, 160f, 1.0f));
        playerX = 0f;
        currentIndex = 0;
        score = 0;
        perfectStreak = 0;
        over = false;
        ensureAhead();
    }

    private void ensureAhead() {
        while (platforms.size() < currentIndex + 7) {
            Platform last = platforms.get(platforms.size() - 1);
            float width = 80f + random.nextFloat() * 40f;
            float gap = 40f + random.nextFloat() * 80f;
            float center = last.right() + gap + width / 2f;
            float height = 0.86f + random.nextFloat() * 0.30f;
            platforms.add(new Platform(center, width, height));
        }
    }

    /** @param charge 0..1 from the hold duration. */
    public JumpResult jump(float charge) {
        if (over) {
            return new JumpResult(false, true, false, playerX, playerX, currentIndex, 0, 0);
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
                int gained;
                if (i == currentIndex) {
                    gained = 0;
                    perfectStreak = 0;
                } else if (perfect) {
                    perfectStreak++;
                    gained = Math.min(20, perfectStreak * 2);
                } else {
                    perfectStreak = 0;
                    gained = 1;
                }
                score += gained;
                playerX = landing;
                currentIndex = i;
                ensureAhead();
                return new JumpResult(true, false, perfect, from, landing, i, gained, perfectStreak);
            }
        }

        over = true;
        perfectStreak = 0;
        playerX = landing;
        return new JumpResult(false, true, false, from, landing, currentIndex, 0, 0);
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

    public int perfectStreak() {
        return perfectStreak;
    }

    public boolean isOver() {
        return over;
    }
}
