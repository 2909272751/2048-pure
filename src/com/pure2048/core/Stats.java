package com.pure2048.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Lifetime statistics and per-board-size records. */
public final class Stats {

    private static final int MAGIC = 0x53544154; // "STAT"
    private static final int FORMAT = 1;

    /** Indexed by board size (3..8); index 0..2 unused. */
    public final long[] bestScore = new long[9];
    public final int[] bestTile = new int[9];

    public long gamesStarted;
    public long gamesWon;
    public long totalMoves;
    public long totalScore;
    public long undos;
    public long playMillis;

    public long bestScore(int size) {
        return size >= 0 && size < bestScore.length ? bestScore[size] : 0L;
    }

    public int bestTile(int size) {
        return size >= 0 && size < bestTile.length ? bestTile[size] : 0;
    }

    public void gameStarted() {
        gamesStarted++;
    }

    public void won() {
        gamesWon++;
    }

    public void moved(long gained, int maxTile, int size) {
        totalMoves++;
        if (gained > 0) {
            totalScore += gained;
        }
        if (size >= 3 && size < 9 && maxTile > bestTile[size]) {
            bestTile[size] = maxTile;
        }
    }

    public void scoreObserved(int size, long score) {
        if (size >= 3 && size < 9 && score > bestScore[size]) {
            bestScore[size] = score;
        }
    }

    public void undo() {
        undos++;
    }

    public void addPlayTime(long millis) {
        if (millis > 0 && millis < 24L * 3600L * 1000L) {
            playMillis += millis;
        }
    }

    public void clear() {
        for (int i = 0; i < bestScore.length; i++) {
            bestScore[i] = 0L;
            bestTile[i] = 0;
        }
        gamesStarted = 0L;
        gamesWon = 0L;
        totalMoves = 0L;
        totalScore = 0L;
        undos = 0L;
        playMillis = 0L;
    }

    public byte[] encode() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(256);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC);
            out.writeByte(FORMAT);
            for (long value : bestScore) {
                out.writeLong(value);
            }
            for (int value : bestTile) {
                out.writeInt(value);
            }
            out.writeLong(gamesStarted);
            out.writeLong(gamesWon);
            out.writeLong(totalMoves);
            out.writeLong(totalScore);
            out.writeLong(undos);
            out.writeLong(playMillis);
            out.flush();
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public static Stats decode(byte[] data) {
        Stats stats = new Stats();
        if (data == null || data.length < 8) {
            return stats;
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            if (in.readInt() != MAGIC || in.readUnsignedByte() != FORMAT) {
                return stats;
            }
            for (int i = 0; i < stats.bestScore.length; i++) {
                stats.bestScore[i] = Math.max(0L, in.readLong());
            }
            for (int i = 0; i < stats.bestTile.length; i++) {
                int value = in.readInt();
                stats.bestTile[i] = Game.isTileValue(value) ? value : 0;
            }
            stats.gamesStarted = Math.max(0L, in.readLong());
            stats.gamesWon = Math.max(0L, in.readLong());
            stats.totalMoves = Math.max(0L, in.readLong());
            stats.totalScore = Math.max(0L, in.readLong());
            stats.undos = Math.max(0L, in.readLong());
            stats.playMillis = Math.max(0L, in.readLong());
        } catch (IOException ignored) {
            return new Stats();
        }
        return stats;
    }
}
