package com.example.plimap.domain.todaysong.service.query.impl;

import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.Slot;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.SlotSource;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.enums.MoodEmoji;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import com.example.plimap.domain.todaysong.exception.TodaySongErrorCode;
import com.example.plimap.domain.todaysong.exception.TodaySongException;
import com.example.plimap.domain.todaysong.repository.TodaySongRepository;
import com.example.plimap.domain.todaysong.repository.query.TodaySongQueryRepository;
import com.example.plimap.domain.todaysong.service.query.TodaySongQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TodaySongQueryServiceImpl implements TodaySongQueryService {

    private static final int SLOT_LIMIT = 9;
    private static final int RECENT_MOOD_LIMIT = 4;

    private final TodaySongRepository todaySongRepository;
    private final TodaySongQueryRepository slotQueryRepository;
    private final ProfileImageStorage profileImageStorage;
    private final Clock clock;

    @Override
    public TodaySongResponse.EmojiList getMoodEmojis(Long memberId) {
        List<TodaySongResponse.EmojiItem> emojis = Arrays.stream(MoodEmoji.values())
                .map(TodaySongResponse.EmojiItem::from)
                .toList();
        List<String> recentEmojiIds = todaySongRepository
                .findRecentMoodEmojis(memberId, TodaySongStatus.DELETED, PageRequest.of(0, RECENT_MOOD_LIMIT))
                .stream()
                .map(MoodEmoji::getEmojiId)
                .toList();
        return new TodaySongResponse.EmojiList(emojis, recentEmojiIds);
    }

    // 추천 조회가 실패한 트랜잭션에 최신순 조회가 묶이지 않도록 한다.
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public TodaySongResponse.HomeSlots getHomeSlots(Long memberId) {
        Instant now = clock.instant();
        TodaySongResponse.Created myTodaySong = todaySongRepository
                .findFirstByMember_IdAndStatusAndExpiresAtAfterOrderByCreatedAtDescIdDesc(memberId, TodaySongStatus.ACTIVE, now)
                .map(TodaySongResponse.Created::from)
                .orElse(null);
        boolean canRegister = myTodaySong == null && !todaySongRepository
                .existsByMember_IdAndStatusAndArchivedAtGreaterThanEqual(
                        memberId, TodaySongStatus.ARCHIVED, TodaySong.registrationDayStart(now)
                );

        List<Slot> slots = new ArrayList<>(SLOT_LIMIT);
        appendSlots(slots, slotQueryRepository.findFollowingSlots(memberId, now, SLOT_LIMIT), SlotSource.FOLLOWING);
        if (slots.size() < SLOT_LIMIT) {
            List<TodaySong> recommendations = findRecommendations(memberId, now, slots);
            appendSlots(slots, recommendations, SlotSource.GENRE_RECOMMENDATION);
        }
        if (slots.size() < SLOT_LIMIT) {
            List<TodaySong> recent = slotQueryRepository.findRecentSlots(
                    memberId, now, selectedMemberIds(slots), SLOT_LIMIT - slots.size()
            );
            appendSlots(slots, recent, SlotSource.RECENT);
        }
        return new TodaySongResponse.HomeSlots(myTodaySong, canRegister, slots);
    }

    @Override
    public TodaySongResponse.Detail getTodaySong(Long todaySongId) {
        TodaySong song = todaySongRepository
                .findVisibleById(todaySongId, TodaySongStatus.ACTIVE, clock.instant(), MemberStatus.ACTIVE)
                .orElseThrow(() -> new TodaySongException(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        String profileImageUrl = profileImageStorage.getPublicUrlOrNull(song.getMember().getProfileImageObjectKey());
        return TodaySongResponse.Detail.from(song, profileImageUrl);
    }

    private List<TodaySong> findRecommendations(Long memberId, Instant now, List<Slot> slots) {
        try {
            return slotQueryRepository.findGenreRecommendedSlots(
                    memberId, now, selectedMemberIds(slots), SLOT_LIMIT - slots.size()
            );
        } catch (DataAccessException exception) {
            log.warn("오늘의 곡 장르 추천 조회에 실패해 최근 등록순으로 채웁니다.", exception);
            return List.of();
        }
    }

    private void appendSlots(List<Slot> slots, List<TodaySong> songs, SlotSource source) {
        for (TodaySong song : songs) {
            String profileImageUrl = profileImageStorage.getPublicUrlOrNull(song.getMember().getProfileImageObjectKey());
            slots.add(Slot.from(song, profileImageUrl, source));
        }
    }

    private List<Long> selectedMemberIds(List<Slot> slots) {
        return slots.stream().map(slot -> slot.author().memberId()).toList();
    }
}
