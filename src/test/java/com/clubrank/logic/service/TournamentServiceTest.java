package com.clubrank.logic.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.clubrank.data.MatchRepository;
import com.clubrank.data.ParticipantRepository;
import com.clubrank.data.TournamentRepository;
import com.clubrank.data.TrackRepository;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.logic.format.KnockoutFormat;
import com.clubrank.logic.game.FifaGame;
import com.clubrank.logic.seeding.ByInGameRating;
import com.clubrank.logic.sides.FixedLineups;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideFormingType;
import com.clubrank.model.Team;

/** Only the refused cases. Creating a tournament that works is tested on the real database. */
@ExtendWith(MockitoExtension.class)
class TournamentServiceTest {

    @Mock
    private TournamentRepository tournaments;

    @Mock
    private MatchRepository matches;

    @Mock
    private ParticipantRepository participants;

    @Mock
    private TrackRepository tracks;

    private TournamentService service;

    private final Player ana = new Player(1, "Ana", null, null);

    @BeforeEach
    void createTheService() {
        RuleBook rules = new RuleBook(List.of(new FifaGame()), List.of(new KnockoutFormat()),
                List.of(new ByInGameRating()), List.of(new FixedLineups()));
        service = new TournamentService(tournaments, matches, participants, tracks, rules, Clock.systemUTC());
    }

    @Test
    void theGameMustAllowTheFormat() {
        assertThrows(InvalidInputException.class,
                () -> create(Mode.FIFA_1V1, FormatType.CHAMPIONSHIP, List.of(1L, 2L)));
        verifyNoInteractions(tournaments, matches);
    }

    @Test
    void modesThatAreNotBuiltYetAreRefused() {
        assertThrows(InvalidInputException.class,
                () -> create(Mode.CS2_5V5, FormatType.KNOCKOUT, List.of(1L, 2L)));
        verifyNoInteractions(tournaments, matches);
    }

    @Test
    void sideFormingIsRequiredForBiggerFifaSidesAndRefusedOtherwise() {
        assertThrows(InvalidInputException.class,
                () -> create(Mode.FIFA_2V2, FormatType.KNOCKOUT, List.of(1L, 2L, 3L, 4L)));
        assertThrows(InvalidInputException.class, () -> service.create("Cup", Mode.FIFA_1V1, FormatType.KNOCKOUT,
                SeedingType.IN_GAME_RATING, List.of(1L, 2L), SideFormingType.FIXED_LINEUPS));
        verifyNoInteractions(tournaments, matches, participants);
    }

    @Test
    void thePlayersMustMakeAtLeastTwoWholeSides() {
        when(participants.findByIds(List.of(1L, 2L))).thenReturn(Map.of(1L, ana, 2L, player(2)));
        when(participants.findByIds(List.of(1L, 2L, 3L)))
                .thenReturn(Map.of(1L, ana, 2L, player(2), 3L, player(3)));

        for (List<Long> ids : List.of(List.of(1L, 2L), List.of(1L, 2L, 3L))) {
            assertThrows(InvalidInputException.class, () -> service.create("Cup", Mode.FIFA_2V2,
                    FormatType.KNOCKOUT, SeedingType.IN_GAME_RATING, ids, SideFormingType.FIXED_LINEUPS));
        }
        verifyNoInteractions(tournaments, matches);
    }

    private static Player player(long id) {
        return new Player(id, "P" + id, null, null);
    }

    @Test
    void thereMustBeTwoDifferentEntrants() {
        assertThrows(InvalidInputException.class,
                () -> create(Mode.FIFA_1V1, FormatType.KNOCKOUT, List.of(1L)));
        assertThrows(InvalidInputException.class,
                () -> create(Mode.FIFA_1V1, FormatType.KNOCKOUT, List.of(1L, 1L)));
        verifyNoInteractions(tournaments, matches);
    }

    @Test
    void everyEntrantMustExist() {
        when(participants.findByIds(List.of(1L, 2L))).thenReturn(Map.of(1L, ana));

        assertThrows(NotFoundException.class,
                () -> create(Mode.FIFA_1V1, FormatType.KNOCKOUT, List.of(1L, 2L)));
        verifyNoInteractions(tournaments, matches);
    }

    @Test
    void aTeamCannotEnterFifaOneAgainstOne() {
        when(participants.findByIds(List.of(1L, 2L)))
                .thenReturn(Map.of(1L, ana, 2L, new Team(2, GameType.CS2, "Wolves", List.of())));

        assertThrows(InvalidInputException.class,
                () -> create(Mode.FIFA_1V1, FormatType.KNOCKOUT, List.of(1L, 2L)));
        verifyNoInteractions(tournaments, matches);
    }

    private void create(Mode mode, FormatType format, List<Long> ids) {
        service.create("Cup", mode, format, SeedingType.IN_GAME_RATING, ids);
    }
}
