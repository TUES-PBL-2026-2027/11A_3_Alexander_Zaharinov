package com.clubrank.model;

/** How one match moved one rating. The fields are the columns of the rating_change table. */
public record RatingChange(long matchId, long participantId, double ratingBefore, double ratingAfter) {
}
