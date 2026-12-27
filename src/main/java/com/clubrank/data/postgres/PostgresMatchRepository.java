package com.clubrank.data.postgres;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.clubrank.data.MatchRepository;
import com.clubrank.data.ParticipantRepository;
import com.clubrank.model.Appearance;
import com.clubrank.model.Cs2Stats;
import com.clubrank.model.F1Stats;
import com.clubrank.model.FifaStats;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.PlayerStats;

@Repository
public class PostgresMatchRepository implements MatchRepository {

    private static final String SELECT =
            "SELECT id, tournament_id, mode, round, slot, track_id, played_at FROM match ";

    private final JdbcClient jdbc;
    private final ParticipantRepository participants;

    public PostgresMatchRepository(JdbcClient jdbc, ParticipantRepository participants) {
        this.jdbc = jdbc;
        this.participants = participants;
    }

    @Override
    public void create(long tournamentId, Mode mode, int round, int slot, Long trackId,
            List<Long> participantIds) {
        long id = jdbc.sql("""
                        INSERT INTO match (tournament_id, game, mode, round, slot, track_id)
                        VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                        """)
                .params(tournamentId, mode.game().name(), mode.name(), round, slot, trackId)
                .query(Long.class)
                .single();
        insertEntries(id, participantIds);
    }

    // No tournament means friendly, and then there is no round or slot either.
    @Override
    public long createFriendly(Mode mode, Long trackId, List<Long> participantIds) {
        long id = jdbc.sql("INSERT INTO match (game, mode, track_id) VALUES (?, ?, ?) RETURNING id")
                .params(mode.game().name(), mode.name(), trackId)
                .query(Long.class)
                .single();
        insertEntries(id, participantIds);
        return id;
    }

    @Override
    public Optional<Match> findById(long id) {
        return load(jdbc.sql(SELECT + "WHERE id = ?").param(id)).stream().findFirst();
    }

    @Override
    public List<Match> findByTournament(long tournamentId) {
        return load(jdbc.sql(SELECT + "WHERE tournament_id = ? ORDER BY round, slot").param(tournamentId));
    }

    // The id decides between matches saved at the same moment, so the order is always the same.
    @Override
    public List<Match> findPlayed(Mode mode) {
        return load(jdbc.sql(SELECT + """
                        WHERE mode = ? AND tournament_id IS NOT NULL AND played_at IS NOT NULL
                        ORDER BY played_at, id
                        """)
                .param(mode.name()));
    }

    @Override
    public List<Match> findFriendlies(Mode mode) {
        return load(jdbc.sql(SELECT + """
                        WHERE mode = ? AND tournament_id IS NULL AND played_at IS NOT NULL
                        ORDER BY played_at, id
                        """)
                .param(mode.name()));
    }

    @Override
    public void saveResult(Match match) {
        jdbc.sql("UPDATE match SET played_at = ? WHERE id = ?")
                .params(match.playedAt().atOffset(ZoneOffset.UTC), match.id())
                .update();
        // Deleting an appearance also deletes its stats (ON DELETE CASCADE).
        jdbc.sql("DELETE FROM appearance WHERE match_id = ?")
                .param(match.id())
                .update();
        for (MatchEntry side : match.entries()) {
            long participantId = side.participant().id();
            jdbc.sql("UPDATE match_entry SET score = ?, penalty_score = ? WHERE match_id = ? AND participant_id = ?")
                    .params(side.score(), side.penaltyScore(), match.id(), participantId)
                    .update();
            for (Appearance appearance : side.appearances()) {
                saveAppearance(match.id(), participantId, appearance);
            }
        }
    }

    @Override
    public void replaceParticipants(long matchId, List<Long> participantIds) {
        jdbc.sql("DELETE FROM match_entry WHERE match_id = ?")
                .param(matchId)
                .update();
        insertEntries(matchId, participantIds);
    }

    private void insertEntries(long matchId, List<Long> participantIds) {
        for (long participantId : participantIds) {
            jdbc.sql("INSERT INTO match_entry (match_id, participant_id) VALUES (?, ?)")
                    .params(matchId, participantId)
                    .update();
        }
    }

    private void saveAppearance(long matchId, long participantId, Appearance appearance) {
        long id = jdbc.sql("""
                        INSERT INTO appearance (match_id, participant_id, player_id)
                        VALUES (?, ?, ?) RETURNING id
                        """)
                .params(matchId, participantId, appearance.playerId())
                .query(Long.class)
                .single();
        saveStats(id, appearance.stats());
    }

    // Each game has its own table. The compiler checks that no kind of stats is forgotten here.
    private void saveStats(long appearanceId, PlayerStats written) {
        switch (written) {
            case FifaStats stats -> jdbc.sql("""
                            INSERT INTO fifa_stats (appearance_id, goals, assists, shots, match_rating)
                            VALUES (?, ?, ?, ?, ?)
                            """)
                    .params(appearanceId, stats.goals(), stats.assists(), stats.shots(), stats.matchRating())
                    .update();
            case Cs2Stats stats -> jdbc.sql("""
                            INSERT INTO cs2_stats (appearance_id, kills, deaths, assists, adr, headshot_pct, mvps)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """)
                    .params(appearanceId, stats.kills(), stats.deaths(), stats.assists(), stats.adr(),
                            stats.headshotPct(), stats.mvps())
                    .update();
            case F1Stats stats -> jdbc.sql("""
                            INSERT INTO f1_stats (appearance_id, team_id, grid_position, finish_position,
                                                  total_time_ms, best_lap_ms, pit_stops, penalty_seconds, dnf)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """)
                    .params(appearanceId, stats.teamId(), stats.gridPosition(), stats.finishPosition(),
                            stats.totalTimeMs(), stats.bestLapMs(), stats.pitStops(), stats.penaltySeconds(),
                            stats.dnf())
                    .update();
            case null -> {
                // Nobody wrote the stats down, so there is no row.
            }
        }
    }

