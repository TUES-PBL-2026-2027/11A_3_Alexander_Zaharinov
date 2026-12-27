package com.clubrank.logic.sides;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.clubrank.model.Mode;
import com.clubrank.model.Player;
import com.clubrank.model.SideFormingType;

/** Friends sign up together: neighbours in the sign-up list are one side. */
@Component
public class FixedLineups implements SideFormingStrategy {

    @Override
    public SideFormingType type() {
        return SideFormingType.FIXED_LINEUPS;
    }

    @Override
    public List<List<Player>> formSides(Mode mode, List<Player> players) {
        List<List<Player>> sides = new ArrayList<>();
        for (int from = 0; from < players.size(); from += mode.sideSize()) {
            sides.add(players.subList(from, from + mode.sideSize()));
        }
        return sides;
    }
}
