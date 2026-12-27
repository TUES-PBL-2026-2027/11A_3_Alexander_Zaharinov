package com.clubrank.data.postgres;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.clubrank.data.PlayerRepository;
import com.clubrank.model.Player;

@Repository
public class PostgresPlayerRepository implements PlayerRepository {

    private static final String SELECT = "SELECT id, nickname, fifa_rating, f1_rating FROM player ";

    private final JdbcClient jdbc;

    public PostgresPlayerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // Two inserts, because a player shares its id with participant.
    // The service's transaction makes sure that both happen or neither does.
    @Override
    public Player create(String nickname, Integer fifaRating, Integer f1Rating) {
        long id = jdbc.sql("INSERT INTO participant (type) VALUES ('PLAYER') RETURNING id")
                .query(Long.class)
                .single();
        jdbc.sql("INSERT INTO player (id, nickname, fifa_rating, f1_rating) VALUES (?, ?, ?, ?)")
                .params(id, nickname, fifaRating, f1Rating)
                .update();
        return new Player(id, nickname, fifaRating, f1Rating);
    }

    @Override
    public void update(Player player) {
        jdbc.sql("UPDATE player SET nickname = ?, fifa_rating = ?, f1_rating = ? WHERE id = ?")
                .params(player.nickname(), player.fifaRating(), player.f1Rating(), player.id())
                .update();
    }

    @Override
    public Optional<Player> findById(long id) {
        return jdbc.sql(SELECT + "WHERE id = ?")
                .param(id)
                .query((row, number) -> toPlayer(row))
                .optional();
    }

    @Override
    public Optional<Player> findByNickname(String nickname) {
        return jdbc.sql(SELECT + "WHERE nickname = ?")
                .param(nickname)
                .query((row, number) -> toPlayer(row))
                .optional();
    }

    @Override
    public List<Player> findAll() {
        return jdbc.sql(SELECT + "ORDER BY nickname")
                .query((row, number) -> toPlayer(row))
                .list();
    }

    // Used by PostgresParticipantRepository. The ids must not be empty: "IN ()" is not valid SQL.
    public List<Player> findByIds(Collection<Long> ids) {
        return jdbc.sql(SELECT + "WHERE id IN (:ids)")
                .param("ids", ids)
                .query((row, number) -> toPlayer(row))
                .list();
    }

    // getObject, not getInt: getInt would turn a missing rating into 0.
    static Player toPlayer(ResultSet row) throws SQLException {
        return new Player(
                row.getLong("id"),
                row.getString("nickname"),
                row.getObject("fifa_rating", Integer.class),
                row.getObject("f1_rating", Integer.class));
    }
}
