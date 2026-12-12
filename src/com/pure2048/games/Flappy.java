package com.pure2048.games;

import java.util.Random;

/**
 * Flappy Bird rules in a fixed logical world. The engine handles physics and
 * collisions only, so the same code drives the view and the JVM tests.
 */
public final class Flappy {

    /** Logical world size; the view scales it to whatever space it is given. */
    public static final float WORLD_W = 300f;
    public static final float WORLD_H = 200f;
    /** Ground line, measured from the top. */
    public static final float GROUND_Y = 182f;

    public static final float BIRD_X = 78f;
    public static final float BIRD_R = 9f;

    private static final float GRAVITY = 330f;      // units per second squared
    private static final float FLAP_VELOCITY = -96f; // units per second
    private static final float MAX_FALL = 175f;
    private static final float SCROLL = 88f;         // units per second

    private static final float GAP_HEIGHT = 58f;
    private static final float GAP_MARGIN = 22f;      // keep gaps off the edges
    private static final float PIPE_WIDTH = 34f;
    private static final float PIPE_SPACING = 132f;
    private static final int MAX_PIPES = 12;

    private final Random random;

    private final float[] pipeX = new float[MAX_PIPES];
    private final float[] gapY = new float[MAX_PIPES];
    private final boolean[] scored = new boolean[MAX_PIPES];
    private int pipeCount;

    private float birdY;
    private float velocity;
    private int score;
    private int best;
    private boolean over;
    private boolean started;

    public Flappy(long seed) {
        random = new Random(seed);
        reset();
    }

    public void reset() {
        birdY = WORLD_H * 0.42f;
        velocity = 0f;
        score = 0;
        over = false;
        started = false;
        pipeCount = 0;
        spawnPipe(WORLD_W + 40f);
    }

    private void spawnPipe(float x) {
        if (pipeCount >= MAX_PIPES) {
            return;
        }
        float min = GAP_MARGIN + GAP_HEIGHT / 2f;
        float max = GROUND_Y - GAP_MARGIN - GAP_HEIGHT / 2f;
        pipeX[pipeCount] = x;
        gapY[pipeCount] = min + random.nextFloat() * Math.max(1f, max - min);
        scored[pipeCount] = false;
        pipeCount++;
    }

    /** The first tap starts the run as well as flapping, like the original. */
    public void flap() {
        if (over) {
            return;
        }
        started = true;
        velocity = FLAP_VELOCITY;
    }

    /**
     * Advances the world.
     *
     * @param dt seconds elapsed; the view clamps this so a paused frame cannot
     *           teleport the bird through a pipe.
     */
    public void update(float dt) {
        if (over) {
            return;
        }
        float step = Math.min(dt, 0.05f);
        if (!started) {
            // Hover gently until the first tap.
            birdY = WORLD_H * 0.42f + (float) Math.sin(System.currentTimeMillis() / 420.0) * 2f;
            return;
        }

        velocity += GRAVITY * step;
        if (velocity > MAX_FALL) {
            velocity = MAX_FALL;
        }
        birdY += velocity * step;

        for (int i = 0; i < pipeCount; i++) {
            pipeX[i] -= SCROLL * step;
        }
        // Recycle pipes that left the screen into fresh ones on the right.
        for (int i = 0; i < pipeCount; i++) {
            if (pipeX[i] < -PIPE_WIDTH) {
                float rightmost = -1e9f;
                for (int j = 0; j < pipeCount; j++) {
                    if (pipeX[j] > rightmost && j != i) {
                        rightmost = pipeX[j];
                    }
                }
                pipeX[i] = rightmost + PIPE_SPACING;
                float min = GAP_MARGIN + GAP_HEIGHT / 2f;
                float max = GROUND_Y - GAP_MARGIN - GAP_HEIGHT / 2f;
                gapY[i] = min + random.nextFloat() * Math.max(1f, max - min);
                scored[i] = false;
            }
        }

        // Score once the pipe is fully behind the bird.
        for (int i = 0; i < pipeCount; i++) {
            if (!scored[i] && pipeX[i] + PIPE_WIDTH < BIRD_X - BIRD_R) {
                scored[i] = true;
                score++;
                if (score > best) {
                    best = score;
                }
            }
        }

        if (birdY + BIRD_R >= GROUND_Y) {
            birdY = GROUND_Y - BIRD_R;
            over = true;
            return;
        }
        if (birdY - BIRD_R < 0f) {
            birdY = BIRD_R;
            velocity = 0f;
        }

        if (hitsPipe()) {
            over = true;
        }
    }

    private boolean hitsPipe() {
        for (int i = 0; i < pipeCount; i++) {
            float left = pipeX[i];
            float right = left + PIPE_WIDTH;
            if (BIRD_X + BIRD_R < left || BIRD_X - BIRD_R > right) {
                continue;
            }
            float gapTop = gapY[i] - GAP_HEIGHT / 2f;
            float gapBottom = gapY[i] + GAP_HEIGHT / 2f;
            if (birdY - BIRD_R < gapTop || birdY + BIRD_R > gapBottom) {
                return true;
            }
        }
        return false;
    }

    public float birdY() {
        return birdY;
    }

    public int score() {
        return score;
    }

    public int best() {
        return best;
    }

    public boolean isOver() {
        return over;
    }

    public boolean started() {
        return started;
    }

    public int pipeCount() {
        return pipeCount;
    }

    public float pipeX(int index) {
        return pipeX[index];
    }

    public float pipeGapY(int index) {
        return gapY[index];
    }

    // ------------------------------------------------------ package-private seams
    // Deterministic scenarios for the JVM tests; never used by the view.

    /** Replaces one pipe so collision and scoring can be checked exactly. */
    void placePipeForTest(int index, float x, float gapCenter) {
        if (index < 0 || index >= pipeCount) {
            return;
        }
        pipeX[index] = x;
        gapY[index] = gapCenter;
        scored[index] = false;
    }

    /** Places the bird with a fixed velocity and marks the run as started. */
    void setBirdForTest(float y, float velocity) {
        started = true;
        birdY = y;
        this.velocity = velocity;
        over = false;
    }

    public static float gapHeight() {
        return GAP_HEIGHT;
    }

    public static float pipeWidth() {
        return PIPE_WIDTH;
    }
}
