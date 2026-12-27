package com.clubrank.logic;

import java.util.List;

import org.springframework.stereotype.Component;

import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.format.TournamentFormat;
import com.clubrank.logic.game.Game;
import com.clubrank.model.FormatType;
import com.clubrank.model.GameType;

/**
 * Finds the right game or format. Spring fills the lists with every class that implements the
 * interface and is marked @Component, so adding a new one changes nothing here.
 */
@Component
public class RuleBook {

    private final List<Game> games;
    private final List<TournamentFormat> formats;

    public RuleBook(List<Game> games, List<TournamentFormat> formats) {
        this.games = games;
        this.formats = formats;
    }

    public Game game(GameType type) {
        return games.stream()
                .filter(game -> game.type() == type)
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
