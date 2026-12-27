package com.clubrank.logic;

import java.util.List;

import org.springframework.stereotype.Component;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.format.TournamentFormat;
import com.clubrank.logic.game.Game;
import com.clubrank.logic.seeding.SeedingStrategy;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.SeedingType;

/**
 * Finds the right game, format or seeding. Spring fills the lists with every class that implements the
 * interface and is marked @Component, so adding a new one changes nothing here.
 */
@Component
public class RuleBook {

    private final List<Game> games;
    private final List<TournamentFormat> formats;

    private final List<SeedingStrategy> seedings;

    public RuleBook(List<Game> games, List<TournamentFormat> formats, List<SeedingStrategy> seedings) {
        this.games = games;
        this.formats = formats;
        this.seedings = seedings;
    }

    public Game game(GameType type) {
        return games.stream()
                .filter(game -> game.type() == type)
                .findFirst()
                .orElseThrow(() -> new InvalidInputException(type + " is not supported yet"));
    }

    public SeedingStrategy seeding(SeedingType type) {
        return seedings.stream()
                .filter(seeding -> seeding.type() == type)
                .findFirst()
                .orElseThrow(() -> new InvalidInputException(type + " is not supported yet"));
    }

    public TournamentFormat format(FormatType type) {
        return formats.stream()
                .filter(format -> format.type() == type)
                .findFirst()
                .orElseThrow(() -> new InvalidInputException(type + " is not supported yet"));
    }
}
