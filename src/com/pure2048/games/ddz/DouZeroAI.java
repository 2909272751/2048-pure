package com.pure2048.games.ddz;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * DouZero ONNX inference for the "expert" mode.
 *
 * <p>Loads the three Apache-2.0 models (landlord / farmer-up / farmer-down) and
 * picks the candidate action with the highest predicted value. Feature encoding
 * lives in {@link DdzFeatures} and was verified to match DouZero's reference
 * encoder exactly.
 *
 * <p>Opponent hands are withheld by default so the AI plays blind like a human
 * would; during training the models did see them, so this trades a little
 * strength for fairness.
 */
public final class DouZeroAI {

    private static final String INPUT_Z = "z";
    private static final String INPUT_X = "x";

    private final OrtEnvironment env;
    private final OrtSession landlordSession;
    private final OrtSession farmerUpSession;
    private final OrtSession farmerDownSession;
    private final boolean useOracleHands;

    /**
     * @param modelDir    directory holding landlord.onnx and the two farmer models
     * @param oracleHands when true the AI may see opponents' cards (training parity)
     */
    public DouZeroAI(File modelDir, boolean oracleHands) throws Exception {
        this.useOracleHands = oracleHands;
        this.env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        this.landlordSession = env.createSession(
                new File(modelDir, "landlord.onnx").getAbsolutePath(), options);
        this.farmerUpSession = env.createSession(
                new File(modelDir, "landlord_up.onnx").getAbsolutePath(), options);
        this.farmerDownSession = env.createSession(
                new File(modelDir, "landlord_down.onnx").getAbsolutePath(), options);
    }

    /** Picks one of {@link DdzGame#legalActions(int)}; an empty array means pass. */
    public int[] chooseMove(DdzGame game, int position) {
        List<int[]> actions = game.legalActions(position);
        if (actions.isEmpty()) {
            return new int[0];
        }
        if (actions.size() == 1) {
            return actions.get(0);
        }
        try {
            return evaluate(game, position, actions);
        } catch (Throwable error) {
            // A failed inference must never stall the match: fall back to the first move.
            return actions.get(0);
        }
    }

    private int[] evaluate(DdzGame game, int position, List<int[]> actions) throws Exception {
        int landlord = game.landlordPosition();
        boolean isLandlord = position == landlord;
        int xDim = isLandlord ? DdzFeatures.LANDLORD_X_DIM : DdzFeatures.FARMER_X_DIM;

        float[] base = isLandlord ? landlordBase(game, position) : farmerBase(game, position);
        int batch = actions.size();

        float[] x = new float[batch * xDim];
        for (int i = 0; i < batch; i++) {
            System.arraycopy(base, 0, x, i * xDim, base.length);
            float[] actionVec = DdzFeatures.cards2Array(actions.get(i));
            System.arraycopy(actionVec, 0, x, i * xDim + base.length, DdzFeatures.CARD_DIM);
        }

        float[] z = DdzFeatures.actionSeq2Z(game.actionSequence());
        float[] zBatch = new float[batch * z.length];
        for (int i = 0; i < batch; i++) {
            System.arraycopy(z, 0, zBatch, i * z.length, z.length);
        }

        float[] values = runBatch(isLandlord, position, landlord, batch,
                zBatch, x, xDim);
        int best = 0;
        for (int i = 1; i < values.length; i++) {
            if (values[i] > values[best]) {
                best = i;
            }
        }
        return actions.get(best);
    }

