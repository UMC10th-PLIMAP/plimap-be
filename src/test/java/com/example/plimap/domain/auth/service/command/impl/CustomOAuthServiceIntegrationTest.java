package com.example.plimap.domain.auth.service.command.impl;

import com.example.plimap.domain.auth.dto.GoogleDTO;
import com.example.plimap.domain.auth.dto.KakaoDTO;
import com.example.plimap.domain.auth.entity.SocialAccount;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import com.example.plimap.domain.auth.exception.SanctionedMemberAuthenticationException;
import com.example.plimap.domain.auth.exception.WithdrawnMemberAuthenticationException;
import com.example.plimap.domain.auth.repository.SocialAccountRepository;
import com.example.plimap.domain.auth.service.command.WithdrawnBanCommandService;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.global.security.SocialSubjectHasher;
import com.example.plimap.support.PostgisContainerConfiguration;
import com.example.plimap.support.RedisContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import({PostgisContainerConfiguration.class, RedisContainerConfiguration.class})
class CustomOAuthServiceIntegrationTest {

    @Autowired
    private CustomOAuthService customOAuthService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private SocialAccountRepository socialAccountRepository;

    @Autowired
    private WithdrawnBanCommandService withdrawnBanCommandService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SocialSubjectHasher socialSubjectHasher;

    @Test
    void 기존_회원의_LAZY_프록시는_트랜잭션_종료_후에도_isOnboarded_조회가_가능하다() {
        Member member = memberRepository.saveAndFlush(Member.builder().build());
        member.completeOnboarding("예림");
        memberRepository.saveAndFlush(member);
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(member, AuthProvider.KAKAO, "kakao-subject", "test@example.com"));

        // resolveMember()는 @Transactional이라 이 호출이 끝나면 세션이 닫힌다.
        // 픽스가 없으면 SocialAccount.member(LAZY) 프록시가 여기서 이미 초기화 안 된 채로 반환돼
        // 아래 isOnboarded() 호출에서 LazyInitializationException이 터진다.
        Member resolvedMember = customOAuthService.resolveMember(
                AuthProvider.KAKAO, new KakaoDTO("kakao-subject", "test@example.com", "예림"));

