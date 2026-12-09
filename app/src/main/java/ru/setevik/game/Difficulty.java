package ru.setevik.game;

enum Difficulty {
    LAMER("Ламер", 6, 6, false),
    WINDOWS("Виндузятник", 7, 9, false),
    HACKER("Хакер", 7, 9, true);

    final String label;
    final int cols, rows;
    final boolean wraps;

    Difficulty(String label, int cols, int rows, boolean wraps) {
        this.label = label;
        this.cols = cols;
        this.rows = rows;
        this.wraps = wraps;
    }
}
