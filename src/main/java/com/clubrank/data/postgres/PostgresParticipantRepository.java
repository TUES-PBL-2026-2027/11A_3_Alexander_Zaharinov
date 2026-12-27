package com.clubrank.data.postgres;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.clubrank.data.ParticipantRepository;
import com.clubrank.model.Lineup;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;

@Repository
public class PostgresParticipantRepository implements ParticipantRepository {

    private final JdbcClient jdbc;
    private final PostgresPlayerRepository players;
    private final PostgresTeamRepository teams;

    public PostgresParticipantRepository(JdbcClient jdbc, PostgresPlayerRepository players,
            PostgresTeamRepository teams) {
        this.jdbc = jdbc;
        this.players = players;
        this.teams = teams;
    }

    // Always three queries, one for each kind, however many ids are asked for.
    @Override
    public Map<Long, Participant> findByIds(Collection<Long> ids) {
        Map<Long, Participant> found = new HashMap<>();
        if (ids.isEmpty()) {
            return found;
        }
        players.findByIds(ids).forEach(player -> found.put(player.id(), player));
        teams.findByIds(ids).forEach(team -> found.put(team.id(), team));
        findLineups(ids).forEach(lineup -> found.put(lineup.id(), lineup));
        return found;
    }

    @Override
    public long createLineup(List<Long> playerIds) {
        long id = jdbc.sql("INSERT INTO participant (type) VALUES ('LINEUP') RETURNING id")
                .query(Long.class)
                .single();
        for (long playerId : playerIds) {
            jdbc.sql("INSERT INTO lineup_player (lineup_id, player_id) VALUES (?, ?)")
                    .params(id, playerId)
                    .update();
        }
        return id;
    }

    // A lineup has no table of its own, only its players.
    private List<Lineup> findLineups(Collection<Long> ids) {
        Map<Long, List<Player>> members = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT l.lineup_id, p.id, p.nickname, p.fifa_rating, p.f1_rating
                        FROM lineup_player l
                        JOIN player p ON p.id = l.player_id
                        WHERE l.lineup_id IN (:ids)
                        ORDER BY l.lineup_id, p.nickname
                        """)
                .param("ids", ids)
                .query(row -> {
                    members.computeIfAbsent(row.getLong("lineup_id"), id -> new ArrayList<>())
                            .add(PostgresPlayerRepository.toPlayer(row));
                });
        return members.entrySet().stream()
                .map(entry -> new Lineup(entry.getKey(), entry.getValue()))
                .toList();
    }
}
