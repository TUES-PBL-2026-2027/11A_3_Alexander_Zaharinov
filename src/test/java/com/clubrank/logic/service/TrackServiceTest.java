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

import com.clubrank.data.TrackRepository;
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.Track;

@ExtendWith(MockitoExtension.class)
class TrackServiceTest {

    @Mock
    private TrackRepository tracks;

    @InjectMocks
    private TrackService service;

    private final Track monza = new Track(1, "Monza");

    @Test
    void createTrimsTheName() {
        when(tracks.create("Monza")).thenReturn(monza);

        assertEquals(monza, service.create(" Monza "));
    }

    @Test
    void nameIsRequiredAndAtMostAHundredCharacters() {
        assertThrows(InvalidInputException.class, () -> service.create(null));
        assertThrows(InvalidInputException.class, () -> service.create(" "));
        assertThrows(InvalidInputException.class, () -> service.create("a".repeat(101)));
        verify(tracks, never()).create(any());

        service.create("a".repeat(100));
        verify(tracks).create("a".repeat(100));
    }

    @Test
    void nameMustBeUnique() {
        when(tracks.findByName("Monza")).thenReturn(Optional.of(monza));

        assertThrows(ConflictException.class, () -> service.create("Monza"));
        verify(tracks, never()).create(any());
    }

    @Test
    void listReturnsWhatIsSaved() {
        when(tracks.findAll()).thenReturn(List.of(monza));

        assertEquals(List.of(monza), service.list());
    }
}
