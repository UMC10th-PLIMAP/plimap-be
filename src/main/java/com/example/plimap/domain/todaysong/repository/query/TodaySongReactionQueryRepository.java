package com.example.plimap.domain.todaysong.repository.query;

import com.example.plimap.domain.todaysong.dto.ReactionCursor;
import com.example.plimap.domain.todaysong.entity.TodaySongReaction;
import java.util.List;

public interface TodaySongReactionQueryRepository {

    long countVisible(Long todaySongId, Long ownerId);

    List<TodaySongReaction> findVisible(Long todaySongId, Long ownerId, ReactionCursor cursor, int limit);

    List<TodaySongReaction> findRecent(Long todaySongId, Long ownerId, int limit);
}
