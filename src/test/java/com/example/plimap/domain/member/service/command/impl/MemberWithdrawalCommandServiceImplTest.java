package com.example.plimap.domain.member.service.command.impl;

import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import com.example.plimap.domain.auth.exception.AuthErrorCode;
import com.example.plimap.domain.auth.exception.AuthException;
import com.example.plimap.domain.auth.service.command.SocialAccountCommandService;
import com.example.plimap.domain.auth.service.command.WithdrawnBanCommandService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.entity.MemberWithdrawalRecord;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.event.MemberWithdrawnEvent;
import com.example.plimap.domain.member.exception.MemberErrorCode;
import com.example.plimap.domain.member.exception.MemberException;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.repository.MemberWithdrawalRecordRepository;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.pin.service.command.PinCommandService;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.report.service.command.ReportCommandService;
import com.example.plimap.domain.track.service.command.PlaceTrackCommandService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberWithdrawalCommandServiceImplTest {

    private static final Long MEMBER_ID = 1L;

    @InjectMocks
    private MemberWithdrawalCommandServiceImpl withdrawalService;

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private WithdrawnBanCommandService withdrawnBanCommandService;
    @Mock
    private SocialAccountCommandService socialAccountCommandService;
    @Mock
    private NotificationCommandService notificationCommandService;
    @Mock
    private ReportCommandService reportCommandService;
    @Mock
    private PinQueryService pinQueryService;
    @Mock
    private PinCommandService pinCommandService;
    @Mock
    private PlaceTrackCommandService placeTrackCommandService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private MemberWithdrawalRecordRepository memberWithdrawalRecordRepository;

    @Test
    void 자발적_탈퇴는_재가입_제한을_남기고_RESTRICT_참조부터_지운_뒤_회원을_하드_삭제한다() {
        // given
        when(memberRepository.findByIdAndDeletedAtIsNullForUpdate(MEMBER_ID)).thenReturn(Optional.of(member("old-key")));
        when(pinQueryService.findPinIdsLikedByMember(MEMBER_ID)).thenReturn(List.of(99L));

        // when
        withdrawalService.withdrawVoluntarily(MEMBER_ID, "reauth");

        // then
        InOrder order = inOrder(withdrawnBanCommandService, socialAccountCommandService, notificationCommandService,
                reportCommandService, pinCommandService, placeTrackCommandService, memberRepository, eventPublisher);
        order.verify(withdrawnBanCommandService).banMember(MEMBER_ID, WithdrawnBanReason.VOLUNTARY);
        order.verify(socialAccountCommandService).unlink(MEMBER_ID, "reauth");
        order.verify(notificationCommandService).deleteByMemberId(MEMBER_ID);
        order.verify(reportCommandService).deleteReportsByReporter(MEMBER_ID);
        order.verify(reportCommandService).deleteReportsAgainstMember(MEMBER_ID);
        order.verify(pinCommandService).decreaseLikeCount(99L);
        order.verify(pinCommandService).hardDeleteLikesByMember(MEMBER_ID);
        order.verify(placeTrackCommandService).hardDeleteLikesByMember(MEMBER_ID);
        order.verify(pinCommandService).hardDeleteAllByMember(MEMBER_ID);
        order.verify(memberRepository).hardDeleteById(MEMBER_ID);
        order.verify(eventPublisher).publishEvent(new MemberWithdrawnEvent(MEMBER_ID, "old-key"));
        ArgumentCaptor<MemberWithdrawalRecord> record = ArgumentCaptor.forClass(MemberWithdrawalRecord.class);
        verify(memberWithdrawalRecordRepository).save(record.capture());
        assertThat(record.getValue().getReason()).isEqualTo(WithdrawnBanReason.VOLUNTARY);
    }

    @Test
    void 소셜_연결을_끊지_못하면_아무것도_지우지_않고_재로그인_예외를_던진다() {
        when(memberRepository.findByIdAndDeletedAtIsNullForUpdate(MEMBER_ID)).thenReturn(Optional.of(member(null)));
        doThrow(new AuthException(AuthErrorCode.APPLE_REAUTH_REQUIRED))
                .when(socialAccountCommandService).unlink(MEMBER_ID, null);

        assertThatThrownBy(() -> withdrawalService.withdrawVoluntarily(MEMBER_ID, null))
                .isInstanceOfSatisfying(AuthException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.APPLE_REAUTH_REQUIRED));

        verify(memberRepository, never()).hardDeleteById(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void 정지_중인_회원은_탈퇴할_수_없다() {
        Member suspended = member(null);
        ReflectionTestUtils.setField(suspended, "status", MemberStatus.SUSPENDED);
        when(memberRepository.findByIdAndDeletedAtIsNullForUpdate(MEMBER_ID)).thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> withdrawalService.withdrawVoluntarily(MEMBER_ID, null))
                .isInstanceOfSatisfying(MemberException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));

        verify(withdrawnBanCommandService, never()).banMember(any(), any());
    }

    @Test
    void 벌점_자동_탈퇴는_연결_끊기_실패를_무시하고_같은_하드_삭제를_한다() {
        when(memberRepository.findByIdAndDeletedAtIsNullForUpdate(MEMBER_ID)).thenReturn(Optional.of(member(null)));

        withdrawalService.withdrawByPenalty(MEMBER_ID);

        verify(withdrawnBanCommandService).banMember(MEMBER_ID, WithdrawnBanReason.PENALTY);
        verify(socialAccountCommandService).unlinkQuietly(MEMBER_ID);
        verify(socialAccountCommandService, never()).unlink(any(), any());
        verify(pinCommandService).hardDeleteAllByMember(MEMBER_ID);
        verify(memberRepository).hardDeleteById(MEMBER_ID);
        verify(eventPublisher).publishEvent(new MemberWithdrawnEvent(MEMBER_ID, null));
        ArgumentCaptor<MemberWithdrawalRecord> record = ArgumentCaptor.forClass(MemberWithdrawalRecord.class);
        verify(memberWithdrawalRecordRepository).save(record.capture());
        assertThat(record.getValue().getReason()).isEqualTo(WithdrawnBanReason.PENALTY);
    }

    @Test
    void 관리자의_탈퇴는_탈퇴_통계에_남기지_않는다() {
        Member admin = member(null);
        ReflectionTestUtils.setField(admin, "role", MemberRole.ADMIN);
        when(memberRepository.findByIdAndDeletedAtIsNullForUpdate(MEMBER_ID)).thenReturn(Optional.of(admin));

        withdrawalService.withdrawByPenalty(MEMBER_ID);

        verify(memberRepository).hardDeleteById(MEMBER_ID);
        verifyNoInteractions(memberWithdrawalRecordRepository);
    }

    @Test
    void 내부_계정의_탈퇴는_탈퇴_통계에_남기지_않는다() {
        Member internal = member(null);
        ReflectionTestUtils.setField(internal, "internal", true);
        when(memberRepository.findByIdAndDeletedAtIsNullForUpdate(MEMBER_ID)).thenReturn(Optional.of(internal));

        withdrawalService.withdrawByPenalty(MEMBER_ID);

        verify(memberRepository).hardDeleteById(MEMBER_ID);
        verifyNoInteractions(memberWithdrawalRecordRepository);
    }

    private Member member(String profileImageObjectKey) {
        Member member = Member.builder().nickname("예림").profileImageObjectKey(profileImageObjectKey).build();
        ReflectionTestUtils.setField(member, "id", MEMBER_ID);
        return member;
    }
}
