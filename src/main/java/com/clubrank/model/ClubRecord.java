package com.clubrank.model;

/**
 * A best value and who reached it. A game also uses it for what was reached in one match, which may or
 * may not beat the record that stands.
 *
 * @param trackId only for lap records, otherwise null
 */
public record ClubRecord(RecordType type, Mode mode, Long trackId, long participantId, long matchId,
        double value) {
}
