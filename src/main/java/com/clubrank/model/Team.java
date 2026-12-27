package com.clubrank.model;

import java.util.List;

/** A CS2 or F1 team with its current roster. */
public record Team(long id, GameType game, String name, List<Player> players) implements Participant {

    // A copy that cannot be changed, so the roster only changes through the service.
    public Team {
        players = List.copyOf(players);
    }

    @Override
    public String displayName() {
        return name;
    }

    @Override
    public List<Long> competitorIds() {
        return List.of(id);
    }
}
