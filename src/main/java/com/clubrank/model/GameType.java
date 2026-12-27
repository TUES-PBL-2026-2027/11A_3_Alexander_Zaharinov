package com.clubrank.model;

public enum GameType {
    FIFA, CS2, F1;

    // In FIFA a side is formed for one tournament, so there are no lasting teams.
    public boolean hasTeams() {
        return this != FIFA;
    }
}
