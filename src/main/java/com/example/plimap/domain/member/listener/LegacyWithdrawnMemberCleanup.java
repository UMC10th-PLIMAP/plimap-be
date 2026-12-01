package com.example.plimap.domain.member.listener;

import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberWithdrawalCommandService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// 이전 정책(소프트 삭제)으로 탈퇴한 회원을 기동 시 하드 삭제한다(정책 2-7). 재가입 제한 기록에 서버 HMAC 키가 필요해
// SQL 마이그레이션 대신 앱에서 처리한다. 정리가 끝나면 대상이 없어 조회 한 번으로 끝난다.
// ponytail: 매 기동마다 조회한다. 운영 정리를 확인한 뒤 이 클래스를 지우면 된다.
@Slf4j
@Component
@RequiredArgsConstructor
public class LegacyWithdrawnMemberCleanup {

    private final MemberRepository memberRepository;
    private final MemberWithdrawalCommandService memberWithdrawalCommandService;

    @EventListener(ApplicationReadyEvent.class)
    public void purgeLegacyWithdrawnMembers() {
        List<Long> memberIds = memberRepository.findLegacyWithdrawnIds();
        if (memberIds.isEmpty()) {
            return;
        }
        int purged = 0;
        for (Long memberId : memberIds) {
            // 회원마다 별도 트랜잭션이다. 한 명이 실패해도 나머지는 정리하고, 실패한 회원은 다음 기동 때 다시 시도한다.
            try {
                memberWithdrawalCommandService.purgeLegacyWithdrawn(memberId);
                purged++;
            } catch (RuntimeException exception) {
                log.error("이전 정책 탈퇴 회원 정리 실패 memberId={}", memberId, exception);
            }
        }
        log.info("이전 정책 탈퇴 회원 정리: {}/{}명", purged, memberIds.size());
    }
}
