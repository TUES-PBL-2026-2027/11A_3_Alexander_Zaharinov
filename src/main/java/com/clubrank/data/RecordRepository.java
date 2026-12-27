package com.clubrank.data;

import java.util.List;

import com.clubrank.model.ClubRecord;
import com.clubrank.model.Mode;

public interface RecordRepository {

    /** Removes the records of the mode and saves these instead. */
    void replaceAll(Mode mode, List<ClubRecord> records);

    List<ClubRecord> findByMode(Mode mode);
}
