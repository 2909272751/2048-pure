package com.pure2048.game;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Random;

/**
 * Two tiny synthesized sounds: a soft tick when tiles move and a slightly
 * brighter blip when they merge. The WAV files are generated once into the
 * cache directory, so the APK stays free of audio assets.
 */
final class Sfx {

    private static final int SAMPLE_RATE = 22050;
    private static final float MOVE_VOLUME = 0.35f;
    private static final float MERGE_VOLUME = 0.5f;

    private final SoundPool pool;
    private final Random random = new Random();
    private final int moveSound;
    private final int mergeSound;
    private boolean released;

    Sfx(Context context) {
        pool = new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        moveSound = load(context, "move.wav", 520, 430, 55, 0.55f);
        mergeSound = load(context, "merge.wav", 660, 990, 90, 0.7f);
    }

    private int load(Context context, String name, int fromHz, int toHz, int millis, float amplitude) {
        try {
            File file = ensureWave(context, name, fromHz, toHz, millis, amplitude);
            return pool.load(file.getAbsolutePath(), 1);
        } catch (IOException failure) {
            return 0;
        }
    }

    void playMove() {
        play(moveSound, 0.97f + random.nextFloat() * 0.06f, MOVE_VOLUME);
    }

    void playMerge() {
        play(mergeSound, 1f, MERGE_VOLUME);
    }

    private void play(int soundId, float rate, float volume) {
        if (released || soundId == 0) {
            return;
        }
        pool.play(soundId, volume, volume, 1, 0, Math.max(0.5f, Math.min(2f, rate)));
    }

    void release() {
        released = true;
        pool.release();
    }

    // ------------------------------------------------------------ synthesis

    private static File ensureWave(Context context, String name, int fromHz, int toHz,
                                   int millis, float amplitude) throws IOException {
        File file = new File(context.getCacheDir(), name);
        if (file.exists() && file.length() > 44L) {
            return file;
        }
        int totalSamples = SAMPLE_RATE * millis / 1000;
        byte[] pcm = new byte[totalSamples * 2];
        double phase = 0;
        double attack = SAMPLE_RATE * 0.004;
        for (int i = 0; i < totalSamples; i++) {
            double progress = i / (double) totalSamples;
            double frequency = fromHz + (toHz - fromHz) * progress;
            phase += 2.0 * Math.PI * frequency / SAMPLE_RATE;
            double envelope = Math.min(1.0, i / attack) * Math.pow(1.0 - progress, 2.2);
            short sample = (short) (Math.sin(phase) * amplitude * envelope * Short.MAX_VALUE);
            pcm[i * 2] = (byte) (sample & 0xFF);
            pcm[i * 2 + 1] = (byte) ((sample >> 8) & 0xFF);
        }

        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(wavHeader(pcm.length));
            out.write(pcm);
        }
        return file;
    }

    private static byte[] wavHeader(int dataLength) {
        int totalLength = dataLength + 36;
        byte[] header = new byte[44];
        writeAscii(header, 0, "RIFF");
        writeInt(header, 4, totalLength);
        writeAscii(header, 8, "WAVE");
        writeAscii(header, 12, "fmt ");
        writeInt(header, 16, 16);              // PCM chunk size
        header[20] = 1;                        // PCM format
        header[21] = 0;
        header[22] = 1;                        // mono
        header[23] = 0;
        writeInt(header, 24, SAMPLE_RATE);
        writeInt(header, 28, SAMPLE_RATE * 2); // byte rate
        header[32] = 2;                        // block align
        header[33] = 0;
        header[34] = 16;                       // bits per sample
        header[35] = 0;
        writeAscii(header, 36, "data");
        writeInt(header, 40, dataLength);
        return header;
    }

    private static void writeAscii(byte[] target, int offset, String value) {
        for (int i = 0; i < value.length(); i++) {
            target[offset + i] = (byte) value.charAt(i);
        }
    }

    private static void writeInt(byte[] target, int offset, int value) {
        target[offset] = (byte) (value & 0xFF);
        target[offset + 1] = (byte) ((value >> 8) & 0xFF);
        target[offset + 2] = (byte) ((value >> 16) & 0xFF);
        target[offset + 3] = (byte) ((value >> 24) & 0xFF);
    }
}
