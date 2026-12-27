package com.clubrank.data;

import java.util.List;
import java.util.Optional;

import com.clubrank.model.Track;

public interface TrackRepository {

    Track create(String name);

    Optional<Track> findByName(String name);

    List<Track> findAll();
}
