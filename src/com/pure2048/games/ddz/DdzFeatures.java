package com.pure2048.games.ddz;

import java.util.ArrayList;
import java.util.List;

/**
 * Feature encoder for the DouZero ONNX models.
 *
 * <p>Reimplements the observation encoding from DouZero's {@code env.py}
 * (Apache-2.0, https://github.com/kwai/DouZero) so the shipped ONNX models can
 * be driven from Java. Dimensions were verified against the model inputs:
 * {@code z} = [5, 162], landlord {@code x} = 373, farmer {@code x} = 484.
 *
 * <p>Card ids follow DouZero's convention: 3..14 for 3..K/A ranks, 17 for the 2s,
 * 20 for the small joker and 30 for the big joker.
 */
public final class DdzFeatures {

    public static final int CARD_DIM = 54;
    public static final int Z_ROWS = 5;
    public static final int Z_STEP = 162;
    public static final int LANDLORD_X_DIM = 373;
    public static final int FARMER_X_DIM = 484;
    public static final int BOMB_DIM = 15;
    public static final int HISTORY_LENGTH = 15;
    public static final int SMALL_JOKER = 20;
    public static final int BIG_JOKER = 30;
    public static final int RANK_TWO = 17;

    private DdzFeatures() {
    }

    /** Rank column 0..12 for a DouZero card id. */
    public static int column(int card) {
        if (card == RANK_TWO) {
            return 12;
        }
        return card - 3;
    }

    /** Encodes a set of cards as the 54-float vector DouZero expects. */
    public static float[] cards2Array(int[] cards) {
        float[] out = new float[CARD_DIM];
        if (cards == null || cards.length == 0) {
            return out;
        }
        int[] counts = new int[13];
        for (int card : cards) {
            if (card == SMALL_JOKER) {
                out[52] = 1f;
            } else if (card == BIG_JOKER) {
                out[53] = 1f;
            } else {
                int col = column(card);
                if (col >= 0 && col < 13) {
                    counts[col]++;
                }
            }
        }
        // Column-major layout: four slots per rank, filled cumulatively.
        for (int col = 0; col < 13; col++) {
            int n = Math.min(4, counts[col]);
            int base = col * 4;
            for (int k = 0; k < n; k++) {
                out[base + k] = 1f;
            }
        }
        return out;
    }

    /**
     * Encodes the last 15 played actions into the 5x162 LSTM sequence.
     * Missing history is zero-padded at the front, matching DouZero.
     */
    public static float[] actionSeq2Z(List<int[]> actionSeq) {
        List<int[]> window = new ArrayList<int[]>();
        int size = actionSeq == null ? 0 : actionSeq.size();
        int start = Math.max(0, size - HISTORY_LENGTH);
        int pad = HISTORY_LENGTH - (size - start);
        for (int i = 0; i < pad; i++) {
            window.add(new int[0]);
        }
        for (int i = start; i < size; i++) {
            window.add(actionSeq.get(i));
        }
        float[] z = new float[Z_ROWS * Z_STEP];
        for (int row = 0; row < Z_ROWS; row++) {
            for (int slot = 0; slot < 3; slot++) {
                int index = row * 3 + slot;
                if (index >= window.size()) {
                    continue;
                }
                float[] encoded = cards2Array(window.get(index));
                System.arraycopy(encoded, 0, z, row * Z_STEP + slot * CARD_DIM, CARD_DIM);
            }
        }
        return z;
    }

    /** One-hot with the value placed at {@code index}. */
    public static float[] oneHot(int index, int size) {
        float[] out = new float[size];
        if (index >= 0 && index < size) {
            out[index] = 1f;
        }
        return out;
    }

    /**
     * One-hot for "how many cards this player still holds"; DouZero stores it at
     * {@code numLeft - 1} so a full hand lands on the first slot.
     */
    public static float[] numLeftOneHot(int numLeft, int max) {
        return oneHot(numLeft - 1, max);
    }

