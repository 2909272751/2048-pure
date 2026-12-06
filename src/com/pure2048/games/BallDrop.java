package com.pure2048.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * "Happy balls": a ball rests on stacked rings; rotate the current ring so its
 * gap sits under the ball, and the ball drops. Dropping through several rings
 * in a row scores a combo. Landing on an orange sector ends the run.
 */
public final class BallDrop {

    public static final float BALL_ANGLE = (float) (-Math.PI / 2.0);
    public static final int SECTORS = 12;
    private static final float FULL_TURN = (float) (Math.PI * 2.0);

    public static final class Layer {
        float rotation;
        float gapCenter;
        float gapWidth;
        boolean[] orange;

        public float gapCenterDegrees() {
            return (float) Math.toDegrees(normalize(gapCenter + rotation));
        }

        public float gapWidthDegrees() {
            return (float) Math.toDegrees(gapWidth);
        }

        public float rotationDegrees() {
            return (float) Math.toDegrees(rotation);
        }

        public boolean orangeAt(int sector) {
            return orange[sector];
        }
    }

    private final Random random;
    private final List<Layer> layers = new ArrayList<Layer>();
    private int index;
    private int score;
    private int streak;
    private boolean over;

    public BallDrop() {
        this(System.nanoTime());
    }

    public BallDrop(long seed) {
        this.random = new Random(seed);
        reset();
    }

    public void reset() {
        layers.clear();
        index = 0;
        score = 0;
        streak = 0;
        over = false;
        layers.add(createLayer(0));
        ensureAhead();
    }

    private Layer createLayer(int number) {
        Layer layer = new Layer();
        layer.gapWidth = Math.max(0.52f, 1.15f - number * 0.028f);
        layer.gapCenter = number == 0
                ? normalize(BALL_ANGLE + (float) Math.PI)
                : random.nextFloat() * FULL_TURN;
        layer.orange = new boolean[SECTORS];
        if (number >= 3) {
            int count = Math.min(4, 1 + number / 4);
            for (int i = 0; i < count; i++) {
                layer.orange[random.nextInt(SECTORS)] = true;
            }
        }
        return layer;
    }

    private void ensureAhead() {
        while (layers.size() < index + 7) {
            layers.add(createLayer(layers.size()));
        }
    }

    public void rotate(float deltaRadians) {
        if (over) {
            return;
        }
        current().rotation += deltaRadians;
        resolve();
    }

    /** Lets the view force a resolve after an animation frame. */
    public void resolve() {
        while (!over && index < layers.size()) {
            Layer layer = layers.get(index);
            if (inGap(layer)) {
                index++;
                streak++;
                score += streak;
                ensureAhead();
            } else {
                streak = 0;
                if (orangeUnderBall(layer)) {
                    over = true;
                }
                break;
            }
        }
    }

    private boolean inGap(Layer layer) {
        float gapCenter = normalize(layer.gapCenter + layer.rotation);
        return Math.abs(angularDistance(BALL_ANGLE, gapCenter)) <= layer.gapWidth / 2f;
    }

    private boolean orangeUnderBall(Layer layer) {
        float relative = normalize(BALL_ANGLE - layer.rotation);
        int sector = (int) Math.floor((relative + Math.PI) / FULL_TURN * SECTORS);
        if (sector < 0) {
            sector = 0;
        }
        if (sector >= SECTORS) {
            sector = SECTORS - 1;
        }
        return layer.orange[sector];
    }

    private static float angularDistance(float a, float b) {
        float diff = a - b;
        while (diff > Math.PI) {
            diff -= FULL_TURN;
        }
        while (diff < -Math.PI) {
            diff += FULL_TURN;
        }
        return diff;
    }

    private static float normalize(float angle) {
        float value = angle;
        while (value > Math.PI) {
            value -= FULL_TURN;
        }
        while (value < -Math.PI) {
            value += FULL_TURN;
        }
        return value;
    }

    public boolean gapAligned() {
        return index < layers.size() && inGap(layers.get(index));
    }

    public Layer current() {
        return layers.get(index);
    }

    public List<Layer> layers() {
        return Collections.unmodifiableList(layers);
    }

    public int index() {
        return index;
    }

    public int score() {
        return score;
    }

    public boolean isOver() {
        return over;
    }
}

