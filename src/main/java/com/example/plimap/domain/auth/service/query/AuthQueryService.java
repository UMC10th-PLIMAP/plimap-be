package com.example.plimap.domain.auth.service.query;

import com.example.plimap.domain.auth.enums.AuthProvider;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface AuthQueryService {

    Optional<String> findEmailByMemberId(Long memberId);

    Map<Long, String> findEmailsByMemberIds(List<Long> memberIds);

    // 유효한 재가입 제한이 있으면 재가입 가능 시각(만료 시각)을 돌려준다.
    Optional<Instant> findRejoinAvailableAt(AuthProvider provider, String providerSubject);
}
