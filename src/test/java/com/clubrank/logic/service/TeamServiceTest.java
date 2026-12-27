package com.clubrank.logic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.clubrank.data.PlayerRepository;
import com.clubrank.data.TeamRepository;
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.model.GameType;
import com.clubrank.model.Player;
import com.clubrank.model.Team;

@ExtendWith(MockitoExtension.class)
class TeamServiceTest {

    @Mock
    private TeamRepository teams;

    @Mock
    private PlayerRepository players;

    @InjectMocks
    private TeamService service;

    private final Player ana = new Player(1, "Ana", null, null);
    private final Team wolves = new Team(10, GameType.CS2, "Wolves", List.of());
    private final Team wolvesWithAna = new Team(10, GameType.CS2, "Wolves", List.of(ana));

    @Test
    void createsAnEmptyTeamWithATrimmedName() {
        when(teams.create(GameType.CS2, "Wolves")).thenReturn(wolves);

        assertEquals(wolves, service.create(GameType.CS2, " Wolves "));
    }

    @Test
    void fifaHasNoTeams() {
        assertThrows(InvalidInputException.class, () -> service.create(GameType.FIFA, "Wolves"));
        assertThrows(InvalidInputException.class, () -> service.create(null, "Wolves"));

        verify(teams, never()).create(any(), any());
    }

    @Test
    void nameIsRequiredAndAtMostFiftyCharacters() {
        assertThrows(InvalidInputException.class, () -> service.create(GameType.CS2, null));
        assertThrows(InvalidInputException.class, () -> service.create(GameType.CS2, "  "));
        assertThrows(InvalidInputException.class, () -> service.create(GameType.CS2, "a".repeat(51)));

        verify(teams, never()).create(any(), any());
    }

    @Test
    void nameMustBeUniqueInTheGame() {
        when(teams.findByName(GameType.CS2, "Wolves")).thenReturn(Optional.of(wolves));

        assertThrows(ConflictException.class, () -> service.create(GameType.CS2, "Wolves"));
        verify(teams, never()).create(any(), any());
    }

    @Test
    void anotherGameMayUseTheSameName() {
        service.create(GameType.F1, "Wolves");

        verify(teams).findByName(GameType.F1, "Wolves");
        verify(teams).create(GameType.F1, "Wolves");
    }

    @Test
    void renameSavesTheTrimmedName() {
        when(teams.findById(10)).thenReturn(Optional.of(wolves));

        service.rename(10, " Bears ");

        verify(teams).rename(10, "Bears");
    }

    @Test
    void renameMayKeepTheSameName() {
        when(teams.findById(10)).thenReturn(Optional.of(wolves));
        when(teams.findByName(GameType.CS2, "Wolves")).thenReturn(Optional.of(wolves));

        service.rename(10, "Wolves");

        verify(teams).rename(10, "Wolves");
    }

    @Test
    void renameChecksTheSameRulesAsCreate() {
        when(teams.findById(10)).thenReturn(Optional.of(wolves));
        when(teams.findByName(GameType.CS2, "Bears"))
                .thenReturn(Optional.of(new Team(11, GameType.CS2, "Bears", List.of())));

        assertThrows(ConflictException.class, () -> service.rename(10, "Bears"));
        assertThrows(InvalidInputException.class, () -> service.rename(10, " "));
        verify(teams, never()).rename(anyLong(), any());
    }

    @Test
    void addsAPlayer() {
        when(teams.findById(10)).thenReturn(Optional.of(wolves), Optional.of(wolvesWithAna));
        when(players.findById(1)).thenReturn(Optional.of(ana));

        assertEquals(wolvesWithAna, service.addPlayer(10, 1));
        verify(teams).addPlayer(10, 1);
    }

    @Test
    void aPlayerHasOneTeamPerGame() {
        when(teams.findById(10)).thenReturn(Optional.of(wolves));
        when(players.findById(1)).thenReturn(Optional.of(ana));
        when(teams.findByPlayer(1, GameType.CS2))
                .thenReturn(Optional.of(new Team(11, GameType.CS2, "Bears", List.of(ana))));

        assertThrows(ConflictException.class, () -> service.addPlayer(10, 1));
        verify(teams, never()).addPlayer(anyLong(), anyLong());
    }

    @Test
    void removesAPlayer() {
        when(teams.findById(10)).thenReturn(Optional.of(wolvesWithAna), Optional.of(wolves));

        assertEquals(wolves, service.removePlayer(10, 1));
        verify(teams).removePlayer(10, 1);
    }

    @Test
    void cannotRemoveAPlayerWhoIsNotInTheTeam() {
        when(teams.findById(10)).thenReturn(Optional.of(wolves));

        assertThrows(ConflictException.class, () -> service.removePlayer(10, 1));
        verify(teams, never()).removePlayer(anyLong(), anyLong());
    }

    @Test
    void unknownTeamOrPlayerIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.get(99));
        assertThrows(NotFoundException.class, () -> service.rename(99, "Bears"));
        assertThrows(NotFoundException.class, () -> service.addPlayer(99, 1));
        assertThrows(NotFoundException.class, () -> service.removePlayer(99, 1));

        when(teams.findById(10)).thenReturn(Optional.of(wolves));
        assertThrows(NotFoundException.class, () -> service.addPlayer(10, 99));
        verify(teams, never()).addPlayer(anyLong(), anyLong());
    }

    @Test
    void getAndListReturnWhatIsSaved() {
        when(teams.findById(10)).thenReturn(Optional.of(wolves));
        when(teams.findAll()).thenReturn(List.of(wolves));

        assertEquals(wolves, service.get(10));
        assertEquals(List.of(wolves), service.list());
    }
}
