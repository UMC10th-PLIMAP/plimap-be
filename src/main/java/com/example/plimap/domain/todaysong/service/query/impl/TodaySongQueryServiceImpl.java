package com.example.plimap.domain.todaysong.service.query.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.todaysong.dto.ReactionCursor;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.Slot;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse.SlotSource;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.entity.TodaySongReaction;
import com.example.plimap.domain.todaysong.entity.TodaySongReactionId;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import com.example.plimap.domain.todaysong.exception.TodaySongErrorCode;
import com.example.plimap.domain.todaysong.exception.TodaySongException;
import com.example.plimap.domain.todaysong.repository.MoodEmojiRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongReactionRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongRepository;
import com.example.plimap.domain.todaysong.repository.query.TodaySongQueryRepository;
import com.example.plimap.domain.todaysong.repository.query.TodaySongReactionQueryRepository;
import com.example.plimap.domain.todaysong.service.query.TodaySongQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TodaySongQueryServiceImpl implements TodaySongQueryService {

    private static final int SLOT_LIMIT = 9;

    private final TodaySongRepository todaySongRepository;
    private final TodaySongQueryRepository slotQueryRepository;
    private final ProfileImageStorage profileImageStorage;
    private final Clock clock;
    private final TodaySongReactionRepository reactionRepository;
    private final TodaySongReactionQueryRepository reactionQueryRepository;
    private final MoodEmojiRepository moodEmojiRepository;
    private final ObjectMapper objectMapper;

    @Override
    public TodaySongResponse.EmojiList getMoodEmojis() {
        List<TodaySongResponse.EmojiItem> emojis = moodEmojiRepository.findAllByActiveTrueOrderBySortOrderAscIdAsc()
                .stream()
                .map(TodaySongResponse.EmojiItem::from)
                .toList();
        return new TodaySongResponse.EmojiList(catalogVersion(emojis), emojis);
    }

    private String catalogVersion(List<TodaySongResponse.EmojiItem> emojis) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(objectMapper.writeValueAsBytes(emojis));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("기분 이모지 목록 버전을 계산할 수 없습니다.", exception);
        }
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
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TodaySongResponse.Detail getTodaySong(Long memberId, Long todaySongId) {
        TodaySong song = getVisibleSong(memberId, todaySongId);
        String profileImageUrl = profileUrl(song.getMember());
        if (memberId.equals(song.getMember().getId())) {
            long count = reactionQueryRepository.countVisible(todaySongId, memberId);
            var recent = reactionQueryRepository.findRecent(todaySongId, memberId, 3).stream()
                    .map(TodaySongReaction::getMember)
                    .map(member -> new TodaySongResponse.RecentReactor(member.getId(), profileUrl(member)))
                    .toList();
            return TodaySongResponse.Detail.from(song, profileImageUrl,
                    new TodaySongResponse.ReactionSummary(count, recent), null);
        }

        String emojiId = reactionRepository.findById(new TodaySongReactionId(todaySongId, memberId))
                .map(reaction -> reaction.getEmoji().getEmojiId())
                .orElse(null);
        return TodaySongResponse.Detail.from(song, profileImageUrl, null, new TodaySongResponse.MyReaction(emojiId));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TodaySongResponse.ReactionList getReactions(Long memberId, Long todaySongId, String cursor, int pageSize) {
        TodaySong song = getVisibleSong(memberId, todaySongId);
        if (!memberId.equals(song.getMember().getId())) {
            throw new TodaySongException(TodaySongErrorCode.TODAY_SONG_REACTIONS_FORBIDDEN);
        }
        List<TodaySongReaction> rows = reactionQueryRepository.findVisible(
                todaySongId, memberId, ReactionCursor.decode(cursor), pageSize + 1
        );
        boolean hasNext = rows.size() > pageSize;
        String nextCursor = null;
        if (hasNext) {
            TodaySongReaction last = rows.get(pageSize - 1);
            nextCursor = new ReactionCursor(last.getCreatedAt(), last.getMember().getId()).encode();
        }

        var items = rows.stream().limit(pageSize).map(this::toReactionItem).toList();
        return new TodaySongResponse.ReactionList(reactionQueryRepository.countVisible(todaySongId, memberId),
                items, new TodaySongResponse.Pagination(nextCursor, hasNext, pageSize));
    }

    private TodaySong getVisibleSong(Long memberId, Long todaySongId) {
        return slotQueryRepository.findVisibleById(todaySongId, memberId, clock.instant())
                .orElseThrow(() -> new TodaySongException(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
    }

    private TodaySongResponse.ReactionItem toReactionItem(TodaySongReaction reaction) {
        Member member = reaction.getMember();
        return new TodaySongResponse.ReactionItem(member.getId(), member.getNickname(), profileUrl(member),
                reaction.getEmoji().getEmojiId(), reaction.getUpdatedAt());
    }

    private String profileUrl(Member member) {
        return profileImageStorage.getPublicUrlOrNull(member.getProfileImageObjectKey());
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
