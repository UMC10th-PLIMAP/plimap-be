package com.example.plimap.domain.todaysong.service.command.impl;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;
import com.example.plimap.domain.todaysong.entity.MoodEmoji;
import com.example.plimap.domain.todaysong.entity.TodaySong;
import com.example.plimap.domain.todaysong.enums.ReactionEmoji;
import com.example.plimap.domain.todaysong.enums.TodaySongStatus;
import com.example.plimap.domain.todaysong.event.TodaySongDeletedEvent;
import com.example.plimap.domain.todaysong.event.TodaySongReactionChangedEvent;
import com.example.plimap.domain.todaysong.exception.TodaySongErrorCode;
import com.example.plimap.domain.todaysong.exception.TodaySongException;
import com.example.plimap.domain.todaysong.repository.MoodEmojiRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongReactionRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongRepository;
import com.example.plimap.domain.todaysong.repository.TodaySongViewRepository;
import com.example.plimap.domain.todaysong.repository.query.TodaySongQueryRepository;
import com.example.plimap.domain.todaysong.service.command.TodaySongCommandService;
import com.example.plimap.domain.track.dto.request.TrackCommand;
import com.example.plimap.domain.track.entity.Track;
import com.example.plimap.domain.track.service.command.TrackCommandService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class TodaySongCommandServiceImpl implements TodaySongCommandService {

    private static final long CLIP_DURATION_MS = 30_000L;

    private final TodaySongRepository todaySongRepository;
    private final MemberCommandService memberCommandService;
    private final TrackCommandService trackCommandService;
    private final Clock clock;
    private final TodaySongQueryRepository songQueryRepository;
    private final TodaySongReactionRepository reactionRepository;
    private final MoodEmojiRepository moodEmojiRepository;
    private final TodaySongViewRepository viewRepository;
    private final MemberInteractionLock memberInteractionLock;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    public TodaySongResponse.Created createTodaySong(Long memberId, TodaySongRequest.Create request) {
        MoodEmoji mood = moodEmojiRepository.findByIdAndActiveTrue(request.emojiId().toUpperCase(Locale.ROOT))
                .filter(emoji -> emoji.getEmojiId().equals(request.emojiId()))
                .orElseThrow(() -> new TodaySongException(TodaySongErrorCode.TODAY_SONG_INVALID_MOOD));
        Member member = memberCommandService.getActiveMemberForUpdate(memberId);
        Instant now = clock.instant();
        Instant dayStart = TodaySong.registrationDayStart(now);
        if (todaySongRepository.existsByMember_IdAndStatusAndExpiresAtAfter(memberId, TodaySongStatus.ACTIVE, now)
                || todaySongRepository.existsByMember_IdAndStatusAndArchivedAtGreaterThanEqual(
                        memberId, TodaySongStatus.ARCHIVED, dayStart
                )) {
            throw new TodaySongException(TodaySongErrorCode.TODAY_SONG_REGISTRATION_CONFLICT);
        }

        Track track = trackCommandService.getOrCreateTrack(new TrackCommand.Create(request.itunesTrackId()));
        Integer duration = track.getDurationMs();
        if (duration == null || request.clipStartMs() + CLIP_DURATION_MS > duration) {
            throw new TodaySongException(TodaySongErrorCode.TODAY_SONG_INVALID_CLIP);
        }
        TodaySong song = TodaySong.create(
                member, track, request.itunesTrackId(), request.clipStartMs(), mood,
                request.selectedVia(), request.searchKeyword()
        );
        return TodaySongResponse.Created.from(todaySongRepository.save(song));
    }

    @Override
    public TodaySongResponse.MyReaction react(Long memberId, Long todaySongId, TodaySongRequest.Reaction request) {
        ReactionEmoji emoji = ReactionEmoji.findByEmojiId(request.emojiId())
                .orElseThrow(() -> new TodaySongException(TodaySongErrorCode.TODAY_SONG_INVALID_REACTION_EMOJI));
        Long ownerId = todaySongRepository.findOwnerId(todaySongId)
                .orElseThrow(() -> new TodaySongException(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        // 차단·수신 설정·삭제와 동일한 순서로 회원을 잠근 뒤 반응 가능 여부를 검사한다.
        memberInteractionLock.lock(List.of(memberId, ownerId));
        TodaySong song = songQueryRepository.findReactionTargetForShare(todaySongId, memberId)
                .orElseThrow(() -> new TodaySongException(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        Instant now = clock.instant();
        if (!song.getExpiresAt().isAfter(now)) {
            throw new TodaySongException(TodaySongErrorCode.TODAY_SONG_EXPIRED);
        }
        if (memberId.equals(ownerId)) {
            throw new TodaySongException(TodaySongErrorCode.TODAY_SONG_SELF_REACTION_FORBIDDEN);
        }
        boolean inserted = reactionRepository.insertReaction(todaySongId, memberId, emoji.name(), now) == 1;
        if (inserted || reactionRepository.replaceReaction(todaySongId, memberId, emoji.name(), now) == 1) {
            eventPublisher.publishEvent(new TodaySongReactionChangedEvent(todaySongId, ownerId, memberId, inserted));
        }
        return new TodaySongResponse.MyReaction(emoji.getEmojiId());
    }

    @Override
    public void recordView(Long viewerId, Long todaySongId) {
        var target = songQueryRepository.findViewTargetForShare(todaySongId, viewerId);
        Instant viewedAt = clock.instant();
        if (target.isPresent() && target.get().isActiveAt(viewedAt)) {
            viewRepository.upsertLatestView(todaySongId, viewerId, viewedAt);
        }
    }

    @Override
    public void archiveTodaySong(Long memberId, Long todaySongId) {
        memberCommandService.getActiveMemberForUpdate(memberId);
        Instant now = clock.instant();
        getOwnedActiveSong(memberId, todaySongId, now).archive(now);
    }

    @Override
    public void deleteTodaySong(Long memberId, Long todaySongId) {
        memberCommandService.getActiveMemberForUpdate(memberId);
        Instant now = clock.instant();
        getOwnedActiveSong(memberId, todaySongId, now).delete(now);
        eventPublisher.publishEvent(new TodaySongDeletedEvent(todaySongId));
    }

    private TodaySong getOwnedActiveSong(Long memberId, Long todaySongId, Instant now) {
        TodaySong song = todaySongRepository.findById(todaySongId)
                .filter(found -> found.isActiveAt(now))
                .orElseThrow(() -> new TodaySongException(TodaySongErrorCode.TODAY_SONG_NOT_FOUND));
        if (!memberId.equals(song.getMember().getId())) {
            throw new TodaySongException(TodaySongErrorCode.TODAY_SONG_FORBIDDEN);
        }
        return song;
    }
}
