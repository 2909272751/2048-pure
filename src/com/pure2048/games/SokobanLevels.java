package com.pure2048.games;

/** Hand made Sokoban levels, ordered from trivial to tricky. */
public final class SokobanLevels {

    private SokobanLevels() {
    }

    public static final String[][] LEVELS = {
            {
                    "#######",
                    "#     #",
                    "# .$@ #",
                    "#     #",
                    "#######"
            },
            {
                    "#######",
                    "#     #",
                    "#  .  #",
                    "#  $  #",
                    "#  @  #",
                    "#######"
            },
            {
                    "#########",
                    "#       #",
                    "# .$ $.#",
                    "#   @   #",
                    "#########"
            },
            {
                    "#######",
                    "#     #",
                    "# . . #",
                    "# $ $ #",
                    "#  @  #",
                    "#######"
            },
            {
                    "########",
                    "#      #",
                    "#  #   #",
                    "# .$   #",
                    "#  @   #",
                    "########"
            },
            {
                    "#########",
                    "#       #",
                    "# . . . #",
                    "# $ $ $ #",
                    "#   @   #",
                    "#########"
            },
            {
                    "##########",
                    "#        #",
                    "#  $  .  #",
                    "#  @     #",
                    "#  $  .  #",
                    "#        #",
                    "##########"
            }
    };

    public static int count() {
        return LEVELS.length;
    }

    public static String[] level(int index) {
        return LEVELS[index % LEVELS.length];
    }
}
