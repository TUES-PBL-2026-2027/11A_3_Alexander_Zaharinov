package com.clubrank.model;

/** A way of playing a game. Ratings and records are kept separately for each mode. */
public enum Mode {
    FIFA_1V1(GameType.FIFA, 1),
    FIFA_2V2(GameType.FIFA, 2),
    FIFA_3V3(GameType.FIFA, 3),
    FIFA_4V4(GameType.FIFA, 4),
    CS2_5V5(GameType.CS2, 5),
    F1_RACE(GameType.F1, 1); // every driver is a side of their own

    private final GameType game;
    private final int sideSize;

    Mode(GameType game, int sideSize) {
        this.game = game;
        this.sideSize = sideSize;
    }

    public GameType game() {
        return game;
    }

    public int sideSize() {
        return sideSize;
    }

    // A CS2 side is a lasting team, so only the bigger FIFA modes need their sides formed.
    public boolean needsSideForming() {
        return game == GameType.FIFA && sideSize > 1;
    }
}
