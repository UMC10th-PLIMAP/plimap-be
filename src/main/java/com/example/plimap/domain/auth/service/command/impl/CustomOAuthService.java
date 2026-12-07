package com.example.plimap.domain.auth.service.command.impl;

import com.example.plimap.domain.auth.dto.GoogleDTO;
import com.example.plimap.domain.auth.dto.KakaoDTO;
import com.example.plimap.domain.auth.dto.OAuthDTO;
import com.example.plimap.domain.auth.entity.OAuthMember;
import com.example.plimap.domain.auth.entity.SocialAccount;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.event.AdminLoggedInEvent;
import com.example.plimap.domain.auth.exception.SanctionedMemberAuthenticationException;
import com.example.plimap.domain.auth.exception.WithdrawnMemberAuthenticationException;
import com.example.plimap.domain.auth.repository.SocialAccountRepository;
import com.example.plimap.domain.auth.service.query.AuthQueryService;
import com.example.plimap.domain.member.AdminEmailPolicy;
import com.example.plimap.domain.member.converter.MemberConverter;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.exception.MemberErrorCode;
import com.example.plimap.domain.member.exception.MemberException;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class CustomOAuthService extends DefaultOAuth2UserService {

    private final MemberRepository memberRepository;
    private final SocialAccountRepository socialAccountRepository;
    private final PlatformTransactionManager transactionManager;
    private final AuthQueryService authQueryService;
    private final MemberCommandService memberCommandService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuthUser = super.loadUser(userRequest);

        AuthProvider provider;
        try {
            provider = AuthProvider.valueOf(
                    userRequest.getClientRegistration().getRegistrationId().toUpperCase()
            );
        } catch (IllegalArgumentException e) {
            throw new MemberException(MemberErrorCode.NOT_SUPPORT_SOCIAL_PROVIDER, e);
        }

        OAuthDTO dto = switch (provider) {
            case KAKAO -> {
                if (!(oAuthUser.getAttribute("id") instanceof Number idNumber)) {
                    throw new MemberException(MemberErrorCode.INVALID_SOCIAL_PROFILE);
                }
                long id = idNumber.longValue();
                Map<String, Object> kakaoAccount = oAuthUser.getAttribute("kakao_account");
                if (kakaoAccount == null) {
                    throw new MemberException(MemberErrorCode.INVALID_SOCIAL_PROFILE);
                }
                Map<String, Object> profile = (Map<String, Object>) kakaoAccount.get("profile");
                if (!(profile != null && profile.get("nickname") instanceof String nickname)) {
                    throw new MemberException(MemberErrorCode.INVALID_SOCIAL_PROFILE);
                }
                String providerSubject = String.valueOf(id);
                String email = (String) kakaoAccount.get("email");
                yield new KakaoDTO(providerSubject, email, nickname);
            }
            case GOOGLE -> {
                if (!(oAuthUser.getAttribute("sub") instanceof String providerSubject)) {
                    throw new MemberException(MemberErrorCode.INVALID_SOCIAL_PROFILE);
                }
                if (!(oAuthUser.getAttribute("email") instanceof String email)) {
                    throw new MemberException(MemberErrorCode.INVALID_SOCIAL_PROFILE);
                }
                String nickname = oAuthUser.getAttribute("name");
                yield new GoogleDTO(providerSubject, email, nickname);
            }
            default -> throw new MemberException(MemberErrorCode.NOT_SUPPORT_SOCIAL_PROVIDER);
        };

        Member member = resolveMember(provider, dto);

        return new OAuthMember(member, oAuthUser.getAttributes());
    }

    // AppOAuthCommandServiceImpl(앱 로그인)에서도 재사용한다 - 같은 패키지라 package-private으로 충분하고,
    // 토큰 검증 없이 호출 가능한 이 메서드를 다른 패키지에서도 호출 가능하게 넓힐 이유가 없다.
    @Transactional
    Member resolveMember(AuthProvider provider, OAuthDTO dto) {
        // 탈퇴 후 14일이 지나지 않은 소셜 계정은 가입(재가입)을 거부한다. 기존 회원 조회·신규 가입보다 먼저 확인한다(정책 2-4).
        rejectIfRejoinBanned(provider, dto);
        Member member = socialAccountRepository
                .findByProviderAndProviderSubject(provider, dto.getProviderSubject())
                .map(SocialAccount::getMember)
                .orElseGet(() -> {
                    // 첫 확인과 계정 조회 사이에 탈퇴가 커밋되면(기록 저장 + 소셜 계정 삭제가 한 트랜잭션) 계정이 없어 보인다.
                    // 신규 가입 직전에 한 번 더 확인하면 그 커밋의 기록을 본다.
                    rejectIfRejoinBanned(provider, dto);
                    return createMemberWithSocialAccount(provider, dto);
                });
        // 이전 정책으로 자동 탈퇴된 회원은 SocialAccount가 남아 여기서 발견된다. 기동 시 정리(LegacyWithdrawnMemberCleanup)
        // 전이거나 정리에 실패한 경우에도 로그인되지 않게 막는다. 현재 탈퇴는 회원을 하드 삭제해 이 분기에 오지 않는다.
        if (member.getStatus() == MemberStatus.WITHDRAWN) {
            throw new SanctionedMemberAuthenticationException(member);
        }
        // 정지 중인 회원은 로그인 자체를 차단해 리다이렉트로 제재 정보를 바로 전달한다.
        // 정지가 이미 만료된 경우엔 lazy로 해제하고 로그인을 계속 진행한다(MemberStatusInterceptor와 동일한 패턴).
        if (member.getStatus() == MemberStatus.SUSPENDED) {
            if (member.isSuspensionExpired()) {
                member.liftSuspension();
            } else {
                throw new SanctionedMemberAuthenticationException(member);
            }
        }
        // 관리자 이메일 정책이 나중에 추가되거나 가입 이후 반영된 경우를 대비해,
        // 신규 가입 시점뿐 아니라 기존 회원 로그인 시에도 매번 승격 여부를 확인한다.
        if (AdminEmailPolicy.isAdminEmail(dto.getEmail()) && member.getRole() != MemberRole.ADMIN) {
            member.grantAdmin();
        }
        // SocialAccount.member는 LAZY라 기존 회원 로그인 시 프록시 상태로 반환되는데,
        // OAuthSuccessHandler는 세션이 닫힌 뒤(트랜잭션 밖)에 member.isOnboarded()를 읽으므로
        // 세션이 살아있는 지금 초기화해둔다.
        Hibernate.initialize(member);
        memberCommandService.recordActivity(member.getId());
        if (member.getRole() == MemberRole.ADMIN) {
            // auth가 admin 도메인에 직접 의존하지 않도록 이벤트로 넘긴다(ADM-00·08 ADMIN_LOGIN).
            eventPublisher.publishEvent(new AdminLoggedInEvent(member.getId()));
        }
        return member;
    }

    private void rejectIfRejoinBanned(AuthProvider provider, OAuthDTO dto) {
        authQueryService.findRejoinAvailableAt(provider, dto.getProviderSubject())
                .ifPresent(rejoinAvailableAt -> {
                    throw new WithdrawnMemberAuthenticationException(rejoinAvailableAt);
                });
    }

    private Member createMemberWithSocialAccount(AuthProvider provider, OAuthDTO dto) {
        TransactionTemplate requiresNew = new TransactionTemplate(transactionManager);
        requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        try {
            return requiresNew.execute(status -> {
                Member newMember = MemberConverter.toMember(dto);
                memberRepository.save(newMember);
                SocialAccount socialAccount = SocialAccount.create(
                        newMember, dto.getProvider(), dto.getProviderSubject(), dto.getEmail());
                socialAccountRepository.save(socialAccount);
                return newMember;
            });
        } catch (DataIntegrityViolationException e) {
            // 동시에 처음 로그인하는 경우 UNIQUE 제약(provider, provider_subject)에 걸릴 수 있으므로,
            // 먼저 커밋된 계정을 다시 조회해 그 회원으로 로그인 처리한다.
            return socialAccountRepository.findByProviderAndProviderSubject(provider, dto.getProviderSubject())
                    .map(SocialAccount::getMember)
                    .orElseThrow(() -> e);
        }
    }
}
