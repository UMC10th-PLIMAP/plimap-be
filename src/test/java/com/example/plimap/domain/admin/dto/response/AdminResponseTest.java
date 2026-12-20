package com.example.plimap.domain.admin.dto.response;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AdminResponseTest {

    @ParameterizedTest
    @CsvSource(value = {
            "hyerim@gmail.com, hy***@gmail.com",
            "abc@kakao.com, ab***@kakao.com",
            "ab@kakao.com, a***@kakao.com",
            "a@b.com, a***@b.com",
            "@b.com, ***@b.com",
            "no-at-sign, ***",
            "NULL, NULL"
    }, nullValues = "NULL")
    void 이메일은_아이디_앞_두_글자만_남기고_마스킹한다(String email, String expected) {
        assertThat(AdminResponse.maskEmail(email)).isEqualTo(expected);
    }
}
