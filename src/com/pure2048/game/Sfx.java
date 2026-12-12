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
    /** Doudizhu-only timbres: a card slap and an explosion, both noise based. */
    private final int cardSound;
    private final int boomSound;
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
        // A real card slap is a short noise burst over a low thud, so these are built
        // from noise rather than a sine sweep. Only Doudizhu uses them, which keeps
        // the tick/merge sounds of the other games untouched.
        cardSound = loadPercussive(context, "card.wav", 210, 95, 85, 0.62f, 0.72f);
        boomSound = loadPercussive(context, "boom.wav", 96, 38, 300, 0.85f, 0.55f);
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

    // One synthesized source, pitch-shifted, gives each game event its own voice
    // without shipping extra audio assets.
    void playBid() {
        play(mergeSound, 0.85f, 0.55f);
    }

    void playGrab() {
        play(mergeSound, 1.25f, 0.60f);
    }

    void playDouble() {
        play(mergeSound, 1.45f, 0.55f);
    }

    void playBomb() {
        play(mergeSound, 0.70f, 0.95f);
    }

    void playWin() {
        play(mergeSound, 1.30f, 0.70f);
    }

    void playLose() {
        play(moveSound, 0.70f, 0.50f);
    }

    void playPass() {
        play(moveSound, 1.10f, 0.30f);
    }

    /** Card hitting the table; a bigger play lands heavier. */
    void playCard(int cardCount) {
        float weight = Math.min(1f, 0.55f + cardCount * 0.09f);
        play(cardSound, 0.94f + random.nextFloat() * 0.10f,
                0.40f + weight * 0.45f);
    }

    /** Bomb going off. */
    void playBoom() {
        play(boomSound, 1f, 0.92f);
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

    private int loadPercussive(Context context, String name, int fromHz, int toHz,
                               int millis, float amplitude, float noiseMix) {
        try {
            File file = ensureWavePercussive(context, name, fromHz, toHz, millis,
                    amplitude, noiseMix);
            return pool.load(file.getAbsolutePath(), 1);
        } catch (IOException failure) {
            return 0;
        }
    }

    /**
     * Builds a percussive wave: a noise burst layered over a falling sine body.
     * The result reads as a physical impact rather than an electronic blip.
     */
    private static File ensureWavePercussive(Context context, String name,
                                             int fromHz, int toHz, int millis,
                                             float amplitude, float noiseMix) throws IOException {
        File file = new File(context.getCacheDir(), name);
        if (file.exists() && file.length() > 44L) {
            return file;
        }
        int totalSamples = SAMPLE_RATE * millis / 1000;
        byte[] pcm = new byte[totalSamples * 2];
        java.util.Random random = new java.util.Random(0x5EED);
        double phase = 0;
        double attack = SAMPLE_RATE * 0.003;
        for (int i = 0; i < totalSamples; i++) {
            double progress = i / (double) totalSamples;
            double frequency = fromHz + (toHz - fromHz) * progress;
            phase += 2.0 * Math.PI * frequency / SAMPLE_RATE;
            // Body decays faster than the noise, which is what makes it sound struck.
            double bodyEnv = Math.min(1.0, i / attack) * Math.pow(1.0 - progress, 2.6);
            double noiseEnv = Math.min(1.0, i / attack) * Math.pow(1.0 - progress, 4.0);
            double body = Math.sin(phase) * bodyEnv;
            double noise = (random.nextDouble() * 2.0 - 1.0) * noiseEnv;
            double mixed = body * (1.0 - noiseMix) + noise * noiseMix;
            short sample = (short) (mixed * amplitude * Short.MAX_VALUE);
            pcm[i * 2] = (byte) (sample & 0xFF);
            pcm[i * 2 + 1] = (byte) ((sample >> 8) & 0xFF);
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(wavHeader(pcm.length));
            out.write(pcm);
        }
        return file;
    }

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
