package com.example.plimap.domain.todaysong.controller;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.todaysong.controller.docs.TodaySongControllerDocsV2;
import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;
import com.example.plimap.domain.todaysong.exception.TodaySongSuccessCode;
import com.example.plimap.domain.todaysong.service.command.TodaySongCommandService;
import com.example.plimap.domain.todaysong.service.query.TodaySongQueryService;
import com.example.plimap.global.apiPayload.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

@RestController
@RequestMapping("/api/v2/today-songs")
@RequiredArgsConstructor
public class TodaySongControllerV2 implements TodaySongControllerDocsV2 {

    private final TodaySongCommandService todaySongCommandService;
    private final TodaySongQueryService todaySongQueryService;

    @Override
    @PostMapping
    public ResponseEntity<ApiResponse<TodaySongResponse.Created>> createTodaySong(
            @AuthenticationPrincipal AuthMember authMember,
            @Valid @RequestBody TodaySongRequest.Create request
    ) {
        TodaySongResponse.Created response = todaySongCommandService.createTodaySong(authMember.getMember().getId(), request);
        return ResponseEntity.status(TodaySongSuccessCode.TODAY_SONG_CREATED.getStatus())
                .body(ApiResponse.success(TodaySongSuccessCode.TODAY_SONG_CREATED, response));
    }

    @Override
    @GetMapping
    public ApiResponse<TodaySongResponse.HomeSlots> getHomeSlots(@AuthenticationPrincipal AuthMember authMember) {
        TodaySongResponse.HomeSlots response = todaySongQueryService.getHomeSlots(authMember.getMember().getId());
        return ApiResponse.success(TodaySongSuccessCode.TODAY_SONG_SLOTS_RETRIEVED, response);
    }

    @Override
    @GetMapping("/emojis")
    public ResponseEntity<ApiResponse<TodaySongResponse.EmojiList>> getMoodEmojis(WebRequest request) {
        TodaySongResponse.EmojiList response = todaySongQueryService.getMoodEmojis();
        String etag = "W/\"" + response.version() + "\"";
        CacheControl cacheControl = CacheControl.noCache().cachePrivate();
        if (request.checkNotModified(etag)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).cacheControl(cacheControl).build();
        }
        return ResponseEntity.ok().eTag(etag).cacheControl(cacheControl)
                .body(ApiResponse.success(TodaySongSuccessCode.TODAY_SONG_EMOJIS_RETRIEVED, response));
    }

    @Override
    @GetMapping("/{todaySongId}")
    public ApiResponse<TodaySongResponse.Detail> getTodaySong(
            @AuthenticationPrincipal AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") @PathVariable("todaySongId") Long todaySongId
    ) {
        return ApiResponse.success(TodaySongSuccessCode.TODAY_SONG_RETRIEVED,
                todaySongQueryService.getTodaySong(authMember.getMember().getId(), todaySongId));
    }

    @Override
    @PostMapping("/{todaySongId}/views")
    public ApiResponse<Void> recordView(
            @AuthenticationPrincipal AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") @PathVariable("todaySongId") Long todaySongId
    ) {
        todaySongCommandService.recordView(authMember.getMember().getId(), todaySongId);
        return ApiResponse.success(TodaySongSuccessCode.TODAY_SONG_VIEW_SUCCESS, null);
    }

    @Override
    @PutMapping("/{todaySongId}/reactions")
    public ApiResponse<TodaySongResponse.MyReaction> react(
            @AuthenticationPrincipal AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") @PathVariable("todaySongId") Long todaySongId,
            @Valid @RequestBody TodaySongRequest.Reaction request
    ) {
        return ApiResponse.success(TodaySongSuccessCode.TODAY_SONG_REACTED_SUCCESS,
                todaySongCommandService.react(authMember.getMember().getId(), todaySongId, request));
    }

    @Override
    @GetMapping("/{todaySongId}/reactions")
    public ApiResponse<TodaySongResponse.ReactionList> getReactions(
            @AuthenticationPrincipal AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") @PathVariable("todaySongId") Long todaySongId,
            @RequestParam(required = false) String cursor,
            @Min(value = 1, message = "조회 개수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "조회 개수는 100 이하여야 합니다.")
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return ApiResponse.success(TodaySongSuccessCode.TODAY_SONG_REACTIONS_RETRIEVED_SUCCESS,
                todaySongQueryService.getReactions(authMember.getMember().getId(), todaySongId, cursor, pageSize));
    }

    @Override
    @PatchMapping("/{todaySongId}/archive")
    public ApiResponse<Void> archiveTodaySong(
            @AuthenticationPrincipal AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") @PathVariable("todaySongId") Long todaySongId
    ) {
        todaySongCommandService.archiveTodaySong(authMember.getMember().getId(), todaySongId);
        return ApiResponse.success(TodaySongSuccessCode.TODAY_SONG_ARCHIVED, null);
    }

    @Override
    @DeleteMapping("/{todaySongId}")
    public ApiResponse<Void> deleteTodaySong(
            @AuthenticationPrincipal AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") @PathVariable("todaySongId") Long todaySongId
    ) {
        todaySongCommandService.deleteTodaySong(authMember.getMember().getId(), todaySongId);
        return ApiResponse.success(TodaySongSuccessCode.TODAY_SONG_DELETED, null);
    }
}
