package com.clubrank.logic.game;

import java.util.List;
import java.util.OptionalDouble;
import java.util.function.Function;

import com.clubrank.model.PlayerStats;

/**
 * One statistic of a game, such as goals. It is worked out from the stats of single matches every
 * time it is asked for, and never saved.
 *
 * @param formula gives nothing when there is nothing to work it out from
 */
public record StatType(String name, boolean lowerIsBetter, Function<List<PlayerStats>, OptionalDouble> formula) {

    public OptionalDouble of(List<PlayerStats> stats) {
        return stats.isEmpty() ? OptionalDouble.empty() : formula.apply(stats);
    }
}
