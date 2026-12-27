package com.clubrank.logic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.clubrank.data.MatchRepository;
import com.clubrank.data.ParticipantRepository;
import com.clubrank.data.TrackRepository;
import com.clubrank.logic.RuleBook;
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.logic.events.ResultListener;
import com.clubrank.logic.format.KnockoutFormat;
import com.clubrank.logic.format.TournamentState;
import com.clubrank.logic.game.FifaGame;
import com.clubrank.model.Appearance;
import com.clubrank.model.FormatType;
import com.clubrank.model.Match;
import com.clubrank.model.MatchEntry;
import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideResult;
import com.clubrank.model.Tournament;

@ExtendWith(MockitoExtension.class)
class MatchServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-27T12:00:00Z");
    private static final Instant EARLIER = Instant.parse("2026-12-01T12:00:00Z");

    @Mock
    private MatchRepository matches;

    @Mock
    private ParticipantRepository participants;

    @Mock
    private TrackRepository tracks;

    @Mock
    private TournamentService tournaments;

    @Mock
    private ResultListener ratings;

    @Mock
    private ResultListener progress;

    private MatchService service;

    private final Player ana = new Player(1, "Ana", null, null);
    private final Player boris = new Player(2, "Boris", null, null);

    private final Match unplayed = match(null,
            new MatchEntry(ana, null, null, List.of()),
            new MatchEntry(boris, null, null, List.of()));
    private final Match played = match(EARLIER,
            new MatchEntry(ana, 2, null, List.of()),
            new MatchEntry(boris, 0, null, List.of()));

    // Built by hand, to choose exactly which listeners are in the list.
    @BeforeEach
    void createTheService() {
        RuleBook rules = new RuleBook(List.of(new FifaGame()), List.of(new KnockoutFormat()), List.of(), List.of());
        service = new MatchService(matches, tournaments, participants, tracks, rules, List.of(ratings, progress),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void noListenerHearsAboutAFriendly() {
        when(participants.findByIds(List.of(ana.id(), boris.id())))
                .thenReturn(java.util.Map.of(ana.id(), ana, boris.id(), boris));
        List<SideResult> sides = List.of(
                new SideResult(ana.id(), 1, null, List.of(new Appearance(ana.id(), null))),
                new SideResult(boris.id(), 0, null, List.of(new Appearance(boris.id(), null))));

        Match friendly = service.logFriendly(Mode.FIFA_1V1, null, sides);
        when(matches.findById(friendly.id())).thenReturn(Optional.of(friendly));
        service.correctResult(friendly.id(), sides);

        verifyNoInteractions(ratings, progress, tournaments);
    }

    @Test
    void recordingSavesAndTellsEveryListenerOnce() {
        find(unplayed);

        Match saved = service.recordResult(5, List.of(side(ana, 2), side(boris, 1)));

        assertEquals(NOW, saved.playedAt());
        verify(matches).saveResult(saved);
        verify(ratings).onResultRecorded(saved);
        verify(progress).onResultRecorded(saved);
    }

    @Test
    void correctingKeepsTheOriginalTimeAndTellsEveryListenerOnce() {
        find(played);
        when(tournaments.state(1)).thenReturn(state(played));

        Match saved = service.correctResult(5, List.of(side(ana, 0), side(boris, 3)));

        assertEquals(EARLIER, saved.playedAt());
        verify(matches).saveResult(saved);
        verify(ratings).onResultCorrected(saved);
        verify(progress).onResultCorrected(saved);
    }

    @Test
    void nobodyIsToldWhenTheResultBreaksARule() {
        find(unplayed);

        // A knockout needs a winner, so a draw without penalties is refused.
        assertThrows(InvalidInputException.class,
                () -> service.recordResult(5, List.of(side(ana, 1), side(boris, 1))));

        verify(matches, never()).saveResult(any());
        verifyNoInteractions(ratings, progress);
    }

    @Test
    void someoneWhoIsNotInTheMatchIsRefused() {
        find(unplayed);
        Player cora = new Player(3, "Cora", null, null);

        assertThrows(InvalidInputException.class,
                () -> service.recordResult(5, List.of(side(ana, 2), side(cora, 1))));
        verify(matches, never()).saveResult(any());
        verifyNoInteractions(ratings, progress);
    }

    @Test
    void aSecondResultIsRefused() {
        when(matches.findById(5)).thenReturn(Optional.of(played));

        assertThrows(ConflictException.class,
                () -> service.recordResult(5, List.of(side(ana, 2), side(boris, 1))));
        verify(matches, never()).saveResult(any());
        verifyNoInteractions(ratings, progress);
    }

    @Test
    void aMatchWithoutAResultCannotBeCorrected() {
        when(matches.findById(5)).thenReturn(Optional.of(unplayed));

        assertThrows(ConflictException.class,
                () -> service.correctResult(5, List.of(side(ana, 2), side(boris, 1))));
        verify(matches, never()).saveResult(any());
        verifyNoInteractions(ratings, progress);
    }

    @Test
    void anUnknownMatchIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.recordResult(9, List.of()));
    }

    private void find(Match match) {
        when(matches.findById(5)).thenReturn(Optional.of(match));
        when(tournaments.state(1)).thenReturn(state(match));
    }

    private TournamentState state(Match match) {
        Tournament cup = new Tournament(1, "Cup", Mode.FIFA_1V1, FormatType.KNOCKOUT,
                SeedingType.CLUB_RATING, null, EARLIER);
        return new TournamentState(cup, new FifaGame(), List.of(ana, boris), List.of(match));
    }

    private static Match match(Instant playedAt, MatchEntry... entries) {
        return new Match(5, 1L, Mode.FIFA_1V1, 1, 0, null, playedAt, List.of(entries));
    }

    private static SideResult side(Player player, int score) {
        return new SideResult(player.id(), score, null, List.of(new Appearance(player.id(), null)));
    }
}