    public static float[] bombOneHot(int bombNum) {
        return oneHot(bombNum, BOMB_DIM);
    }

    /** Assembles the 373-float landlord observation. */
    public static float[] landlordX(int[] myHand, int[] otherHands, int[] lastAction,
                                    int[] landlordUpPlayed, int[] landlordDownPlayed,
                                    int landlordUpNumLeft, int landlordDownNumLeft,
                                    int bombNum, int[] myAction) {
        float[] x = new float[LANDLORD_X_DIM];
        int offset = 0;
        offset = put(x, offset, cards2Array(myHand));
        offset = put(x, offset, cards2Array(otherHands));
        offset = put(x, offset, cards2Array(lastAction));
        offset = put(x, offset, cards2Array(landlordUpPlayed));
        offset = put(x, offset, cards2Array(landlordDownPlayed));
        offset = put(x, offset, numLeftOneHot(landlordUpNumLeft, 17));
        offset = put(x, offset, numLeftOneHot(landlordDownNumLeft, 17));
        offset = put(x, offset, bombOneHot(bombNum));
        put(x, offset, cards2Array(myAction));
        return x;
    }

    /** Assembles the 484-float farmer observation. */
    public static float[] farmerX(int[] myHand, int[] otherHands, int[] landlordPlayed,
                                  int[] teammatePlayed, int[] lastAction,
                                  int[] lastLandlordAction, int[] lastTeammateAction,
                                  int landlordNumLeft, int teammateNumLeft,
                                  int bombNum, int[] myAction) {
        float[] x = new float[FARMER_X_DIM];
        int offset = 0;
        offset = put(x, offset, cards2Array(myHand));
        offset = put(x, offset, cards2Array(otherHands));
        offset = put(x, offset, cards2Array(landlordPlayed));
        offset = put(x, offset, cards2Array(teammatePlayed));
        offset = put(x, offset, cards2Array(lastAction));
        offset = put(x, offset, cards2Array(lastLandlordAction));
        offset = put(x, offset, cards2Array(lastTeammateAction));
        offset = put(x, offset, numLeftOneHot(landlordNumLeft, 20));
        offset = put(x, offset, numLeftOneHot(teammateNumLeft, 17));
        offset = put(x, offset, bombOneHot(bombNum));
        put(x, offset, cards2Array(myAction));
        return x;
    }

    private static int put(float[] target, int offset, float[] source) {
        System.arraycopy(source, 0, target, offset, source.length);
        return offset + source.length;
    }

    /** Splits a multi-action batch into per-action rows for the ONNX call. */
    public static float[][] stackActions(float[] baseX, int baseLen,
                                         List<int[]> legalActions) {
        float[][] rows = new float[legalActions.size()][];
        for (int i = 0; i < legalActions.size(); i++) {
            float[] row = new float[baseX.length];
            System.arraycopy(baseX, 0, row, 0, baseX.length);
            float[] action = cards2Array(legalActions.get(i));
            System.arraycopy(action, 0, row, baseLen, CARD_DIM);
            rows[i] = row;
        }
        return rows;
    }

    /** Counts bombs played so far, for the bomb one-hot feature. */
    public static int countBombs(List<int[]> playedActions) {
        int bombs = 0;
        if (playedActions == null) {
            return 0;
        }
        for (int[] action : playedActions) {
            if (action == null || action.length < 2) {
                continue;
            }
            // Four of a kind or the two jokers count as a bomb.
            boolean four = action.length == 4;
            boolean kings = action.length == 2
                    && contains(action, SMALL_JOKER) && contains(action, BIG_JOKER);
            if (four || kings) {
                bombs++;
            }
        }
        return Math.min(bombs, BOMB_DIM - 1);
    }

    private static boolean contains(int[] cards, int value) {
        for (int card : cards) {
            if (card == value) {
                return true;
            }
        }
        return false;
    }
}
