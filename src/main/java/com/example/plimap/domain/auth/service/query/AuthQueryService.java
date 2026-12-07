package com.example.plimap.domain.auth.service.query;

import com.example.plimap.domain.auth.dto.SocialAccountSummary;
import com.example.plimap.domain.auth.enums.AuthProvider;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface AuthQueryService {

    Optional<String> findEmailByMemberId(Long memberId);

    Map<Long, String> findEmailsByMemberIds(List<Long> memberIds);

    // 회원별 이메일·가입 경로. 회원당 소셜 계정은 하나라 가장 먼저 만든 계정을 쓴다.
    Map<Long, SocialAccountSummary> findAccountsByMemberIds(List<Long> memberIds);

    // 유효한 재가입 제한이 있으면 재가입 가능 시각(만료 시각)을 돌려준다.
    Optional<Instant> findRejoinAvailableAt(AuthProvider provider, String providerSubject);
}
