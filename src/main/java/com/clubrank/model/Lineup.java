package com.clubrank.model;

import java.util.List;
import java.util.stream.Collectors;

/** A FIFA 2v2, 3v3 or 4v4 side. It has no name and no rating of its own. */
public record Lineup(long id, List<Player> players) implements Participant {

    public Lineup {
        players = List.copyOf(players);
    }

    @Override
    public String displayName() {
        return players.stream().map(Player::nickname).collect(Collectors.joining(" & "));
    }

    @Override
    public List<Long> competitorIds() {
        return players.stream().map(Player::id).toList();
    }
}
