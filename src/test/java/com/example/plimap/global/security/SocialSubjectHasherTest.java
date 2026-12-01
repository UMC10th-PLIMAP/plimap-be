package com.example.plimap.global.security;

import com.example.plimap.domain.auth.enums.AuthProvider;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SocialSubjectHasherTest {

    private static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String OTHER_KEY = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";

    private final SocialSubjectHasher hasher = new SocialSubjectHasher(KEY);

    @Test
    void 같은_provider와_식별값은_항상_같은_64자_16진수로_바뀌고_원문을_포함하지_않는다() {
        String hash = hasher.hash(AuthProvider.KAKAO, "1234567890");

        assertThat(hash).hasSize(64).matches("[0-9a-f]{64}").doesNotContain("1234567890");
        assertThat(hasher.hash(AuthProvider.KAKAO, "1234567890")).isEqualTo(hash);
    }

    @Test
    void provider가_다르거나_서버_비밀키가_다르면_다른_값이_된다() {
        String kakao = hasher.hash(AuthProvider.KAKAO, "1234567890");

        assertThat(hasher.hash(AuthProvider.GOOGLE, "1234567890")).isNotEqualTo(kakao);
        assertThat(new SocialSubjectHasher(OTHER_KEY).hash(AuthProvider.KAKAO, "1234567890")).isNotEqualTo(kakao);
    }
}
