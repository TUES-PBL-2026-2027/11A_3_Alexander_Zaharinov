package com.clubrank.data;

import java.util.List;
import java.util.Optional;

import com.clubrank.model.GameType;
import com.clubrank.model.Team;

public interface TeamRepository {

    Team create(GameType game, String name);

    void rename(long teamId, String name);

    void addPlayer(long teamId, long playerId);

    void removePlayer(long teamId, long playerId);

    Optional<Team> findById(long id);

    Optional<Team> findByName(GameType game, String name);

    /** The team the player is in for this game, if any. */
    Optional<Team> findByPlayer(long playerId, GameType game);

    List<Team> findAll();
}
