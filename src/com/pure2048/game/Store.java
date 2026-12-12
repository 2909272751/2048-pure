package com.pure2048.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;

import com.pure2048.core.Game;
import com.pure2048.core.Stats;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Persistence. Board + full undo history live in one small binary file per
 * board size, written atomically (tmp + fsync + rename) so a crash can never
 * leave a half written save behind. Writes are debounced during play and
 * flushed synchronously from {@code onPause}.
 */
public final class Store {

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    /** The game is classic 4x4 only. */
    public static final int BOARD_SIZE = 4;

    private static final String PREFS = "pure2048";
    private static final String KEY_THEME = "theme";
    private static final String KEY_HAPTICS = "haptics";
    private static final String KEY_SOUND = "sound";
    private static final String KEY_HAPTIC_STRENGTH = "haptic_strength";
    private static final long SAVE_DELAY_MS = 450L;
    private static final long MAX_SAVE_BYTES = 32L * 1024L * 1024L;

    private final Context context;
    private final SharedPreferences prefs;
    private final File dir;
    private final File statsFile;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object writeLock = new Object();
    private final ExecutorService io;
    private final Map<Integer, byte[]> pendingGames = new HashMap<Integer, byte[]>();
    private byte[] pendingStats;
    private boolean scheduled;

    private final Runnable flushTask = new Runnable() {
        @Override
        public void run() {
            scheduled = false;
            Map<Integer, byte[]> games;
            byte[] stats;
            synchronized (pendingGames) {
                if (pendingGames.isEmpty() && pendingStats == null) {
                    return;
                }
                games = new HashMap<Integer, byte[]>(pendingGames);
                pendingGames.clear();
                stats = pendingStats;
                pendingStats = null;
            }
            io.execute(new Writer(games, stats));
        }
    };

