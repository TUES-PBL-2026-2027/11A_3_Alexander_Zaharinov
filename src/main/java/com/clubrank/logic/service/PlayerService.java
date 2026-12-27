package com.clubrank.logic.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clubrank.data.PlayerRepository;
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.logic.errors.InvalidInputException;
import com.clubrank.logic.errors.NotFoundException;
import com.clubrank.model.Player;

@Service
@Transactional
public class PlayerService {

    private static final int MAX_NICKNAME = 50;

    private final PlayerRepository players;

    public PlayerService(PlayerRepository players) {
        this.players = players;
    }

    public Player create(String nickname, Integer fifaRating, Integer f1Rating) {
        String clean = Names.clean(nickname, MAX_NICKNAME);
        checkRating(fifaRating);
        checkRating(f1Rating);
        if (players.findByNickname(clean).isPresent()) {
            throw taken(clean);
        }
        return players.create(clean, fifaRating, f1Rating);
    }

    public Player update(long id, String nickname, Integer fifaRating, Integer f1Rating) {
        get(id);
        String clean = Names.clean(nickname, MAX_NICKNAME);
        checkRating(fifaRating);
        checkRating(f1Rating);
        // Finding yourself under your own nickname is fine.
        if (players.findByNickname(clean).filter(other -> other.id() != id).isPresent()) {
            throw taken(clean);
        }
        Player changed = new Player(id, clean, fifaRating, f1Rating);
        players.update(changed);
        return changed;
    }

    public Player get(long id) {
        return players.findById(id)
                .orElseThrow(() -> new NotFoundException("There is no player with id " + id));
    }

    public List<Player> list() {
        return players.findAll();
    }

    private void checkRating(Integer rating) {
        if (rating != null && rating < 0) {
            throw new InvalidInputException("A rating cannot be negative");
        }
    }

    private ConflictException taken(String nickname) {
        return new ConflictException("The nickname " + nickname + " is taken");
    }
}
