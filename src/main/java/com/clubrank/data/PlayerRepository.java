package com.clubrank.data;

import java.util.List;
import java.util.Optional;

import com.clubrank.model.Player;

public interface PlayerRepository {

    Player create(String nickname, Integer fifaRating, Integer f1Rating);

    void update(Player player);

    Optional<Player> findById(long id);

    Optional<Player> findByNickname(String nickname);

    List<Player> findAll();
}
