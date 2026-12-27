package com.clubrank.logic.seeding;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

import org.springframework.stereotype.Component;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.model.GameType;
import com.clubrank.model.Lineup;
import com.clubrank.model.Mode;
import com.clubrank.model.Participant;
import com.clubrank.model.Player;
import com.clubrank.model.SeedingType;

/** The highest rating from the video game itself gets seed 1. Only FIFA and F1 players have one. */
@Component
public class ByInGameRating implements SeedingStrategy {

    @Override
    public SeedingType type() {
        return SeedingType.IN_GAME_RATING;
    }

    @Override
    public List<Participant> seed(List<Participant> entries, Mode mode) {
        if (mode.game() == GameType.CS2) {
            throw new InvalidInputException("CS2 has no in-game rating to seed by");
        }
        // The rating is optional, so players without one go last instead of causing an error.
        return entries.stream()
                .sorted(Comparator.comparing((Participant entry) -> rating(entry, mode.game()),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    // A lineup counts as the average of those of its players who have a rating. Null when none has.
    private Double rating(Participant entry, GameType game) {
        List<Player> players = entry instanceof Lineup lineup ? lineup.players() : List.of((Player) entry);
        OptionalDouble average = players.stream()
                .map(player -> game == GameType.FIFA ? player.fifaRating() : player.f1Rating())
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .average();
        return average.isPresent() ? average.getAsDouble() : null;
    }
}
