package com.example.plimap.domain.member.service.command.impl;

import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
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
import com.example.plimap.domain.member.service.command.MemberWithdrawalCommandService;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.pin.service.command.PinCommandService;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.report.service.command.ReportCommandService;
import com.example.plimap.domain.track.service.command.PlaceTrackCommandService;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class MemberWithdrawalCommandServiceImpl implements MemberWithdrawalCommandService {

    private final MemberRepository memberRepository;
    private final WithdrawnBanCommandService withdrawnBanCommandService;
    private final SocialAccountCommandService socialAccountCommandService;
    private final NotificationCommandService notificationCommandService;
    private final ReportCommandService reportCommandService;
    private final PinQueryService pinQueryService;
    private final PinCommandService pinCommandService;
    private final PlaceTrackCommandService placeTrackCommandService;
    private final ApplicationEventPublisher eventPublisher;
    private final MemberWithdrawalRecordRepository memberWithdrawalRecordRepository;

    @Override
    public void withdrawVoluntarily(Long memberId, String reauthCode) {
        // 정지 중(SUSPENDED)에는 탈퇴할 수 없다(정책 1-6). 회원 행을 잠가 탈퇴 도중 같은 회원의 쓰기(핀 등록 등)가
        // 끼어들어 회원 삭제가 FK에 걸리지 않게 한다.
        Member member = memberRepository.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .filter(found -> found.getStatus() == MemberStatus.ACTIVE)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        withdrawnBanCommandService.banMember(memberId, WithdrawnBanReason.VOLUNTARY);
        recordWithdrawal(member, WithdrawnBanReason.VOLUNTARY);
        // Apple·Google 연결을 끊지 못하면 재로그인 요청 예외로 탈퇴 전체가 롤백된다.
        socialAccountCommandService.unlink(memberId, reauthCode);
        hardDelete(member);
    }

    @Override
    public void withdrawByPenalty(Long memberId) {
        Member member = memberRepository.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        withdrawnBanCommandService.banMember(memberId, WithdrawnBanReason.PENALTY);
        recordWithdrawal(member, WithdrawnBanReason.PENALTY);
        // 회원이 앱에 없어도 처리해야 하므로, 연결 끊기에 실패해도 자동 탈퇴는 진행한다.
        socialAccountCommandService.unlinkQuietly(memberId);
        hardDelete(member);
    }

    @Override
    public void purgeLegacyWithdrawn(Long memberId) {
        Member member = memberRepository.findLegacyWithdrawnByIdForUpdate(memberId).orElse(null);
        if (member == null) {
            return;
        }
        // 소셜 계정이 남은 건 이전 자동 탈퇴자뿐이다(이전 자발적 탈퇴는 재가입 제한을 남기고 소셜 계정을 지웠다).
        // 만료일은 원래 탈퇴일 + 14일이고, 14일이 지난 회원은 기록을 남기지 않는다.
        // 이전 탈퇴는 항상 deleted_at을 채웠지만, 비어 있으면 지금을 탈퇴 시각으로 본다(정리가 매 기동 실패하지 않도록).
        Instant withdrawnAt = member.getDeletedAt() != null ? member.getDeletedAt() : Instant.now();
        withdrawnBanCommandService.banMember(memberId, WithdrawnBanReason.PENALTY, withdrawnAt);
        socialAccountCommandService.unlinkQuietly(memberId);
        hardDelete(member);
    }

    // 대시보드 탈퇴 통계(ADM-01). 내부 계정·관리자는 통계에서 빼므로(정책 1) 남기지 않는다.
    // 이전 정책 탈퇴자 정리(purgeLegacyWithdrawn)는 이미 지난 탈퇴라 남기지 않는다.
    private void recordWithdrawal(Member member, WithdrawnBanReason reason) {
        if (!member.isInternal() && member.getRole() != MemberRole.ADMIN) {
            memberWithdrawalRecordRepository.save(MemberWithdrawalRecord.create(reason, Instant.now()));
        }
    }

    // FK에 맞춘 순서로 지운다. 재가입 제한 기록은 소셜 계정이 지워지기 전에 이미 남겼다.
    private void hardDelete(Member member) {
        Long memberId = member.getId();
        String profileImageObjectKey = member.getProfileImageObjectKey();

        // 알림·신고는 member를 ON DELETE RESTRICT로 참조한다. 내가 한 신고는 처리 전 신고만 대상 누적에서 뺀다(정책 1-5).
        reportCommandService.deleteReportsByReporter(memberId);
        reportCommandService.deleteReportsAgainstMember(memberId);

        // 내가 누른 좋아요는 FK CASCADE로도 지워지지만, 그 전에 대상의 좋아요 수를 보정해야 한다.
        pinQueryService.findPinIdsLikedByMember(memberId).stream().sorted().forEach(pinCommandService::decreaseLikeCount);
        pinCommandService.hardDeleteLikesByMember(memberId);
        placeTrackCommandService.hardDeleteLikesByMember(memberId);

        // 알림 묶음 갱신은 좋아요 수를 보정할 핀 행을 확보한 뒤 실행한다.
        notificationCommandService.deleteByMemberId(memberId);

        // 핀(RESTRICT): 핀의 신고·알림 정리와 남은 핀이 0건인 곡 정리까지 함께 한다(정책 2-5).
        pinCommandService.hardDeleteAllByMember(memberId);

        // 팔로우·차단·소셜 계정·약관 동의·북마크·검색 기록·장르·오늘의 노래는 CASCADE, 문의는 SET NULL.
        memberRepository.hardDeleteById(memberId);

        // 프로필 이미지 파일은 커밋 후에 지운다(MemberEventListener). 롤백되면 DB가 가리키는 파일이 남아야 한다.
        eventPublisher.publishEvent(new MemberWithdrawnEvent(memberId, profileImageObjectKey));
    }
}
