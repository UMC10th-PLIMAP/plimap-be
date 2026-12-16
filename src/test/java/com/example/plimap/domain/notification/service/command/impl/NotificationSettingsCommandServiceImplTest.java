package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest;
import com.example.plimap.domain.notification.repository.NotificationSettingsRepository;
import com.example.plimap.domain.notification.repository.NotificationSettingsRepository.Settings;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationSettingsCommandServiceImplTest {
    private static final Long MEMBER_ID = 1L;
    private static final Instant LIKES_SINCE = Instant.parse("2026-12-01T01:00:00Z");
    private static final Instant FOLLOW_SINCE = Instant.parse("2026-12-02T02:00:00Z");
    private static final Instant DB_NOW = Instant.parse("2026-12-03T03:00:00Z");

    @Mock private NotificationSettingsRepository repository;
    @Mock private MemberInteractionLock memberInteractionLock;
    @Mock private MemberQueryService members;
    private NotificationSettingsCommandServiceImpl service;

    @BeforeEach
    void setup() {
        service = new NotificationSettingsCommandServiceImpl(repository, memberInteractionLock, members);
        when(repository.currentTime()).thenReturn(DB_NOW);
    }

    @Test
    void 좋아요만_변경하면_생략한_팔로우_설정과_기준시각을_유지한다() {
        // given
        when(repository.find(MEMBER_ID)).thenReturn(new Settings(true, false, LIKES_SINCE, FOLLOW_SINCE));

        // when
        var response = service.updateSettings(MEMBER_ID, new NotificationSettingsRequest(false, null, false));

        // then
        Settings expected = new Settings(false, false, LIKES_SINCE, FOLLOW_SINCE);
        assertThat(response.likeAndSaveEnabled()).isFalse();
        assertThat(response.followEnabled()).isFalse();
        verifySavedBeforeCancellation(expected);
    }

    @Test
    void 팔로우만_변경하면_생략한_좋아요_설정과_기준시각을_유지한다() {
        // given
        when(repository.find(MEMBER_ID)).thenReturn(new Settings(false, true, LIKES_SINCE, FOLLOW_SINCE));

        // when
        var response = service.updateSettings(MEMBER_ID, new NotificationSettingsRequest(null, false, false));

        // then
        Settings expected = new Settings(false, false, LIKES_SINCE, FOLLOW_SINCE);
        assertThat(response.likeAndSaveEnabled()).isFalse();
        assertThat(response.followEnabled()).isFalse();
        verifySavedBeforeCancellation(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "true,false,false", "true,false,true", "true,true,false", "true,true,true",
            "false,false,false", "false,false,true", "false,true,false", "false,true,true"
    })
    void OFF에서_ON으로_전환한_항목만_DB시각으로_기준을_갱신한다(
            boolean likesChannel, boolean before, boolean after) {
        // given
        Settings current = new Settings(likesChannel && before, !likesChannel && before, LIKES_SINCE, FOLLOW_SINCE);
        when(repository.find(MEMBER_ID)).thenReturn(current);
        NotificationSettingsRequest request = new NotificationSettingsRequest(
                likesChannel ? after : null, likesChannel ? null : after, false);

        // when
        var response = service.updateSettings(MEMBER_ID, request);

        // then
        Instant changedSince = !before && after ? DB_NOW : likesChannel ? LIKES_SINCE : FOLLOW_SINCE;
        Settings expected = new Settings(likesChannel ? after : current.likeAndSaveEnabled(),
                likesChannel ? current.followEnabled() : after,
                likesChannel ? changedSince : LIKES_SINCE, likesChannel ? FOLLOW_SINCE : changedSince);
        assertThat(response.likeAndSaveEnabled()).isEqualTo(expected.likeAndSaveEnabled());
        assertThat(response.followEnabled()).isEqualTo(expected.followEnabled());
        verify(memberInteractionLock).lock(List.of(MEMBER_ID));
        verify(members).getActiveMember(MEMBER_ID);
        verify(repository).currentTime();
        verifySavedBeforeCancellation(expected);
    }

    private void verifySavedBeforeCancellation(Settings expected) {
        var ordered = inOrder(repository);
        ordered.verify(repository).save(MEMBER_ID, expected);
        ordered.verify(repository).cancelDisabled(MEMBER_ID, expected);
    }
}