    // A match row before its entries are added.
    private record MatchRow(long id, Long tournamentId, Mode mode, Integer round, Integer slot, Long trackId,
            OffsetDateTime playedAt) {
    }

    private record EntryRow(long matchId, long participantId, Integer score, Integer penaltyScore) {
    }

    private record Side(long matchId, long participantId) {
    }

    // The same few queries for one match or for hundreds: matches, entries, appearances, participants.
    private List<Match> load(JdbcClient.StatementSpec matchQuery) {
        List<MatchRow> rows = matchQuery.query((row, number) -> toMatchRow(row)).list();
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> matchIds = rows.stream().map(MatchRow::id).toList();
        List<EntryRow> entries = loadEntries(matchIds);
        Map<Side, List<Appearance>> appearances = loadAppearances(matchIds);
        Map<Long, Participant> found = participants.findByIds(
                entries.stream().map(EntryRow::participantId).distinct().toList());

        Map<Long, List<MatchEntry>> sides = new HashMap<>();
        for (EntryRow entry : entries) {
            sides.computeIfAbsent(entry.matchId(), id -> new ArrayList<>())
                    .add(new MatchEntry(found.get(entry.participantId()), entry.score(), entry.penaltyScore(),
                            appearances.getOrDefault(new Side(entry.matchId(), entry.participantId()), List.of())));
        }
        return rows.stream()
                .map(row -> new Match(row.id(), row.tournamentId(), row.mode(), row.round(), row.slot(),
                        row.trackId(), row.playedAt() == null ? null : row.playedAt().toInstant(),
                        sides.getOrDefault(row.id(), List.of())))
                .toList();
    }

    private MatchRow toMatchRow(ResultSet row) throws SQLException {
        return new MatchRow(
                row.getLong("id"),
                row.getObject("tournament_id", Long.class),
                Mode.valueOf(row.getString("mode")),
                row.getObject("round", Integer.class),
                row.getObject("slot", Integer.class),
                row.getObject("track_id", Long.class),
                row.getObject("played_at", OffsetDateTime.class));
    }

    private List<EntryRow> loadEntries(List<Long> matchIds) {
        return jdbc.sql("""
                        SELECT match_id, participant_id, score, penalty_score FROM match_entry
                        WHERE match_id IN (:ids)
                        ORDER BY match_id, participant_id
                        """)
                .param("ids", matchIds)
                .query((row, number) -> new EntryRow(
                        row.getLong("match_id"),
                        row.getLong("participant_id"),
                        row.getObject("score", Integer.class),
                        row.getObject("penalty_score", Integer.class)))
                .list();
    }

    private Map<Side, List<Appearance>> loadAppearances(List<Long> matchIds) {
        Map<Side, List<Appearance>> appearances = new HashMap<>();
        jdbc.sql("""
                        SELECT a.match_id, a.participant_id, a.player_id,
                               f.goals, f.assists AS fifa_assists, f.shots, f.match_rating,
                               c.kills, c.deaths, c.assists AS cs2_assists, c.adr, c.headshot_pct, c.mvps,
                               r.team_id, r.grid_position, r.finish_position, r.total_time_ms, r.best_lap_ms,
                               r.pit_stops, r.penalty_seconds, r.dnf
                        FROM appearance a
                        LEFT JOIN fifa_stats f ON f.appearance_id = a.id
                        LEFT JOIN cs2_stats c ON c.appearance_id = a.id
                        LEFT JOIN f1_stats r ON r.appearance_id = a.id
                        WHERE a.match_id IN (:ids)
                        ORDER BY a.id
                        """)
                .param("ids", matchIds)
                .query(row -> {
                    Side side = new Side(row.getLong("match_id"), row.getLong("participant_id"));
                    appearances.computeIfAbsent(side, key -> new ArrayList<>())
                            .add(new Appearance(row.getLong("player_id"), toStats(row)));
                });
        return appearances;
    }

    // The LEFT JOINs give nulls for the other games, and for all of them when nobody wrote the stats down.
    private PlayerStats toStats(ResultSet row) throws SQLException {
        if (row.getObject("goals") != null) {
            BigDecimal rating = row.getBigDecimal("match_rating");
            return new FifaStats(row.getInt("goals"), row.getInt("fifa_assists"), row.getInt("shots"),
                    rating == null ? null : rating.doubleValue());
        }
        if (row.getObject("kills") != null) {
            return new Cs2Stats(row.getInt("kills"), row.getInt("deaths"), row.getInt("cs2_assists"),
                    row.getDouble("adr"), row.getDouble("headshot_pct"), row.getInt("mvps"));
        }
        if (row.getObject("finish_position") != null) {
            return new F1Stats(row.getObject("team_id", Long.class), row.getInt("grid_position"),
                    row.getInt("finish_position"), row.getObject("total_time_ms", Integer.class),
                    row.getObject("best_lap_ms", Integer.class), row.getInt("pit_stops"),
                    row.getInt("penalty_seconds"), row.getBoolean("dnf"));
        }
        return null;
    }
}
