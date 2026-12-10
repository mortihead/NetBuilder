package ru.setevik.game;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;

final class Network {
    final Difficulty difficulty;
    final int server, size;
    static final int[] DX = {0, 1, 0, -1}, DY = {-1, 0, 1, 0};
    final int[] ports;
    final boolean[] online;
    int moves, connected, computers;

    long startedAt = -1, finishedAt = -1;

    Network(Difficulty difficulty, int[] savedPorts, int savedMoves) {
        this.difficulty = difficulty;
        size = difficulty.rows * difficulty.cols;
        server = ((difficulty.rows - 1) / 2) * difficulty.cols + (difficulty.cols - 1) / 2;
        online = new boolean[size];
        if (savedPorts != null && savedPorts.length == size) {
            ports = savedPorts.clone();
            moves = savedMoves;
            refresh();
            return;
        }
        ports = new int[size];
        Random random = new Random();
        int[] solved = generateSolved(random);
        do {
            System.arraycopy(solved, 0, ports, 0, size);
            if (difficulty == Difficulty.LAMER) {
                shuffleBeginnerCables(random);
            } else {
                for (int i = 0; i < size; i++) {
                    if (canRotate(i)) {
                        int turns = random.nextInt(4);
                        for (int j = 0; j < turns; j++) ports[i] = rotate(ports[i], true);
                    }
                }
            }
            refresh();
        } while (won());
    }

    private void shuffleBeginnerCables(Random random) {
        ArrayList<Integer> cables = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            if (isServerExit(i, ports)) {
                ports[i] = rotate(ports[i], true);
            } else if (canRotate(i)) {
                cables.add(i);
            }
        }
        Collections.shuffle(cables, random);
        int count = Math.min(cables.size(), 1 + random.nextInt(3));
        for (int i = 0; i < count; i++) {
            int cell = cables.get(i);
            ports[cell] = rotate(ports[cell], random.nextBoolean());
        }
    }

    int[] generateSolved(Random random) {
        int target = size - random.nextInt(4);
        int[] solved;
        do {
            solved = growTree(random, target);
        } while (solved == null);
        return solved;
    }

    private int[] growTree(Random random, int target) {
        int[] solved = new int[size];
        int[] candidates = new int[size * 4];
        if (difficulty == Difficulty.LAMER) {
            // Два прямых кабеля у сервера отключают всю сеть при повороте на 90 градусов.
            int axis = random.nextInt(2);
            for (int d = axis; d < 4; d += 2) {
                connect(solved, server, d);
                connect(solved, neighbor(server, d), d);
            }
        } else {
            for (int d = 0; d < 4; d++) connect(solved, server, d);
        }
        for (int occupied = 5; occupied < target; occupied++) {
            int count = 0;
            for (int i = 0; i < size; i++) {
                if (solved[i] == 0 || Integer.bitCount(solved[i]) >= 3) continue;
                if (difficulty == Difficulty.LAMER && (i == server || isServerExit(i, solved))) continue;
                for (int d = 0; d < 4; d++) {
                    int next = neighbor(i, d);
                    if (next >= 0 && solved[next] == 0) candidates[count++] = i * 4 + d;
                }
            }
            if (count == 0) return null;
            int edge = candidates[random.nextInt(count)];
            connect(solved, edge / 4, edge % 4);
        }
        return solved;
    }

    private boolean isServerExit(int cell, int[] layout) {
        for (int d = 0; d < 4; d++) {
            if ((layout[server] & (1 << d)) != 0 && neighbor(server, d) == cell) return true;
        }
        return false;
    }

    private void connect(int[] layout, int cell, int direction) {
        layout[cell] |= 1 << direction;
        layout[neighbor(cell, direction)] |= 1 << ((direction + 2) % 4);
    }

    int neighbor(int i, int d) {
        int cols = difficulty.cols, rows = difficulty.rows;
        int x = i % cols + DX[d], y = i / cols + DY[d];
        if (difficulty.wraps) return ((y + rows) % rows) * cols + (x + cols) % cols;
        if (x < 0 || x >= cols || y < 0 || y >= rows) return -1;
        return y * cols + x;
    }

    boolean isComputer(int i) { return i != server && Integer.bitCount(ports[i]) == 1; }
    boolean canRotate(int i) {
        return i != server && ports[i] != 0 && (difficulty != Difficulty.LAMER || !isComputer(i));
    }
    private static int rotate(int mask, boolean clockwise) {
        if (clockwise) return ((mask << 1) & 15) | (mask >> 3);
        return (mask >> 1) | ((mask & 1) << 3);
    }
    boolean won() { return connected == computers; }
    int speedBonus() {
        if (finishedAt < 0 || startedAt < 0) return 0;
        long elapsedMinutes = (finishedAt - startedAt) / 60_000;
        return (int) Math.max(0, 4 - elapsedMinutes);
    }

    int score() { return Math.max(0, 1000 - moves * 5) + speedBonus(); }

    boolean turn(int i, boolean clockwise, long now) {
        if (won() || !canRotate(i)) return false;
        if (startedAt < 0) startedAt = now;
        ports[i] = rotate(ports[i], clockwise);
        moves++;
        refresh();
        if (won()) finishedAt = now;
        return true;
    }

    void refresh() {
        Arrays.fill(online, false);
        connected = 0;
        computers = 0;
        for (int i = 0; i < size; i++) {
            if (isComputer(i)) computers++;
        }
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(server);
        online[server] = true;
        while (!queue.isEmpty()) {
            int i = queue.removeFirst();
            if (isComputer(i)) connected++;
            for (int d = 0; d < 4; d++) {
                if ((ports[i] & (1 << d)) == 0) continue;
                int n = neighbor(i, d);
                if (n >= 0 && !online[n] && (ports[n] & (1 << ((d + 2) % 4))) != 0) {
                    online[n] = true;
                    queue.add(n);
                }
            }
        }
    }
}
