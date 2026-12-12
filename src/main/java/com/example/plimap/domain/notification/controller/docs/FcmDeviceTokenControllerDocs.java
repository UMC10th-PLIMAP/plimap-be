package com.example.plimap.domain.notification.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.notification.dto.request.DeviceTokenRequest;
import com.example.plimap.global.swagger.CommonSwaggerErrorExamples;
import com.example.plimap.global.swagger.ErrorApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;

@Tag(name = "Notification", description = "알림 관련 API")
public interface FcmDeviceTokenControllerDocs {
    String INACTIVE = """
            {"isSuccess":false,"code":"FCM_SESSION_INACTIVE","message":"푸시 알림 세션이 만료되었거나 종료되었습니다.","result":null}
            """;
    String RELOGIN = """
            {"isSuccess":false,"code":"FCM_RELOGIN_REQUIRED","message":"푸시 알림 등록을 위해 다시 로그인해 주세요.","result":null}
            """;

    @Operation(summary = "앱 로그인 세션의 FCM 토큰 등록 또는 교체",
            description = "Bearer Access Token으로 호출합니다. 본문 예시는 {\"token\":\"example-fcm-token\"}입니다.")
    @ApiResponse(responseCode = "200", description = "등록 또는 갱신 성공")
    @ApiResponse(responseCode = "400", description = "입력 검증 실패",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(name = "COMMON_400_VALIDATION_FAILED", value = CommonSwaggerErrorExamples.VALIDATION_FAILED)))
    @ApiResponse(responseCode = "401", description = "인증 또는 FCM 세션 확인 실패",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = {@ExampleObject(name = "COMMON_401_UNAUTHORIZED", value = CommonSwaggerErrorExamples.UNAUTHORIZED),
                            @ExampleObject(name = "FCM_RELOGIN_REQUIRED", value = RELOGIN),
                            @ExampleObject(name = "FCM_SESSION_INACTIVE", value = INACTIVE)}))
    @ApiResponse(responseCode = "403", description = "정지 회원의 등록 제한",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(name = "MEMBER_SUSPENDED", value = """
                            {"isSuccess":false,"code":"MEMBER_SUSPENDED","message":"정지된 계정입니다.","result":null}
                            """)))
    @ApiResponse(responseCode = "409", description = "다른 세션이 보유한 토큰",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(name = "FCM_TOKEN_CONFLICT", value = """
                            {"isSuccess":false,"code":"FCM_TOKEN_CONFLICT","message":"다른 세션에 등록된 토큰입니다.","result":null}
                            """)))
    com.example.plimap.global.apiPayload.ApiResponse<Void> register(
            AuthMember member, HttpServletRequest request, DeviceTokenRequest.SessionRegistration registration);

    @Operation(summary = "현재 앱 로그인 세션의 FCM 토큰 삭제",
            description = "Bearer Access Token으로 호출합니다. 요청 본문은 사용하지 않습니다.")
    @ApiResponse(responseCode = "200", description = "삭제 성공")
    @ApiResponse(responseCode = "401", description = "인증 또는 FCM 세션 확인 실패",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = {@ExampleObject(name = "COMMON_401_UNAUTHORIZED", value = CommonSwaggerErrorExamples.UNAUTHORIZED),
                            @ExampleObject(name = "FCM_RELOGIN_REQUIRED", value = RELOGIN),
                            @ExampleObject(name = "FCM_SESSION_INACTIVE", value = INACTIVE)}))
    com.example.plimap.global.apiPayload.ApiResponse<Void> delete(AuthMember member, HttpServletRequest request);
}
