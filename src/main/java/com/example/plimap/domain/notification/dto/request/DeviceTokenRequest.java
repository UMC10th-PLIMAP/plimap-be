package com.example.plimap.domain.notification.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class DeviceTokenRequest {

    public record SessionRegistration(
            @NotBlank(message = "FCM 토큰은 필수입니다.")
            @Pattern(regexp = "[!-~]{1,2048}", message = "FCM 토큰 형식이 올바르지 않습니다.") String token
    ) {}
}
