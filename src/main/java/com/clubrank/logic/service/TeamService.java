package com.clubrank.logic.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clubrank.data.PlayerRepository;
import com.clubrank.data.TeamRepository;
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.model.GameType;
import com.clubrank.model.Team;

/** A team may have any number of players here. Its size is checked when it enters a tournament. */
@Service
@Transactional
public class TeamService {

    private static final int MAX_NAME = 50;

    private final TeamRepository teams;
    private final PlayerRepository players;

    public TeamService(TeamRepository teams, PlayerRepository players) {
        this.teams = teams;
        this.players = players;
    }

    public Team create(GameType game, String name) {
        if (game == null || !game.hasTeams()) {
            throw new InvalidInputException("Only CS2 and F1 have teams");
        }
        String clean = Names.clean(name, MAX_NAME);
        if (teams.findByName(game, clean).isPresent()) {
            throw taken(clean);
        }
        return teams.create(game, clean);
    }

    public Team rename(long teamId, String name) {
        Team team = get(teamId);
        String clean = Names.clean(name, MAX_NAME);
        if (teams.findByName(team.game(), clean).filter(other -> other.id() != teamId).isPresent()) {
            throw taken(clean);
        }
        teams.rename(teamId, clean);
        return get(teamId);
    }

    public Team addPlayer(long teamId, long playerId) {
        Team team = get(teamId);
        if (players.findById(playerId).isEmpty()) {
            throw new NotFoundException("There is no player with id " + playerId);
        }
        // This also covers a player who is already in this team.
        teams.findByPlayer(playerId, team.game()).ifPresent(current -> {
            throw new ConflictException("The player is already in the " + team.game() + " team " + current.name());
        });
        teams.addPlayer(teamId, playerId);
        return get(teamId);
    }

    public Team removePlayer(long teamId, long playerId) {
        Team team = get(teamId);
        if (team.players().stream().noneMatch(player -> player.id() == playerId)) {
            throw new ConflictException("The player is not in the team " + team.name());
        }
        teams.removePlayer(teamId, playerId);
        return get(teamId);
    }

    public Team get(long id) {
        return teams.findById(id)
                .orElseThrow(() -> new NotFoundException("There is no team with id " + id));
    }

    public List<Team> list() {
        return teams.findAll();
    }

    private ConflictException taken(String name) {
        return new ConflictException("The team name " + name + " is taken");
    }
}
