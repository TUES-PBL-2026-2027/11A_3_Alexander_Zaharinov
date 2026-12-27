package com.clubrank.data.postgres;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.clubrank.data.RatingRepository;
import com.clubrank.model.Mode;
import com.clubrank.model.RatingChange;

@Repository
public class PostgresRatingRepository implements RatingRepository {

    private final JdbcClient jdbc;

    public PostgresRatingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // DISTINCT ON keeps the first row of each participant, and the order puts their latest match first.
    @Override
    public Map<Long, Double> currentRatings(Mode mode) {
        Map<Long, Double> ratings = new HashMap<>();
        jdbc.sql("""
                        SELECT DISTINCT ON (r.participant_id) r.participant_id, r.rating_after
                        FROM rating_change r
                        JOIN match m ON m.id = r.match_id
                        WHERE m.mode = ?
                        ORDER BY r.participant_id, m.played_at DESC, m.id DESC
                        """)
                .param(mode.name())
                .query(row -> {
                    ratings.put(row.getLong("participant_id"), row.getDouble("rating_after"));
                });
        return ratings;
    }

    @Override
    public List<RatingChange> history(long participantId, Mode mode) {
        return jdbc.sql("""
                        SELECT r.match_id, r.participant_id, r.rating_before, r.rating_after
                        FROM rating_change r
                        JOIN match m ON m.id = r.match_id
                        WHERE r.participant_id = ? AND m.mode = ?
                        ORDER BY m.played_at, m.id
                        """)
                .params(participantId, mode.name())
                .query((row, number) -> new RatingChange(row.getLong("match_id"), row.getLong("participant_id"),
                        row.getDouble("rating_before"), row.getDouble("rating_after")))
                .list();
    }

    @Override
    public void save(List<RatingChange> changes) {
        for (RatingChange change : changes) {
            jdbc.sql("""
                            INSERT INTO rating_change (match_id, participant_id, rating_before, rating_after)
                            VALUES (?, ?, ?, ?)
                            """)
                    .params(change.matchId(), change.participantId(), change.ratingBefore(), change.ratingAfter())
                    .update();
        }
    }

    @Override
    public void deleteAll(Mode mode) {
        jdbc.sql("DELETE FROM rating_change WHERE match_id IN (SELECT id FROM match WHERE mode = ?)")
                .param(mode.name())
                .update();
    }
}
