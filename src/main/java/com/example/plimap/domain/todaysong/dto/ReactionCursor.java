package com.example.plimap.domain.todaysong.dto;

import com.example.plimap.domain.todaysong.exception.TodaySongErrorCode;
import com.example.plimap.domain.todaysong.exception.TodaySongException;
import java.time.Instant;
import java.time.format.DateTimeParseException;

public record ReactionCursor(Instant createdAt, long memberId) {

    private static final Instant UPPER_BOUND = Instant.parse("+10000-01-01T00:00:00Z");

    public static ReactionCursor decode(String cursor) {
        if (cursor == null) {
            return null;
        }
        int separator = cursor.indexOf('_');
        if (separator > 0 && cursor.length() <= 64) {
            try {
                Instant time = Instant.parse(cursor.substring(0, separator));
                long id = Long.parseLong(cursor.substring(separator + 1));
                if (id > 0 && !time.isBefore(Instant.EPOCH) && time.isBefore(UPPER_BOUND)) {
                    return new ReactionCursor(time, id);
                }
            } catch (DateTimeParseException | NumberFormatException e) {
                throw new TodaySongException(TodaySongErrorCode.TODAY_SONG_INVALID_CURSOR);
            }
        }
        throw new TodaySongException(TodaySongErrorCode.TODAY_SONG_INVALID_CURSOR);
    }

    public String encode() {
        return createdAt + "_" + memberId;
    }
}
