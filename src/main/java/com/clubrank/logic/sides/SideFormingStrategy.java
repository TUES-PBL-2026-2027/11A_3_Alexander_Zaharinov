package com.clubrank.logic.sides;

import java.util.List;

import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.SideFormingType;

/** Strategy: one way of putting players into sides. */
public interface SideFormingStrategy {

    SideFormingType type();

    /**
     * @param players in the order of signing up, a whole number of sides
     * @return the players of each side
     */
    List<List<Player>> formSides(Mode mode, List<Player> players);
}
