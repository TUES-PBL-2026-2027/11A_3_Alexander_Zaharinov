package com.clubrank.data.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.clubrank.data.TournamentRepository;
import com.clubrank.model.FormatType;
import com.clubrank.model.Mode;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideFormingType;
import com.clubrank.model.Tournament;

@Repository
public class PostgresTournamentRepository implements TournamentRepository {

    private final JdbcClient jdbc;

    public PostgresTournamentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Tournament create(String name, Mode mode, FormatType format, SeedingType seeding,
            SideFormingType sideForming, Instant createdAt, List<Long> participantIdsBySeed) {
        long id = jdbc.sql("""
                        INSERT INTO tournament (name, game, mode, format, seeding, side_forming, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                        """)
                .params(name, mode.game().name(), mode.name(), format.name(), seeding.name(),
                        sideForming == null ? null : sideForming.name(), createdAt.atOffset(ZoneOffset.UTC))
                .query(Long.class)
                .single();
        for (int i = 0; i < participantIdsBySeed.size(); i++) {
            jdbc.sql("INSERT INTO tournament_entry (tournament_id, participant_id, seed) VALUES (?, ?, ?)")
                    .params(id, participantIdsBySeed.get(i), i + 1)
                    .update();
        }
        return new Tournament(id, name, mode, format, seeding, sideForming, createdAt);
    }

    @Override
    public Optional<Tournament> findById(long id) {
        return jdbc.sql("SELECT id, name, mode, format, seeding, side_forming, created_at FROM tournament WHERE id = ?")
                .param(id)
                .query((row, number) -> toTournament(row))
                .optional();
    }

    @Override
    public List<Long> findEntrantIds(long tournamentId) {
        return jdbc.sql("SELECT participant_id FROM tournament_entry WHERE tournament_id = ? ORDER BY seed")
                .param(tournamentId)
                .query(Long.class)
                .list();
    }

    private Tournament toTournament(ResultSet row) throws SQLException {
        String sideForming = row.getString("side_forming");
        return new Tournament(
                row.getLong("id"),
                row.getString("name"),
                Mode.valueOf(row.getString("mode")),
                FormatType.valueOf(row.getString("format")),
                SeedingType.valueOf(row.getString("seeding")),
                sideForming == null ? null : SideFormingType.valueOf(sideForming),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
