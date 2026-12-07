package com.example.plimap.domain.member.repository;

import com.example.plimap.domain.auth.entity.SocialAccount;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.repository.SocialAccountRepository;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.repository.query.MemberQueryRepository;
import com.example.plimap.support.PostgisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
@Transactional
class MemberAdminSearchRepositoryTest {

    private static final PageRequest FIRST_PAGE = PageRequest.of(0, 20);

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private MemberQueryRepository memberQueryRepository;

    @Autowired
    private SocialAccountRepository socialAccountRepository;

    @Autowired
    private EntityManager entityManager;

    private Member kakaoActive;
    private Member googleSuspended;
    private Member internalMember;

    @BeforeEach
    void setUp() {
        kakaoActive = save("카카오회원", MemberStatus.ACTIVE, AuthProvider.KAKAO, "kakao@test.com");
        googleSuspended = save("구글정지", MemberStatus.SUSPENDED, AuthProvider.GOOGLE, "google@test.com");
        internalMember = save("내부계정", MemberStatus.ACTIVE, AuthProvider.KAKAO, "staff@test.com");
        internalMember.changeInternal(true);
        save("예전탈퇴", MemberStatus.WITHDRAWN, AuthProvider.KAKAO, "old@test.com");
        Member softDeleted = save("삭제회원", MemberStatus.ACTIVE, AuthProvider.KAKAO, "deleted@test.com");
        softDeleted.delete();
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void 기본_조회는_탈퇴_삭제_내부_계정을_뺀다() {
        List<Long> ids = searchIds(null, null, null, false);

        assertThat(ids).containsExactlyInAnyOrder(kakaoActive.getId(), googleSuspended.getId());
    }

    @Test
    void 내부_계정_포함을_켜면_내부_계정도_조회한다() {
        List<Long> ids = searchIds(null, null, null, true);

        assertThat(ids).containsExactlyInAnyOrder(kakaoActive.getId(), googleSuspended.getId(), internalMember.getId());
    }

    @Test
    void 가입_경로와_상태로_거른다() {
        assertThat(searchIds(null, null, AuthProvider.GOOGLE, true)).containsExactly(googleSuspended.getId());
        assertThat(searchIds(null, MemberStatus.ACTIVE, AuthProvider.KAKAO, false)).containsExactly(kakaoActive.getId());
    }

    @Test
    void 이메일_일부로_검색한다() {
        assertThat(searchIds("GOOGLE@", null, null, false)).containsExactly(googleSuspended.getId());
    }

    @Test
    void 토큰_재발급_때_최근_접속_시각을_갱신한다() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        memberRepository.updateLastActiveAt(kakaoActive.getId(), now);

        entityManager.clear();
        assertThat(memberRepository.findById(kakaoActive.getId()).orElseThrow().getLastActiveAt()).isEqualTo(now);
    }

    private List<Long> searchIds(String query, MemberStatus status, AuthProvider provider, boolean includeInternal) {
        return memberQueryRepository.searchMembersForAdmin(query, status, provider, includeInternal, FIRST_PAGE)
                .getContent().stream()
                .map(Member::getId)
                .toList();
    }

    private Member save(String nickname, MemberStatus status, AuthProvider provider, String email) {
        Member member = memberRepository.save(Member.builder().nickname(nickname).status(status).build());
        socialAccountRepository.save(SocialAccount.create(member, provider, nickname + "-subject", email));
        return member;
    }
}