        assertThatCode(resolvedMember::isOnboarded).doesNotThrowAnyException();
        assertThat(resolvedMember.isOnboarded()).isTrue();
    }

    @Test
    void 로그인에_성공하면_최근_접속_시각을_남긴다() {
        Member member = memberRepository.saveAndFlush(Member.builder().build());
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(member, AuthProvider.KAKAO, "active-subject", "active@example.com"));
        Instant before = Instant.now();

        customOAuthService.resolveMember(AuthProvider.KAKAO, new KakaoDTO("active-subject", "active@example.com", "예림"));

        assertThat(memberRepository.findById(member.getId()).orElseThrow().getLastActiveAt())
                .isAfterOrEqualTo(before.truncatedTo(java.time.temporal.ChronoUnit.MICROS));
    }

    @Test
    void 관리자가_로그인하면_활동_로그에_관리자_로그인을_남기고_일반_회원은_남기지_않는다() {
        Member admin = memberRepository.saveAndFlush(Member.builder().role(MemberRole.ADMIN).build());
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(admin, AuthProvider.KAKAO, "admin-login-subject", "admin-login@example.com"));
        Member user = memberRepository.saveAndFlush(Member.builder().build());
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(user, AuthProvider.KAKAO, "user-login-subject", "user-login@example.com"));

        customOAuthService.resolveMember(AuthProvider.KAKAO, new KakaoDTO("admin-login-subject", "admin-login@example.com", "관리자"));
        customOAuthService.resolveMember(AuthProvider.KAKAO, new KakaoDTO("user-login-subject", "user-login@example.com", "회원"));

        assertThat(countLoginLogs(admin.getId())).isEqualTo(1);
        assertThat(countLoginLogs(user.getId())).isZero();
    }

    private Integer countLoginLogs(Long memberId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from admin_action_log where admin_id = ? and action = 'ADMIN_LOGIN'",
                Integer.class, memberId);
    }

    @Test
    void 탈퇴_후_14일_안에는_같은_소셜_계정으로_재가입할_수_없고_다른_소셜_계정은_가능하다() {
        // given: 카카오로 가입한 회원이 탈퇴(재가입 제한 기록 후 소셜 계정 삭제)
        Member member = memberRepository.saveAndFlush(Member.builder().build());
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(member, AuthProvider.KAKAO, "ban-kakao-subject", "ban@example.com"));
        withdrawnBanCommandService.banMember(member.getId(), WithdrawnBanReason.VOLUNTARY);
        jdbcTemplate.update("DELETE FROM social_account WHERE member_id = ?", member.getId());

        // then: 원문 식별값은 저장하지 않는다
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM withdrawn_ban WHERE subject_hash = 'ban-kakao-subject'", Long.class)).isZero();

        // 같은 카카오 계정은 거부, 재가입 가능 시각은 약 14일 뒤
        assertThatThrownBy(() -> customOAuthService.resolveMember(
                AuthProvider.KAKAO, new KakaoDTO("ban-kakao-subject", "ban@example.com", "예림")))
                .isInstanceOfSatisfying(WithdrawnMemberAuthenticationException.class, e ->
                        assertThat(e.getRejoinAvailableAt())
                                .isBetween(Instant.now().plus(Duration.ofDays(13)), Instant.now().plus(Duration.ofDays(15))));

        // 같은 식별값이라도 provider가 다르면 다른 계정이라 가입할 수 있다
        assertThatCode(() -> customOAuthService.resolveMember(
                AuthProvider.GOOGLE, new GoogleDTO("ban-kakao-subject", "ban@example.com", "예림")))
                .doesNotThrowAnyException();
    }

    @Test
    void 재가입_제한이_만료되면_새_계정으로_가입되고_만료_기록은_정리된다() {
        Member member = memberRepository.saveAndFlush(Member.builder().build());
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(member, AuthProvider.KAKAO, "expired-ban-subject", "expired@example.com"));
        withdrawnBanCommandService.banMember(member.getId(), WithdrawnBanReason.PENALTY);
        jdbcTemplate.update("DELETE FROM social_account WHERE member_id = ?", member.getId());
        // 테스트끼리 DB를 공유하므로 이 테스트의 기록만 만료시킨다.
        assertThat(jdbcTemplate.update(
                "UPDATE withdrawn_ban SET expires_at = now() - interval '1 second' WHERE provider = ? AND subject_hash = ?",
                AuthProvider.KAKAO.name(), socialSubjectHasher.hash(AuthProvider.KAKAO, "expired-ban-subject"))).isEqualTo(1);
        // 만료 처리 뒤에 만든 활성 기록: 정리 후에도 남아 계속 가입을 막아야 한다.
        Member active = memberRepository.saveAndFlush(Member.builder().build());
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(active, AuthProvider.KAKAO, "active-ban-subject", "active@example.com"));
        withdrawnBanCommandService.banMember(active.getId(), WithdrawnBanReason.VOLUNTARY);
        jdbcTemplate.update("DELETE FROM social_account WHERE member_id = ?", active.getId());

        Member rejoined = customOAuthService.resolveMember(
                AuthProvider.KAKAO, new KakaoDTO("expired-ban-subject", "expired@example.com", "예림"));

        assertThat(rejoined.getId()).isNotEqualTo(member.getId());
        assertThat(withdrawnBanCommandService.deleteExpired()).isPositive();
        assertThatThrownBy(() -> customOAuthService.resolveMember(
                AuthProvider.KAKAO, new KakaoDTO("active-ban-subject", "active@example.com", "예림")))
                .isInstanceOf(WithdrawnMemberAuthenticationException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM withdrawn_ban WHERE expires_at <= now()", Long.class))
                .isZero();
    }

    @Test
    void 이전_정책으로_자동_탈퇴되어_정리되지_않은_회원이_재로그인하면_예외가_발생한다() {
        Member member = memberRepository.saveAndFlush(Member.builder().build());
        ReflectionTestUtils.setField(member, "status", MemberStatus.WITHDRAWN);
        memberRepository.saveAndFlush(member);
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(member, AuthProvider.KAKAO, "banned-subject", "banned@example.com"));

        assertThatThrownBy(() -> customOAuthService.resolveMember(
                AuthProvider.KAKAO, new KakaoDTO("banned-subject", "banned@example.com", "예림")))
                .isInstanceOf(SanctionedMemberAuthenticationException.class);
    }

    @Test
    void 정지_기간이_아직_남은_회원이_로그인하면_예외가_발생한다() {
        Member member = memberRepository.saveAndFlush(Member.builder().build());
        ReflectionTestUtils.setField(member, "status", MemberStatus.SUSPENDED);
        ReflectionTestUtils.setField(member, "suspendedUntil", Instant.now().plusSeconds(3600));
        memberRepository.saveAndFlush(member);
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(member, AuthProvider.KAKAO, "suspended-subject", "suspended@example.com"));

        assertThatThrownBy(() -> customOAuthService.resolveMember(
                AuthProvider.KAKAO, new KakaoDTO("suspended-subject", "suspended@example.com", "예림")))
                .isInstanceOf(SanctionedMemberAuthenticationException.class);
    }

    @Test
    void 정지_기간이_이미_지난_회원은_로그인_시점에_자동으로_해제되고_로그인에_성공한다() {
        Member member = memberRepository.saveAndFlush(Member.builder().build());
        ReflectionTestUtils.setField(member, "status", MemberStatus.SUSPENDED);
        ReflectionTestUtils.setField(member, "suspendedUntil", Instant.now().minusSeconds(1));
        memberRepository.saveAndFlush(member);
        socialAccountRepository.saveAndFlush(
                SocialAccount.create(member, AuthProvider.KAKAO, "expired-suspension-subject", "expired@example.com"));

        Member resolvedMember = customOAuthService.resolveMember(
                AuthProvider.KAKAO, new KakaoDTO("expired-suspension-subject", "expired@example.com", "예림"));

        assertThat(resolvedMember.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(resolvedMember.getSuspendedUntil()).isNull();
    }
}
