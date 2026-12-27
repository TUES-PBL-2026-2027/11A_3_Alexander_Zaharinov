package com.clubrank.model;

import java.util.List;

/** The two in-game ratings are optional, so they are Integer and can be null. */
public record Player(long id, String nickname, Integer fifaRating, Integer f1Rating) implements Participant {

    @Override
    public String displayName() {
        return nickname;
    }

    @Override
    public List<Long> competitorIds() {
        return List.of(id);
    }
}
