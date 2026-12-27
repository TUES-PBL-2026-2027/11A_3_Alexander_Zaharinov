package com.clubrank.logic.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clubrank.data.TrackRepository;
import com.clubrank.logic.errors.ConflictException;
import com.clubrank.model.Track;

@Service
@Transactional
public class TrackService {

    private static final int MAX_NAME = 100;

    private final TrackRepository tracks;

    public TrackService(TrackRepository tracks) {
        this.tracks = tracks;
    }

    public Track create(String name) {
        String clean = Names.clean(name, MAX_NAME);
        if (tracks.findByName(clean).isPresent()) {
            throw new ConflictException("The track " + clean + " already exists");
        }
        return tracks.create(clean);
    }

    public List<Track> list() {
        return tracks.findAll();
    }
}
