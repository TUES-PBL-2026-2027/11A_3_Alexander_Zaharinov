package com.clubrank.data.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.clubrank.data.TeamRepository;
import com.clubrank.model.GameType;
import com.clubrank.model.Player;
import com.clubrank.model.Team;

@Repository
public class PostgresTeamRepository implements TeamRepository {

    // One row per member, so a whole list of teams loads with one query.
    // LEFT JOIN keeps the empty teams: they get one row with no player.
    private static final String SELECT = """
            SELECT t.id AS team_id, t.game, t.name, p.id, p.nickname, p.fifa_rating, p.f1_rating
            FROM team t
            LEFT JOIN team_member m ON m.team_id = t.id
            LEFT JOIN player p ON p.id = m.player_id
            """;
    private static final String ORDER = " ORDER BY t.name, t.id, p.nickname";

    private final JdbcClient jdbc;

    public PostgresTeamRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Team create(GameType game, String name) {
        long id = jdbc.sql("INSERT INTO participant (type) VALUES ('TEAM') RETURNING id")
                .query(Long.class)
                .single();
        jdbc.sql("INSERT INTO team (id, game, name) VALUES (?, ?, ?)")
                .params(id, game.name(), name)
                .update();
        return new Team(id, game, name, List.of());
    }

    @Override
    public void rename(long teamId, String name) {
        jdbc.sql("UPDATE team SET name = ? WHERE id = ?")
                .params(name, teamId)
                .update();
    }

    // The game is copied from the team, so it can never disagree with it.
    @Override
    public void addPlayer(long teamId, long playerId) {
        jdbc.sql("INSERT INTO team_member (team_id, player_id, game) SELECT id, ?, game FROM team WHERE id = ?")
                .params(playerId, teamId)
                .update();
    }

    @Override
    public void removePlayer(long teamId, long playerId) {
        jdbc.sql("DELETE FROM team_member WHERE team_id = ? AND player_id = ?")
                .params(teamId, playerId)
                .update();
    }

    @Override
    public Optional<Team> findById(long id) {
        return jdbc.sql(SELECT + "WHERE t.id = ?" + ORDER)
                .param(id)
                .query(this::toTeams)
                .stream()
                .findFirst();
    }

    @Override
    public Optional<Team> findByName(GameType game, String name) {
        return jdbc.sql(SELECT + "WHERE t.game = ? AND t.name = ?" + ORDER)
                .params(game.name(), name)
                .query(this::toTeams)
                .stream()
                .findFirst();
    }

    // The player is looked up in a subquery, so that the result still has the whole roster.
    @Override
    public Optional<Team> findByPlayer(long playerId, GameType game) {
        return jdbc.sql(SELECT + "WHERE t.id IN (SELECT team_id FROM team_member WHERE player_id = ? AND game = ?)"
                        + ORDER)
                .params(playerId, game.name())
                .query(this::toTeams)
                .stream()
                .findFirst();
    }

    @Override
    public List<Team> findAll() {
        return jdbc.sql(SELECT + ORDER)
                .query(this::toTeams);
    }

    // Used by PostgresParticipantRepository. The ids must not be empty.
    public List<Team> findByIds(Collection<Long> ids) {
        return jdbc.sql(SELECT + "WHERE t.id IN (:ids)" + ORDER)
                .param("ids", ids)
                .query(this::toTeams);
    }

    // Puts the rows of each team back together.
    private List<Team> toTeams(ResultSet row) throws SQLException {
        Map<Long, Team> teams = new LinkedHashMap<>(); // keeps the order of the query
        Map<Long, List<Player>> rosters = new LinkedHashMap<>();
        while (row.next()) {
            long teamId = row.getLong("team_id");
            teams.putIfAbsent(teamId, new Team(teamId, GameType.valueOf(row.getString("game")),
                    row.getString("name"), List.of()));
            List<Player> roster = rosters.computeIfAbsent(teamId, id -> new ArrayList<>());
            if (row.getObject("id") != null) {
                roster.add(PostgresPlayerRepository.toPlayer(row));
            }
        }
        return teams.values().stream()
                .map(team -> new Team(team.id(), team.game(), team.name(), rosters.get(team.id())))
                .toList();
    }
}
