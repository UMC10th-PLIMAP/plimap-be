package com.example.plimap.domain.notification.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.notification.dto.Pagination;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.global.apiPayload.ApiResponse;
import com.example.plimap.global.swagger.CommonSwaggerErrorExamples;
import com.example.plimap.global.swagger.ErrorApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "Notification", description = "알림 관련 API")
public interface NotificationControllerDocs {

    @Operation(
            summary = "알림 목록 조회",
            description = """
                    로그인한 회원의 알림 목록을 최신순으로 커서 기반 페이지네이션으로 조회합니다.

                    **알림 유형(type)**
                    - FOLLOW: 다른 회원이 나를 팔로우했을 때
                    - PIN_CREATED: 내가 팔로우한 회원이 PIN을 등록했을 때
                    - PIN_LIKED: 다른 회원이 내 PIN에 좋아요를 눌렀을 때

                    **actorCount**
                    - PIN_LIKED: 묶음의 표시 행위자 수이며 기존 단일 좋아요 알림은 1입니다.
                    - FOLLOW, PIN_CREATED: null입니다.
                    - actorId와 actorNickname은 묶음에서 가장 최근 유효 행위자를 나타냅니다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    useReturnTypeSchema = true,
                    content = @Content(examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "NOTIFICATION_NOTIFICATIONS_RETRIEVED_SUCCESS",
                      "message": "알림 목록을 조회했습니다.",
                      "result": {
                        "data": [
                          {
                            "notificationId": 1,
                            "type": "PIN_LIKED",
                            "actorId": 2,
                            "actorNickname": "플리맵유저",
                            "actorProfileImageUrl": null,
                            "isFollowing": false,
                            "isFollowingViewer": false,
                            "pinId": 10,
                            "placeName": "여의도 한강공원",
                            "albumImageUrl": "https://example.com/album.jpg",
                            "read": false,
                            "createdAt": "2026-07-29T10:00:00Z",
                            "actorCount": 1
                          },
                          {
                            "notificationId": 2,
                            "type": "PIN_LIKED",
                            "actorId": 3,
                            "actorNickname": "음악산책",
                            "actorProfileImageUrl": null,
                            "isFollowing": false,
                            "isFollowingViewer": false,
                            "pinId": 11,
                            "placeName": "서울숲",
                            "albumImageUrl": null,
                            "read": false,
                            "createdAt": "2026-07-29T09:00:00Z",
                            "actorCount": 3
                          },
                          {
                            "notificationId": 3,
                            "type": "FOLLOW",
                            "actorId": 4,
                            "actorNickname": "노래수집",
                            "actorProfileImageUrl": null,
                            "isFollowing": false,
                            "isFollowingViewer": true,
                            "pinId": null,
                            "placeName": null,
                            "albumImageUrl": null,
                            "read": false,
                            "createdAt": "2026-07-29T08:00:00Z",
                            "actorCount": null
                          }
                        ],
                        "nextCursor": null,
                        "hasNext": false,
                        "pageSize": 10
                      }
                    }
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "페이지 크기 검증에 실패했거나 커서가 올바르지 않은 경우",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "COMMON_400_VALIDATION_FAILED",
                                            summary = "페이지 크기 검증 실패",
                                            value = NotificationSwaggerErrorExamples.PAGE_SIZE_VALIDATION_FAILED
                                    ),
                                    @ExampleObject(
                                            name = "COMMON_400_INVALID_CURSOR",
                                            summary = "잘못된 커서",
                                            value = NotificationSwaggerErrorExamples.INVALID_CURSOR
                                    )
                            }
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description = "인증 정보가 없거나 유효하지 않은 경우",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "COMMON_401_UNAUTHORIZED",
                                    summary = "인증 필요",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED
                            )
                    ))
    })
    ResponseEntity<ApiResponse<Pagination<NotificationResponse.Item>>> getNotifications(
            @AuthenticationPrincipal AuthMember currentMember,
            @RequestParam(required = false, defaultValue = "10")
            @Min(value = 1, message = "페이지 크기는 1 이상이어야 합니다.")
            @Max(value = 50, message = "페이지 크기는 50 이하여야 합니다.")
            Integer pageSize,
            @RequestParam(required = false) String cursor
    );

    @Operation(
            summary = "알림 실시간 구독 (SSE)",
            description = """
                    Server-Sent Events(SSE) 연결을 열어 팔로우/PIN 등록/PIN 좋아요 알림을 실시간으로 수신합니다.

                    - 연결 직후 `connect` 이벤트가 한 번 전송됩니다.
                    - 이후 알림이 생성될 때마다 `notification` 이벤트로 알림 목록 조회와 동일한 형식의 데이터가 전송됩니다.
                    - notification 데이터에는 actorCount가 포함됩니다. 좋아요는 표시 행위자 수(단일 1), 다른 유형은 null입니다.
                    - 좋아요 묶음 갱신과 팔로우 복구 시 기존 notificationId의 데이터가 다시 전달될 수 있습니다.
                    - 약 20초 간격으로 `heartbeat` 이벤트가 전송되어 연결 유지에 사용됩니다.
                    - 연결은 약 50초마다 서버에서 정상 종료되며, 클라이언트는 `EventSource`의 기본 자동 재연결 동작으로 다시 구독해야 합니다.
                    - 연결이 끊긴 짧은 순간에 생성된 알림은 실시간으로 전달되지 않을 수 있으며, 이 경우 알림 목록 조회 API로 확인할 수 있습니다.
                    - 브라우저의 `EventSource`는 커스텀 헤더를 지원하지 않으므로, 로그인 시 발급되는 `accessToken` 쿠키로 인증합니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "401",
            description = "SSE 연결 전에 인증 정보가 없거나 유효하지 않은 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "COMMON_401_UNAUTHORIZED",
                            summary = "인증 필요",
                            value = CommonSwaggerErrorExamples.UNAUTHORIZED
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "SSE 연결 성공")
    SseEmitter subscribe(@AuthenticationPrincipal AuthMember currentMember);
}