    public Store(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.dir = new File(this.context.getFilesDir(), "games");
        if (!dir.exists() && !dir.mkdirs()) {
            // Non fatal: saves will simply be skipped.
        }
        this.statsFile = new File(this.context.getFilesDir(), "stats.bin");
        this.io = Executors.newSingleThreadExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "2048-store");
                thread.setDaemon(true);
                return thread;
            }
        });
    }

    // ------------------------------------------------------------- settings

    public int theme() {
        return clamp(prefs.getInt(KEY_THEME, THEME_SYSTEM), THEME_SYSTEM, THEME_DARK);
    }

    public void setTheme(int theme) {
        prefs.edit().putInt(KEY_THEME, clamp(theme, THEME_SYSTEM, THEME_DARK)).apply();
    }

    public boolean isDark() {
        int theme = theme();
        if (theme == THEME_DARK) {
            return true;
        }
        if (theme == THEME_LIGHT) {
            return false;
        }
        int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    public int themeRes() {
        switch (theme()) {
            case THEME_LIGHT:
                return R.style.AppTheme_Light;
            case THEME_DARK:
                return R.style.AppTheme_Dark;
            default:
                return R.style.AppTheme;
        }
    }

    public boolean haptics() {
        return prefs.getBoolean(KEY_HAPTICS, true);
    }

    public void setHaptics(boolean enabled) {
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply();
    }

    /** 0 = light, 1 = medium, 2 = strong. */
    public int hapticStrength() {
        return clamp(prefs.getInt(KEY_HAPTIC_STRENGTH, 2), 0, 2);
    }

    public void setHapticStrength(int strength) {
        prefs.edit().putInt(KEY_HAPTIC_STRENGTH, clamp(strength, 0, 2)).apply();
    }

    public boolean sound() {
        return prefs.getBoolean(KEY_SOUND, true);
    }

    public void setSound(boolean enabled) {
        prefs.edit().putBoolean(KEY_SOUND, enabled).apply();
    }
    // ------------------------------------------------------------- mini games

    public int sokobanLevel() {
        return clamp(prefs.getInt("sokoban_level", 0), 0, 99);
    }

    public void setSokobanLevel(int level) {
        prefs.edit().putInt("sokoban_level", Math.max(0, level)).apply();
    }

    public int sokobanSolvedMask() {
        return prefs.getInt("sokoban_solved", 0);
    }

    public void setSokobanSolvedMask(int mask) {
        prefs.edit().putInt("sokoban_solved", mask).apply();
    }

    public int klotskiBest() {
        return prefs.getInt("klotski_best", 0);
    }

    public void setKlotskiBest(int moves) {
        prefs.edit().putInt("klotski_best", Math.max(0, moves)).apply();
    }

    public int jumpBest() {
        return prefs.getInt("jump_best", 0);
    }

    public void setJumpBest(int score) {
        prefs.edit().putInt("jump_best", Math.max(0, score)).apply();
    }
    // ------------------------------------------------------- number puzzle

    public int numberSize() {
        return clamp(prefs.getInt("number_size", 4), 3, 5);
    }

    public void setNumberSize(int size) {
        prefs.edit().putInt("number_size", clamp(size, 3, 5)).apply();
    }

    public int numberBest(int size) {
        return prefs.getInt("number_best_" + size, 0);
    }

    public void setNumberBest(int size, int moves) {
        prefs.edit().putInt("number_best_" + size, Math.max(0, moves)).apply();
    }

    /** Saved board: "size,moves,seconds,cell0,cell1,..."; empty when none. */
    public String numberState() {
        return prefs.getString("number_state", "");
    }

    public void setNumberState(String state) {
        prefs.edit().putString("number_state", state == null ? "" : state).apply();
    }

    public void clearNumberState() {
        prefs.edit().remove("number_state").apply();
    }

    // --------------------------------------------------------- stack match

    public int stackLevel() {
        return clamp(prefs.getInt("stack_level", 1), 1, 99);
    }

    public void setStackLevel(int level) {
        prefs.edit().putInt("stack_level", Math.max(1, level)).apply();
    }

    public int stackBest() {
        return prefs.getInt("stack_best", 0);
    }

    public void setStackBest(int score) {
        prefs.edit().putInt("stack_best", Math.max(0, score)).apply();
    }

    // ------------------------------------------------------------- doudizhu

    public boolean ddzExpert() {
        return prefs.getBoolean("ddz_expert", false);
    }

    /** 0 = 简单, 1 = 普通, 2 = 高手, 3 = 大师. */
    public int ddzDifficulty() {
        int value = prefs.getInt("ddz_difficulty", -1);
        if (value < 0) {
            // Migrate the old on/off switch.
            return ddzExpert() ? 2 : 1;
        }
        return clamp(value, 0, 3);
    }

    public void setDdzDifficulty(int difficulty) {
        prefs.edit()
                .putInt("ddz_difficulty", clamp(difficulty, 0, 3))
                .putBoolean("ddz_expert", difficulty >= 2)
                .apply();
    }

    public void setDdzExpert(boolean expert) {
        prefs.edit().putBoolean("ddz_expert", expert).apply();
    }

    public int bjChips() {
        return clamp(prefs.getInt("bj_chips", 1000), 0, 1000000);
    }

    public void setBjChips(int chips) {
        prefs.edit().putInt("bj_chips", Math.max(0, chips)).apply();
    }

    public boolean ddzCounter() {
        return prefs.getBoolean("ddz_counter", true);
    }

    public void setDdzCounter(boolean on) {
        prefs.edit().putBoolean("ddz_counter", on).apply();
    }

    public boolean ddzShuffle() {
        return prefs.getBoolean("ddz_shuffle", true);
    }

    public void setDdzShuffle(boolean shuffle) {
        prefs.edit().putBoolean("ddz_shuffle", shuffle).apply();
    }

    public boolean ddzAutoSort() {
        return prefs.getBoolean("ddz_auto_sort", true);
    }

    public void setDdzAutoSort(boolean sort) {
        prefs.edit().putBoolean("ddz_auto_sort", sort).apply();
    }

    public boolean ddzSound() {
        return prefs.getBoolean("ddz_sound", true);
    }

    public void setDdzSound(boolean on) {
        prefs.edit().putBoolean("ddz_sound", on).apply();
    }

    /** Wins minus losses at the 1x stake, kept across every round. */
    public int ddzNet() {
        return prefs.getInt("ddz_net", 0);
    }

    public void addDdzNet(int delta) {
        prefs.edit().putInt("ddz_net", ddzNet() + delta).apply();
    }

    public int ddzGames() {
        return prefs.getInt("ddz_games", 0);
    }

    public int ddzWins() {
        return prefs.getInt("ddz_wins", 0);
    }

    public void recordDdzResult(int delta, boolean win) {
        prefs.edit()
                .putInt("ddz_net", ddzNet() + delta)
                .putInt("ddz_games", ddzGames() + 1)
                .putInt("ddz_wins", ddzWins() + (win ? 1 : 0))
                .apply();
    }

    /** Wipes high scores and level progress but keeps theme/sound preferences. */
    public void resetGameRecords() {
        prefs.edit()
                .putInt("sokoban_level", 0)
                .putInt("sokoban_solved", 0)
                .putInt("klotski_best", 0)
                .putInt("jump_best", 0)
                .putInt("number_best_3", 0)
                .putInt("number_best_4", 0)
                .putInt("number_best_5", 0)
                .remove("number_state")
                .apply();
    }

    // ----------------------------------------------------------------- saves

    public Game loadGame() {
        File file = stateFile(BOARD_SIZE);
        if (!file.exists()) {
            return null;
        }
        try {
            byte[] data = readAll(file);
            Game game = Game.read(new DataInputStream(new ByteArrayInputStream(data)));
            return game.size() == BOARD_SIZE ? game : null;
        } catch (Exception corrupt) {
            file.delete();
            return null;
        }
    }

    public void saveGame(Game game) {
        final byte[] data;
        try {
            data = encode(game);
        } catch (IOException impossible) {
            return;
        }
        synchronized (pendingGames) {
            pendingGames.put(game.size(), data);
        }
        schedule();
    }

    public Stats loadStats() {
        if (!statsFile.exists()) {
            return new Stats();
        }
        try {
            return Stats.decode(readAll(statsFile));
        } catch (Exception corrupt) {
            return new Stats();
        }
    }

    public void saveStats(Stats stats) {
        synchronized (pendingGames) {
            pendingStats = stats.encode();
        }
        schedule();
    }

    /**
     * Serialises and writes everything pending on the calling thread. Called
     * from {@code onPause} so no progress is ever lost when the process dies.
     */
    public void flush() {
        main.removeCallbacks(flushTask);
        scheduled = false;
        Map<Integer, byte[]> games;
        byte[] stats;
        synchronized (pendingGames) {
            games = new HashMap<Integer, byte[]>(pendingGames);
            pendingGames.clear();
            stats = pendingStats;
            pendingStats = null;
        }
        for (Map.Entry<Integer, byte[]> entry : games.entrySet()) {
            writeAtomic(stateFile(entry.getKey()), entry.getValue());
        }
        if (stats != null) {
            writeAtomic(statsFile, stats);
        }
    }

    public void clearAll() {
        synchronized (pendingGames) {
            pendingGames.clear();
            pendingStats = null;
            scheduled = false;
        }
        main.removeCallbacks(flushTask);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                file.delete();
            }
        }
        statsFile.delete();
    }

    // ------------------------------------------------------------- internals

    private void schedule() {
        if (scheduled) {
            return;
        }
        scheduled = true;
        main.postDelayed(flushTask, SAVE_DELAY_MS);
    }

    private File stateFile(int size) {
        return new File(dir, "state_" + size + ".bin");
    }

    private static byte[] encode(Game game) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(8192);
        DataOutputStream out = new DataOutputStream(bytes);
        game.write(out);
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] readAll(File file) throws IOException {
        long length = file.length();
        if (length <= 0L || length > MAX_SAVE_BYTES) {
            throw new IOException("unexpected save size " + length);
        }
        byte[] data = new byte[(int) length];
        FileInputStream in = new FileInputStream(file);
        try {
            int offset = 0;
            while (offset < data.length) {
                int read = in.read(data, offset, data.length - offset);
                if (read < 0) {
                    throw new IOException("truncated save");
                }
                offset += read;
            }
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
                // nothing to do
            }
        }
        return data;
    }

    private void writeAtomic(File file, byte[] data) {
        synchronized (writeLock) {
            File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
            FileOutputStream out = null;
            try {
                out = new FileOutputStream(tmp);
                out.write(data);
                out.flush();
                out.getFD().sync();
                out.close();
                out = null;
            } catch (IOException failure) {
                if (out != null) {
                    try {
                        out.close();
                    } catch (IOException ignored) {
                        // nothing to do
                    }
                }
                tmp.delete();
                return;
            }
            if (!tmp.renameTo(file)) {
                file.delete();
                if (!tmp.renameTo(file)) {
                    tmp.delete();
                }
            }
        }
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }

    private final class Writer implements Runnable {
        private final Map<Integer, byte[]> games;
        private final byte[] stats;

        Writer(Map<Integer, byte[]> games, byte[] stats) {
            this.games = games;
            this.stats = stats;
        }

        @Override
        public void run() {
            for (Map.Entry<Integer, byte[]> entry : games.entrySet()) {
                writeAtomic(stateFile(entry.getKey()), entry.getValue());
            }
            if (stats != null) {
                writeAtomic(statsFile, stats);
            }
        }
    }
}


