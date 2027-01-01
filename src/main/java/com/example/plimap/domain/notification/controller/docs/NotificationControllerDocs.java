package com.example.plimap.domain.notification.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.notification.dto.Pagination;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest;
import com.example.plimap.domain.notification.dto.response.NotificationSettingsResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestBody;
import com.example.plimap.domain.notification.enums.NotificationCategory;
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
import org.springframework.web.bind.annotation.PathVariable;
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
                    - PIN_SAVED, PIN_SAVE_MILESTONE: 첫 저장 및 누적 저장 마일스톤
                    - TODAY_SONG_REACTION: 내 오늘의 곡에 받은 반응을 곡당 한 건으로 표시합니다.
                    - WELCOME, FIRST_PIN_REMINDER, REPORT_RESOLVED, SUSPENSION_LIFTED: 소식 알림

                    **알림 분류(category)**
                    - ALL: 전체 알림을 조회합니다. 기본값입니다.
                    - MAJOR: 좋아요, 팔로우, 저장 및 오늘의 곡 반응 알림을 조회합니다.
                    - SERVICE: 소식 알림을 조회합니다.
                    
                    저장 및 소식 알림의 신규 생성은 배포 환경의 기능 설정에 따릅니다.
                    PIN_CREATED는 ALL에서만 조회할 수 있습니다.
                    회수된 알림, 차단된 회원과 관련된 알림, PIN 삭제 또는 신고로 숨겨진 알림 및 생성 후 30일이 지난 알림은 조회 대상에서 제외합니다.
                    필터 변경 시 기존 커서를 초기화하고 첫 페이지부터 조회해야 합니다.

                    **actorCount**
                    - PIN_LIKED: 좋아요 묶음에 표시되는 행위자 수를 반환하며, 기존 단일 좋아요 알림은 1을 반환합니다.
                    - TODAY_SONG_REACTION: 유효한 반응자 수입니다. todaySongId로 내 오늘의 곡 상세를 열며,
                      1명일 때 reactionEmojiId를 반환합니다. 보관·만료된 곡의 알림도 30일 동안 조회할 수 있습니다.
                    - 다른 유형은 null을 반환합니다.
                    - 좋아요 묶음의 actorId와 actorNickname은 가장 최근의 유효한 행위자를 나타냅니다.
                    - 행위자가 없는 알림은 actorId, actorNickname, actorProfileImageUrl이 null이고 두 팔로우 값은 false입니다.
                    - saveCount는 PIN_SAVE_MILESTONE의 도달 인원(5, 10, 50, 100)이며 다른 유형은 null입니다.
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
                            "actorCount": 1,
                            "saveCount": null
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
                            "actorCount": 3,
                            "saveCount": null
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
                            "actorCount": null,
                            "saveCount": null
                          },
                          {
                            "notificationId": 4,
                            "type": "TODAY_SONG_REACTION",
                            "actorId": 5,
                            "actorNickname": "민지",
                            "actorProfileImageUrl": null,
                            "isFollowing": false,
                            "isFollowingViewer": false,
                            "pinId": null,
                            "placeName": null,
                            "albumImageUrl": "https://example.com/cover.jpg",
                            "todaySongId": 123,
                            "reactionEmojiId": "heart",
                            "read": false,
                            "createdAt": "2026-07-29T07:00:00Z",
                            "actorCount": 1,
                            "saveCount": null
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
                    description = "페이지 크기 검증 실패, 잘못된 커서 또는 category 값/숫자 형식 오류",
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
                                    ),
                                    @ExampleObject(
                                            name = "COMMON_400_TYPE_MISMATCH",
                                            summary = "category 값 또는 숫자 형식 오류",
                                            value = CommonSwaggerErrorExamples.TYPE_MISMATCH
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
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "ALL") NotificationCategory category
    );

    @Operation(summary = "개별 알림 읽음 처리", description = """
            로그인한 회원의 알림 한 건을 읽음 처리합니다.
            이미 읽은 알림은 최초 읽음 시각을 유지하며 정상적으로 처리됩니다.
            
            타인의 알림, 존재하지 않는 알림, 회수된 알림, 차단된 회원과 관련된 알림,
            숨겨진 PIN 관련 알림 및 생성 후 30일이 지난 알림은 COMMON_404_NOT_FOUND를 반환합니다.
            
            FCM 발송 후보 및 Delivery 상태는 변경하지 않습니다.
            요청 본문은 없습니다.
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true, content = @Content(examples = @ExampleObject(value = """
                    {"isSuccess":true,"code":"NOTIFICATION_READ_SUCCESS","message":"알림을 읽음 처리했습니다.","result":null}
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "알림 ID 검증 또는 형식 오류",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = {
                            @ExampleObject(name = "COMMON_400_VALIDATION_FAILED", value = NotificationSwaggerErrorExamples.NOTIFICATION_ID_VALIDATION_FAILED),
                            @ExampleObject(name = "COMMON_400_TYPE_MISMATCH", value = CommonSwaggerErrorExamples.TYPE_MISMATCH)
                    })),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증이 필요합니다.",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "COMMON_401_UNAUTHORIZED", value = CommonSwaggerErrorExamples.UNAUTHORIZED))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "기존 회원 상태 접근 제한",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = {
                            @ExampleObject(name = "MEMBER_SUSPENDED", value = NotificationSwaggerErrorExamples.MEMBER_SUSPENDED),
                            @ExampleObject(name = "MEMBER_WITHDRAWN", value = NotificationSwaggerErrorExamples.MEMBER_WITHDRAWN)
                    })),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = @ExampleObject(name = "COMMON_404_NOT_FOUND", value = """
                    {"isSuccess":false,"code":"COMMON_404_NOT_FOUND","message":"요청한 리소스를 찾을 수 없습니다.","result":null}
                    """)))
    })
    ResponseEntity<ApiResponse<Void>> markRead(
            @AuthenticationPrincipal AuthMember currentMember,
            @PathVariable @Min(value = 1, message = "알림 ID는 1 이상이어야 합니다.") Long notificationId);

    @Operation(summary = "전체 알림 읽음 처리", description = """
            readThrough 기준 시각까지 생성된 로그인한 회원의 조회 가능한 알림을 모두 읽음 처리합니다.
            처리 대상이 없어도 정상적으로 처리되며, 기존 읽음 시각은 유지합니다.
            
            FCM 발송 상태는 변경하지 않습니다.
            요청 본문은 없습니다.
            
            응답 수신 후 알림 목록과 미읽음 알림 수를 재조회해야 합니다.
            읽음 처리 이후 새로운 알림이 생성될 수 있으므로 배지의 값을 0으로 고정하지 않아야 합니다.
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true, content = @Content(examples = @ExampleObject(value = """
                    {"isSuccess":true,"code":"NOTIFICATION_ALL_READ_SUCCESS","message":"모든 알림을 읽음 처리했습니다.","result":{"readThrough":"2026-12-14T03:30:00Z"}}
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증이 필요합니다.",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "COMMON_401_UNAUTHORIZED", value = CommonSwaggerErrorExamples.UNAUTHORIZED))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "기존 회원 상태 접근 제한",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = {
                            @ExampleObject(name = "MEMBER_SUSPENDED", value = NotificationSwaggerErrorExamples.MEMBER_SUSPENDED),
                            @ExampleObject(name = "MEMBER_WITHDRAWN", value = NotificationSwaggerErrorExamples.MEMBER_WITHDRAWN)
                    }))
    })
    ResponseEntity<ApiResponse<NotificationResponse.ReadAll>> markAllRead(@AuthenticationPrincipal AuthMember currentMember);

    @Operation(summary = "미읽음 알림 수 조회", description = """
            로그인한 회원의 미읽음 알림 수를 조회합니다.
            전체 알림 목록 조회와 동일한 가시성 조건을 적용하며, 실제 미읽음 알림 수를 반환합니다.
            
            좋아요 묶음 알림은 행위자 수와 관계없이 알림 한 건으로 집계합니다.
            category 필터는 적용하지 않습니다.
            
            99+ 표시 및 앱 아이콘 배지 동기화는 FE에서 처리합니다.
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true, content = @Content(examples = @ExampleObject(value = """
                    {"isSuccess":true,"code":"NOTIFICATION_UNREAD_COUNT_RETRIEVED_SUCCESS","message":"미읽음 알림 수를 조회했습니다.","result":{"unreadCount":12}}
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증이 필요합니다.",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "COMMON_401_UNAUTHORIZED", value = CommonSwaggerErrorExamples.UNAUTHORIZED))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "기존 회원 상태 접근 제한",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = {
                            @ExampleObject(name = "MEMBER_SUSPENDED", value = NotificationSwaggerErrorExamples.MEMBER_SUSPENDED),
                            @ExampleObject(name = "MEMBER_WITHDRAWN", value = NotificationSwaggerErrorExamples.MEMBER_WITHDRAWN)
                    }))
    })
    ResponseEntity<ApiResponse<NotificationResponse.UnreadCount>> getUnreadCount(@AuthenticationPrincipal AuthMember currentMember);

    @Operation(summary = "알림 수신 설정 조회", description = """
            로그인한 회원의 알림 수신 설정을 조회합니다.

            **알림 수신 설정 항목**
            - likeAndSaveEnabled: 좋아요 및 저장 알림 수신 설정입니다.
            - followEnabled: 팔로우 알림 수신 설정입니다.
            - todaySongReactionEnabled: 오늘의 곡 반응 알림 수신 설정입니다.

            각 설정의 기본값은 true입니다.
            알림 수신 설정은 OS 알림 권한과 별도로 관리합니다.
            설정을 OFF로 변경하더라도 인앱 알림 및 SSE는 유지됩니다.
            필수 푸시 알림은 수신 설정의 적용 대상에서 제외합니다.
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true, content = @Content(examples = @ExampleObject(value = """
                    {"isSuccess":true,"code":"NOTIFICATION_SETTINGS_RETRIEVED_SUCCESS","message":"알림 설정을 조회했습니다.","result":{"likeAndSaveEnabled":true,"followEnabled":true,"todaySongReactionEnabled":true}}
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = @ExampleObject(name = "COMMON_401_UNAUTHORIZED", value = CommonSwaggerErrorExamples.UNAUTHORIZED))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = {
                    @ExampleObject(name = "MEMBER_SUSPENDED", value = NotificationSwaggerErrorExamples.MEMBER_SUSPENDED),
                    @ExampleObject(name = "MEMBER_WITHDRAWN", value = NotificationSwaggerErrorExamples.MEMBER_WITHDRAWN)
            }))
    })
    ResponseEntity<ApiResponse<NotificationSettingsResponse>> getSettings(@AuthenticationPrincipal AuthMember currentMember);

    @Operation(summary = "알림 수신 설정 변경", description = """
            로그인한 회원의 알림 수신 설정을 변경합니다.
    
            요청에 포함된 항목만 변경하며, 생략된 항목은 기존 값을 유지합니다.
            빈 객체 및 명시적 null 값은 허용하지 않습니다.
    
            대기 중인 후보는 발송 준비 시점의 수신 설정을 적용합니다.
            OFF 상태인 유형의 일반 후보는 발송을 생략하고, 야간 묶음에서는 해당 유형의 원본을 제외합니다.
            발송 준비 전에 ON으로 변경한 경우 대기 중인 후보에는 새 설정을 적용합니다.
    
            인앱 알림, SSE 및 필수 푸시 알림은 수신 설정의 영향을 받지 않습니다.
            정지 및 탈퇴 회원에게는 기존 접근 제한 정책을 적용합니다.
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", useReturnTypeSchema = true, content = @Content(examples = @ExampleObject(value = """
                    {"isSuccess":true,"code":"NOTIFICATION_SETTINGS_UPDATED_SUCCESS","message":"알림 설정을 변경했습니다.","result":{"likeAndSaveEnabled":false,"followEnabled":true,"todaySongReactionEnabled":true}}
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = {
                    @ExampleObject(name = "COMMON_400_VALIDATION_FAILED_EMPTY", value = NotificationSwaggerErrorExamples.SETTINGS_EMPTY),
                    @ExampleObject(name = "COMMON_400_VALIDATION_FAILED_NULL", value = NotificationSwaggerErrorExamples.SETTINGS_NULL),
                    @ExampleObject(name = "COMMON_400_MALFORMED_JSON", value = CommonSwaggerErrorExamples.MALFORMED_JSON)
            })),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = @ExampleObject(name = "COMMON_401_UNAUTHORIZED", value = CommonSwaggerErrorExamples.UNAUTHORIZED))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorApiResponse.class), examples = {
                    @ExampleObject(name = "MEMBER_SUSPENDED", value = NotificationSwaggerErrorExamples.MEMBER_SUSPENDED),
                    @ExampleObject(name = "MEMBER_WITHDRAWN", value = NotificationSwaggerErrorExamples.MEMBER_WITHDRAWN)
            }))
    })
    ResponseEntity<ApiResponse<NotificationSettingsResponse>> updateSettings(
            @AuthenticationPrincipal AuthMember currentMember, @Valid @RequestBody NotificationSettingsRequest request);

    @Operation(
            summary = "알림 실시간 구독 (SSE)",
            description = """
                    Server-Sent Events(SSE) 연결을 열어 팔로우/PIN 등록/PIN 좋아요 알림을 실시간으로 수신합니다.

                    - 연결 직후 `connect` 이벤트가 한 번 전송됩니다.
                    - 이후 알림이 생성될 때마다 `notification` 이벤트로 알림 목록 조회와 동일한 형식의 데이터가 전송됩니다.
                    - notification 데이터에는 actorCount가 포함됩니다. 좋아요는 표시 행위자 수(단일 1), 다른 유형은 null입니다.
                    - notification 데이터의 신규 유형, nullable 행위자 필드 및 saveCount는 목록 조회와 동일한 계약을 사용합니다.
                    - 좋아요 묶음 갱신 시 기존 notificationId의 데이터가 다시 전달될 수 있습니다.
                    - 재팔로우로 새 알림이 생성되면 새 notificationId로 전달됩니다.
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
