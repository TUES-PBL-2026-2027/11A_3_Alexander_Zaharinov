package com.clubrank.data.postgres;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.clubrank.PostgresTest;
import com.clubrank.data.ParticipantRepository;
import com.clubrank.data.PlayerRepository;
import com.clubrank.data.TeamRepository;
import com.clubrank.model.GameType;
import com.clubrank.model.Lineup;
import com.clubrank.model.Player;
import com.clubrank.model.Team;

class PostgresParticipantRepositoryTest extends PostgresTest {

    @Autowired
    private ParticipantRepository participants;

    @Autowired
    private PlayerRepository players;

    @Autowired
    private TeamRepository teams;

    @Test
    void returnsPlayersTeamsAndLineupsInOneMap() {
        Player ana = players.create("Ana", null, null);
        Player boris = players.create("Boris", 75, null);
        Team wolves = teams.create(GameType.CS2, "Wolves");
        teams.addPlayer(wolves.id(), ana.id());
        long lineupId = insertLineup(ana, boris);
        players.create("Not asked for", null, null);

        Map<Long, ?> found = participants.findByIds(List.of(ana.id(), wolves.id(), lineupId, 999L));

        assertEquals(Map.of(
                ana.id(), ana,
                wolves.id(), new Team(wolves.id(), GameType.CS2, "Wolves", List.of(ana)),
                lineupId, new Lineup(lineupId, List.of(ana, boris))), found);
    }

    @Test
    void noIdsGiveAnEmptyMap() {
        assertEquals(Map.of(), participants.findByIds(List.of()));
    }

    // Lineups are only created from step 9, so the test writes one straight into the tables.
    private long insertLineup(Player... members) {
        long id = jdbc.sql("INSERT INTO participant (type) VALUES ('LINEUP') RETURNING id")
                .query(Long.class)
                .single();
        for (Player member : members) {
            jdbc.sql("INSERT INTO lineup_player (lineup_id, player_id) VALUES (?, ?)")
                    .params(id, member.id())
                    .update();
        }
        return id;
    }
}
