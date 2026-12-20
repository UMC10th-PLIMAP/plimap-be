package com.example.plimap.domain.notification.controller;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.notification.controller.docs.NotificationControllerDocs;
import com.example.plimap.domain.notification.dto.Pagination;
import com.example.plimap.domain.notification.dto.response.NotificationResponse;
import com.example.plimap.domain.notification.dto.request.NotificationSettingsRequest;
import com.example.plimap.domain.notification.dto.response.NotificationSettingsResponse;
import com.example.plimap.domain.notification.service.query.NotificationSettingsQueryService;
import com.example.plimap.domain.notification.service.command.NotificationSettingsCommandService;
import com.example.plimap.domain.notification.enums.NotificationCategory;
import com.example.plimap.domain.notification.exception.NotificationSuccessCode;
import com.example.plimap.domain.notification.service.query.NotificationQueryService;
import com.example.plimap.domain.notification.service.command.NotificationReadCommandService;
import com.example.plimap.domain.notification.sse.NotificationEmitterRegistry;
import com.example.plimap.global.apiPayload.ApiResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notifications")
public class NotificationController implements NotificationControllerDocs {

    // Cloud Run dev 환경의 요청 타임아웃(60초)보다 먼저 정상 종료되도록 여유를 두고 설정한다.
    // 이후 재연결은 클라이언트(EventSource)의 자동 재연결에 맡긴다.
    private static final long SSE_TIMEOUT_MILLIS = 50L * 1000;

    private final NotificationQueryService notificationQueryService;
    private final NotificationReadCommandService notificationReadCommandService;
    private final NotificationEmitterRegistry notificationEmitterRegistry;
    private final NotificationSettingsQueryService notificationSettingsQueryService;
    private final NotificationSettingsCommandService notificationSettingsCommandService;

    @Override
    @GetMapping
    public ResponseEntity<ApiResponse<Pagination<NotificationResponse.Item>>> getNotifications(
            @AuthenticationPrincipal AuthMember currentMember,
            @RequestParam(required = false, defaultValue = "10")
            @Min(value = 1, message = "페이지 크기는 1 이상이어야 합니다.")
            @Max(value = 50, message = "페이지 크기는 50 이하여야 합니다.")
            Integer pageSize,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "ALL") NotificationCategory category
    ) {
        Pagination<NotificationResponse.Item> response =
                notificationQueryService.findNotifications(currentMember.getMember().getId(), cursor, pageSize, category);
        return ResponseEntity
                .status(NotificationSuccessCode.NOTIFICATIONS_RETRIEVED.getStatus())
                .body(ApiResponse.success(NotificationSuccessCode.NOTIFICATIONS_RETRIEVED, response));
    }

    @Override
    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<ApiResponse<Void>> markRead(
            @AuthenticationPrincipal AuthMember currentMember,
            @PathVariable @Min(value = 1, message = "알림 ID는 1 이상이어야 합니다.") Long notificationId) {
        notificationReadCommandService.markRead(currentMember.getMember().getId(), notificationId);
        return ResponseEntity.status(NotificationSuccessCode.READ.getStatus())
                .body(ApiResponse.success(NotificationSuccessCode.READ, null));
    }

    @Override
    @PatchMapping("/read-all")
    public ResponseEntity<ApiResponse<NotificationResponse.ReadAll>> markAllRead(
            @AuthenticationPrincipal AuthMember currentMember) {
        var readThrough = notificationReadCommandService.markAllRead(currentMember.getMember().getId());
        return ResponseEntity.status(NotificationSuccessCode.ALL_READ.getStatus())
                .body(ApiResponse.success(NotificationSuccessCode.ALL_READ, new NotificationResponse.ReadAll(readThrough)));
    }

    @Override
    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<NotificationResponse.UnreadCount>> getUnreadCount(
            @AuthenticationPrincipal AuthMember currentMember) {
        long count = notificationQueryService.countUnread(currentMember.getMember().getId());
        return ResponseEntity.status(NotificationSuccessCode.UNREAD_COUNT_RETRIEVED.getStatus())
                .body(ApiResponse.success(NotificationSuccessCode.UNREAD_COUNT_RETRIEVED, new NotificationResponse.UnreadCount(count)));
    }

    @Override
    @GetMapping("/settings")
    public ResponseEntity<ApiResponse<NotificationSettingsResponse>> getSettings(@AuthenticationPrincipal AuthMember currentMember) {
        return ResponseEntity.status(NotificationSuccessCode.SETTINGS_RETRIEVED.getStatus())
                .body(ApiResponse.success(NotificationSuccessCode.SETTINGS_RETRIEVED,
                        notificationSettingsQueryService.getSettings(currentMember.getMember().getId())));
    }

    @Override
    @PatchMapping("/settings")
    public ResponseEntity<ApiResponse<NotificationSettingsResponse>> updateSettings(
            @AuthenticationPrincipal AuthMember currentMember, @Valid @RequestBody NotificationSettingsRequest request) {
        return ResponseEntity.status(NotificationSuccessCode.SETTINGS_UPDATED.getStatus())
                .body(ApiResponse.success(NotificationSuccessCode.SETTINGS_UPDATED,
                        notificationSettingsCommandService.updateSettings(currentMember.getMember().getId(), request)));
    }

    @Override
    @GetMapping(value = "/subscribe", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter subscribe(@AuthenticationPrincipal AuthMember currentMember) {
        Long memberId = currentMember.getMember().getId();
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        notificationEmitterRegistry.save(memberId, emitter);

        emitter.onCompletion(() -> notificationEmitterRegistry.delete(memberId, emitter));
        emitter.onTimeout(() -> notificationEmitterRegistry.delete(memberId, emitter));
        emitter.onError(e -> notificationEmitterRegistry.delete(memberId, emitter));

        try {
            // 연결 직후 최초 1회 전송 — 일부 프록시/브라우저가 헤더만 받고 스트림을 열지 않는 것을 방지
            emitter.send(SseEmitter.event().name("connect").data("connected"));
        } catch (IOException e) {
            log.debug("SSE 연결 확인 전송 실패, memberId={}", memberId, e);
            notificationEmitterRegistry.delete(memberId, emitter);
        }

        return emitter;
    }
}
