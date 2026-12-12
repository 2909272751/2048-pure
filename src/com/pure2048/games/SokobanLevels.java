package com.pure2048.games;

/**
 * Level source for the Sokoban game. Ships the Microban set (111 phone-sized
 * puzzles out of David W. Skinner's 155) instead of hand-rolled easy levels.
 */
public final class SokobanLevels {

    private SokobanLevels() {
    }

    public static int count() {
        return MicrobanLevels.count();
    }

    public static String[] level(int index) {
        return MicrobanLevels.level(index);
    }
}