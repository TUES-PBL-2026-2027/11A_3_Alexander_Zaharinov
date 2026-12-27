package com.clubrank.logic.game;

import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.function.ToIntFunction;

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

    /** A number added up over all matches. More is higher on a leaderboard. */
    static <S extends PlayerStats> StatType total(String name, Class<S> kind, ToIntFunction<S> value) {
        return new StatType(name, false, stats -> OptionalDouble.of(
                stats.stream().map(kind::cast).mapToInt(value).sum()));
    }

    /** The average over the matches where the value is known. */
    static <S extends PlayerStats> StatType average(String name, Class<S> kind, Function<S, Double> value) {
        return new StatType(name, false, stats -> {
            OptionalDouble average = stats.stream()
                    .map(kind::cast)
                    .map(value)
                    .filter(Objects::nonNull)
                    .mapToDouble(Double::doubleValue)
                    .average();
            return average.isPresent() ? OptionalDouble.of(round(average.getAsDouble())) : average;
        });
    }

    // Two decimals, so that two equal values do not differ in the last digit and get different ranks.
    static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
