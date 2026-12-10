package com.example.plimap.global.security;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.repository.MemberRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final MemberRepository memberRepository;
    private final TokenBlacklistService tokenBlacklistService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = TokenResolver.resolve(request);

        if (token != null && jwtUtil.isValid(token) && jwtUtil.isAccessToken(token)
                && !tokenBlacklistService.isBlacklisted(jwtUtil.getJti(token))) {
            Long memberId = jwtUtil.getMemberId(token);
            // 상태(SUSPENDED/WITHDRAWN)로 인증 자체를 막지 않는다 — 정지/탈퇴 여부에 따른 차단 판단은
            // MemberStatusInterceptor가 담당하며, 여기서는 "이 토큰이 누구 것인지"만 확인한다.
            Member member = memberRepository.findById(memberId).orElse(null);

            if (member != null) {
                AuthMember authMember = new AuthMember(member);
                UsernamePasswordAuthenticationToken auth =
                        new UsernamePasswordAuthenticationToken(authMember, null, authMember.getAuthorities());
                SecurityContextHolder.getContext().setAuthentication(auth);
                if ("DELETE".equals(request.getMethod())
                        && (request.getRequestURI().equals(request.getContextPath() + "/api/v1/auth/logout")
                        || request.getRequestURI().equals(request.getContextPath() + "/api/v1/members/me"))) {
                    request.setAttribute(SessionInvalidationService.LOGOUT_IDENTITY,
                            jwtUtil.authenticatedLogoutIdentity(token));
                }
            }
        }

        filterChain.doFilter(request, response);
    }
}
