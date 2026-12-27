package com.clubrank.logic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.model.Player;

@ExtendWith(MockitoExtension.class)
class PlayerServiceTest {

    @Mock
    private PlayerRepository players;

    @InjectMocks
    private PlayerService service;

    private final Player ana = new Player(1, "Ana", 80, null);

    @Test
    void createTrimsTheNickname() {
        when(players.create("Ana", 80, null)).thenReturn(ana);

        assertEquals(ana, service.create("  Ana  ", 80, null));
    }

    @Test
    void ratingsAreOptionalAndMayBeZero() {
        service.create("Ana", null, null);
        service.create("Boris", 0, 0);

        verify(players).create("Ana", null, null);
        verify(players).create("Boris", 0, 0);
    }

    @Test
    void nicknameIsRequired() {
        assertThrows(InvalidInputException.class, () -> service.create(null, null, null));
        assertThrows(InvalidInputException.class, () -> service.create("   ", null, null));

        verify(players, never()).create(any(), any(), any());
    }

    @Test
    void nicknameCanBeFiftyCharactersButNotMore() {
        service.create("a".repeat(50), null, null);

        assertThrows(InvalidInputException.class, () -> service.create("a".repeat(51), null, null));
        verify(players).create("a".repeat(50), null, null);
    }

    @Test
    void ratingsCannotBeNegative() {
        assertThrows(InvalidInputException.class, () -> service.create("Ana", -1, null));
        assertThrows(InvalidInputException.class, () -> service.create("Ana", null, -1));

        verify(players, never()).create(any(), any(), any());
    }

    @Test
    void nicknameMustBeUnique() {
        when(players.findByNickname("Ana")).thenReturn(Optional.of(ana));

        assertThrows(ConflictException.class, () -> service.create(" Ana ", null, null));
        verify(players, never()).create(any(), any(), any());
    }

    @Test
    void updateMayKeepTheSameNickname() {
        when(players.findById(1)).thenReturn(Optional.of(ana));
        when(players.findByNickname("Ana")).thenReturn(Optional.of(ana));

        Player updated = service.update(1, "Ana", 90, 70);

        assertEquals(new Player(1, "Ana", 90, 70), updated);
        verify(players).update(updated);
    }

    @Test
    void updateCannotTakeAnotherPlayersNickname() {
        when(players.findById(1)).thenReturn(Optional.of(ana));
        when(players.findByNickname("Boris")).thenReturn(Optional.of(new Player(2, "Boris", null, null)));

        assertThrows(ConflictException.class, () -> service.update(1, "Boris", null, null));
        verify(players, never()).update(any());
    }

    @Test
    void updateChecksTheSameRulesAsCreate() {
        when(players.findById(1)).thenReturn(Optional.of(ana));

        assertThrows(InvalidInputException.class, () -> service.update(1, " ", null, null));
        assertThrows(InvalidInputException.class, () -> service.update(1, "Ana", -5, null));
        verify(players, never()).update(any());
    }

    @Test
    void unknownPlayerIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.get(9));
        assertThrows(NotFoundException.class, () -> service.update(9, "Ana", null, null));
    }

    @Test
    void getAndListReturnWhatIsSaved() {
        when(players.findById(1)).thenReturn(Optional.of(ana));
        when(players.findAll()).thenReturn(List.of(ana));

        assertEquals(ana, service.get(1));
        assertEquals(List.of(ana), service.list());
    }
}
