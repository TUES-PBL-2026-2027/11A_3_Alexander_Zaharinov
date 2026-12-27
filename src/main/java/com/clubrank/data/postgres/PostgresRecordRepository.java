package com.clubrank.data.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.clubrank.data.RecordRepository;
import com.clubrank.model.ClubRecord;
import com.clubrank.model.Mode;
import com.clubrank.model.RecordType;

@Repository
public class PostgresRecordRepository implements RecordRepository {

    private final JdbcClient jdbc;

    public PostgresRecordRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void replaceAll(Mode mode, List<ClubRecord> records) {
        jdbc.sql("DELETE FROM club_record WHERE mode = ?")
                .param(mode.name())
                .update();
        for (ClubRecord record : records) {
            jdbc.sql("""
                            INSERT INTO club_record (game, mode, record_type, track_id, participant_id, match_id, value)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """)
                    .params(mode.game().name(), mode.name(), record.type().name(), record.trackId(),
                            record.participantId(), record.matchId(), record.value())
                    .update();
        }
    }

    @Override
    public List<ClubRecord> findByMode(Mode mode) {
        return jdbc.sql("""
                        SELECT record_type, mode, track_id, participant_id, match_id, value FROM club_record
                        WHERE mode = ?
                        ORDER BY record_type, track_id, participant_id
                        """)
                .param(mode.name())
                .query((row, number) -> toRecord(row))
                .list();
    }

    private ClubRecord toRecord(ResultSet row) throws SQLException {
        return new ClubRecord(
                RecordType.valueOf(row.getString("record_type")),
                Mode.valueOf(row.getString("mode")),
                row.getObject("track_id", Long.class),
                row.getLong("participant_id"),
                row.getLong("match_id"),
                row.getDouble("value"));
    }
}
