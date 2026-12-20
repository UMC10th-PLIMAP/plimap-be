package com.example.plimap.domain.auth.service.command.impl;

import com.example.plimap.domain.auth.entity.SocialAccount;
import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import com.example.plimap.domain.auth.repository.SocialAccountRepository;
import com.example.plimap.domain.auth.repository.WithdrawnBanRepository;
import com.example.plimap.domain.auth.service.command.WithdrawnBanCommandService;
import com.example.plimap.global.security.SocialSubjectHasher;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class WithdrawnBanCommandServiceImpl implements WithdrawnBanCommandService {

    // 모든 탈퇴(자발적·자동, 벌점 유무 무관)는 같은 기간이다(정책 2-4).
    public static final Duration BAN_DURATION = Duration.ofDays(14);

    private final SocialAccountRepository socialAccountRepository;
    private final WithdrawnBanRepository withdrawnBanRepository;
    private final SocialSubjectHasher socialSubjectHasher;

    @Override
    public void banMember(Long memberId, WithdrawnBanReason reason) {
        banMember(memberId, reason, Instant.now());
    }

    @Override
    public void banMember(Long memberId, WithdrawnBanReason reason, Instant withdrawnAt) {
        Instant expiresAt = withdrawnAt.plus(BAN_DURATION);
        // 이미 만료된 제한은 남기지 않는다(이전 정책 탈퇴자 중 14일이 지난 회원).
        if (!expiresAt.isAfter(Instant.now())) {
            return;
        }
        List<SocialAccount> accounts = socialAccountRepository.findByMember_IdInOrderByCreatedAtAsc(List.of(memberId));
        for (SocialAccount account : accounts) {
            withdrawnBanRepository.upsert(
                    account.getProvider().name(),
                    socialSubjectHasher.hash(account.getProvider(), account.getProviderSubject()),
                    reason.name(),
                    withdrawnAt,
                    expiresAt);
        }
    }

    @Override
    public int deleteExpired() {
        return withdrawnBanRepository.deleteExpired(Instant.now());
    }
}
