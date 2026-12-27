package com.clubrank.logic;

import java.util.List;

import org.springframework.stereotype.Component;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.format.TournamentFormat;
import com.clubrank.logic.game.Game;
import com.clubrank.logic.seeding.SeedingStrategy;
import com.clubrank.logic.sides.SideFormingStrategy;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;
import com.clubrank.model.SeedingType;
import com.clubrank.model.SideFormingType;

/**
 * Finds the right game, format, seeding or side forming. Spring fills the lists with every class that implements the
 * interface and is marked @Component, so adding a new one changes nothing here.
 */
@Component
public class RuleBook {

    private final List<Game> games;
    private final List<TournamentFormat> formats;

    private final List<SeedingStrategy> seedings;

    private final List<SideFormingStrategy> sideForming;

    public RuleBook(List<Game> games, List<TournamentFormat> formats, List<SeedingStrategy> seedings,
            List<SideFormingStrategy> sideForming) {
        this.games = games;
        this.formats = formats;
        this.seedings = seedings;
        this.sideForming = sideForming;
    }

    public SideFormingStrategy sideForming(SideFormingType type) {
        return sideForming.stream()
                .filter(strategy -> strategy.type() == type)
                .findFirst()
                .orElseThrow(() -> new InvalidInputException(type + " is not supported yet"));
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
