package com.example.plimap.domain.member.listener;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberWithdrawalCommandService;
import java.util.List;
import org.junit.jupiter.api.Test;

class LegacyWithdrawnMemberCleanupTest {

    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final MemberWithdrawalCommandService memberWithdrawalCommandService = mock(MemberWithdrawalCommandService.class);
    private final LegacyWithdrawnMemberCleanup cleanup =
            new LegacyWithdrawnMemberCleanup(memberRepository, memberWithdrawalCommandService);

    @Test
    void 한_회원의_정리가_실패해도_나머지_회원을_정리한다() {
        // given
        given(memberRepository.findLegacyWithdrawnIds()).willReturn(List.of(1L, 2L));
        willThrow(new IllegalStateException("실패")).given(memberWithdrawalCommandService).purgeLegacyWithdrawn(1L);

        // when
        cleanup.purgeLegacyWithdrawnMembers();

        // then
        verify(memberWithdrawalCommandService).purgeLegacyWithdrawn(2L);
    }
}
