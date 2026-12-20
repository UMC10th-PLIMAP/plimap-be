package com.example.plimap.domain.member.service.command;

// 회원 탈퇴(자발적·벌점 자동)를 하드 삭제로 처리한다(정책 2-1, 2-2).
// 신고·핀·곡 등 여러 도메인을 정리하므로 MemberCommandService와 분리한다.
// (ReportCommandService가 MemberCommandService를 의존하므로 같은 빈에 두면 순환 의존이 된다)
public interface MemberWithdrawalCommandService {

    void withdrawVoluntarily(Long memberId, String reauthCode);

    void withdrawByPenalty(Long memberId);

    // 이전 정책(소프트 삭제)으로 탈퇴한 회원을 하드 삭제한다(정책 2-7). 이미 정리됐으면 아무것도 하지 않는다.
    void purgeLegacyWithdrawn(Long memberId);
}