    private float[] runBatch(boolean isLandlord, int position, int landlord,
                             int batch, float[] zBatch, float[] xBatch, int xDim) throws Exception {
        OrtSession session = isLandlord ? landlordSession
                : (position == downSeat(landlord) ? farmerDownSession : farmerUpSession);

        long[] zShape = {batch, DdzFeatures.Z_ROWS, DdzFeatures.Z_STEP};
        long[] xShape = {batch, xDim};
        OnnxTensor zTensor = OnnxTensor.createTensor(env, java.nio.FloatBuffer.wrap(zBatch), zShape);
        OnnxTensor xTensor = OnnxTensor.createTensor(env, java.nio.FloatBuffer.wrap(xBatch), xShape);
        Map<String, OnnxTensor> inputs = new HashMap<String, OnnxTensor>();
        inputs.put(INPUT_Z, zTensor);
        inputs.put(INPUT_X, xTensor);
        OrtSession.Result result = session.run(inputs);
        try {
            OnnxTensor out = (OnnxTensor) result.get(0);
            float[][] raw = (float[][]) out.getValue();
            float[] values = new float[batch];
            for (int i = 0; i < batch; i++) {
                values[i] = raw[i][0];
            }
            return values;
        } finally {
            zTensor.close();
            xTensor.close();
            result.close();
        }
    }

    // ------------------------------------------------------------- features

    /** 373-float landlord features without the trailing action block. */
    private float[] landlordBase(DdzGame game, int position) {
        int landlord = game.landlordPosition();
        int up = upSeat(landlord);
        int down = downSeat(landlord);
        float[] full = DdzFeatures.landlordX(
                game.hand(position),
                useOracleHands ? otherHands(game, position) : new int[0],
                game.lastPlay() == null ? new int[0] : game.lastPlay(),
                playedCards(game, up),
                playedCards(game, down),
                game.cardsLeft(up),
                game.cardsLeft(down),
                game.bombCount(),
                new int[0]);
        return trim(full, DdzFeatures.LANDLORD_X_DIM - DdzFeatures.CARD_DIM);
    }

    /** 484-float farmer features without the trailing action block. */
    private float[] farmerBase(DdzGame game, int position) {
        int landlord = game.landlordPosition();
        int teammate = teammateSeat(landlord, position);
        int[] lastLandlord = game.lastMoveOf(landlord);
        int[] lastTeammate = game.lastMoveOf(teammate);
        float[] full = DdzFeatures.farmerX(
                game.hand(position),
                useOracleHands ? otherHands(game, position) : new int[0],
                playedCards(game, landlord),
                playedCards(game, teammate),
                game.lastPlay() == null ? new int[0] : game.lastPlay(),
                lastLandlord == null ? new int[0] : lastLandlord,
                lastTeammate == null ? new int[0] : lastTeammate,
                game.cardsLeft(landlord),
                game.cardsLeft(teammate),
                game.bombCount(),
                new int[0]);
        return trim(full, DdzFeatures.FARMER_X_DIM - DdzFeatures.CARD_DIM);
    }

    // -------------------------------------------------------------- helpers

    static int upSeat(int landlord) {
        return (landlord + 2) % 3;
    }

    static int downSeat(int landlord) {
        return (landlord + 1) % 3;
    }

    static int teammateSeat(int landlord, int farmer) {
        return farmer == upSeat(landlord) ? downSeat(landlord) : upSeat(landlord);
    }

    private static int[] playedCards(DdzGame game, int seat) {
        List<Integer> cards = new ArrayList<Integer>();
        for (int[] action : game.playedActions(seat)) {
            for (int card : action) {
                cards.add(card);
            }
        }
        int[] out = new int[cards.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = cards.get(i);
        }
        return out;
    }

    private static int[] otherHands(DdzGame game, int position) {
        List<Integer> cards = new ArrayList<Integer>();
        for (int seat = 0; seat < 3; seat++) {
            if (seat == position) {
                continue;
            }
            for (int card : game.hand(seat)) {
                cards.add(card);
            }
        }
        int[] out = new int[cards.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = cards.get(i);
        }
        return out;
    }

    private static float[] trim(float[] source, int length) {
        float[] out = new float[length];
        System.arraycopy(source, 0, out, 0, length);
        return out;
    }

    /** Releases the native sessions and tensors. */
    public void close() {
        for (OrtSession session : new OrtSession[]{landlordSession, farmerUpSession, farmerDownSession}) {
            try {
                session.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
