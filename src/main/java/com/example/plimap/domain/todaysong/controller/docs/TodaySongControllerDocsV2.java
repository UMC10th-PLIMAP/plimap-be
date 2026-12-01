package com.example.plimap.domain.todaysong.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;
import com.example.plimap.global.apiPayload.ApiResponse;
import com.example.plimap.global.swagger.CommonSwaggerErrorExamples;
import com.example.plimap.global.swagger.ErrorApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "Today Song V2", description = "오늘의 곡 API V2")
public interface TodaySongControllerDocsV2 {

    @Operation(
            summary = "오늘의 곡 홈 슬롯 조회",
            description = """
                    내 활성 곡, 등록 가능 여부, 타인 슬롯 최대 9개를 조회합니다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "홈 슬롯 조회 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description = "인증 정보가 없거나 유효하지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "COMMON_401_UNAUTHORIZED",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED
                            )
                    )
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403",
                    description = "정지 또는 탈퇴한 계정",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(name = "MEMBER_SUSPENDED", value = TodaySongSwaggerErrorExamples.MEMBER_SUSPENDED),
                                    @ExampleObject(name = "MEMBER_WITHDRAWN", value = TodaySongSwaggerErrorExamples.MEMBER_WITHDRAWN)
                            }
                    )
            )
    })
    ApiResponse<TodaySongResponse.HomeSlots> getHomeSlots(@Parameter(hidden = true) AuthMember authMember);

    @Operation(
            summary = "오늘의 곡 기분 이모지 목록 조회",
            description = """
                    등록에 사용할 수 있는 기분 이모지와 로그인 회원의 최근 선택 ID를 조회합니다.
                    이모지 목록은 표시 순서로 내려주며, 앱에서 라벨과 키워드로 검색할 수 있습니다.
                    최근 선택은 보관·만료 기록을 포함하고 삭제 기록을 제외합니다.
                    이모지당 가장 최근 등록 시각으로 정렬하여 최대 4개를 반환합니다.
                    등록 기록이 없으면 최근 선택은 빈 배열입니다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "기분 이모지 목록 조회 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description = "인증 정보가 없거나 유효하지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "COMMON_401_UNAUTHORIZED",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED
                            )
                    )
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403",
                    description = "정지 또는 탈퇴한 계정",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(name = "MEMBER_SUSPENDED", value = TodaySongSwaggerErrorExamples.MEMBER_SUSPENDED),
                                    @ExampleObject(name = "MEMBER_WITHDRAWN", value = TodaySongSwaggerErrorExamples.MEMBER_WITHDRAWN)
                            }
                    )
            )
    })
    ApiResponse<TodaySongResponse.EmojiList> getMoodEmojis(@Parameter(hidden = true) AuthMember authMember);

    @Operation(
            summary = "오늘의 곡 등록",
            description = "곡의 시작 위치부터 30초 구간과 기분 이모지를 오늘의 곡으로 등록합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "201",
                    description = "등록 성공"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "요청 본문, 재생 구간, 기분 이모지 또는 선택 곡의 재생 정보가 올바르지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "COMMON_400_VALIDATION_FAILED",
                                            summary = "필수값 누락 또는 잘못된 값",
                                            value = TodaySongSwaggerErrorExamples.CREATE_VALIDATION_FAILED
                                    ),
                                    @ExampleObject(
                                            name = "COMMON_400_MALFORMED_JSON",
                                            summary = "요청 본문 형식 오류",
                                            value = CommonSwaggerErrorExamples.MALFORMED_JSON
                                    ),
                                    @ExampleObject(
                                            name = "TODAY_SONG_INVALID_CLIP",
                                            summary = "30초 재생 구간을 검증할 수 없음",
                                            value = TodaySongSwaggerErrorExamples.TODAY_SONG_INVALID_CLIP
                                    ),
                                    @ExampleObject(
                                            name = "TODAY_SONG_INVALID_MOOD",
                                            summary = "등록할 수 없는 기분 이모지",
                                            value = TodaySongSwaggerErrorExamples.TODAY_SONG_INVALID_MOOD
                                    ),
                                    @ExampleObject(
                                            name = "TRACK_YOUTUBE_VIDEO_ID_NOT_FOUND",
                                            summary = "YouTube 영상 ID가 없음",
                                            value = TodaySongSwaggerErrorExamples.TRACK_YOUTUBE_VIDEO_ID_NOT_FOUND
                                    )
                            }
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description = "인증 정보가 없거나 유효하지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "COMMON_401_UNAUTHORIZED",
                                    summary = "인증 필요",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED
                            )
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403",
                    description = "CSRF 검증 실패",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "COMMON_403_FORBIDDEN",
                                    summary = "CSRF 검증 실패",
                                    value = CommonSwaggerErrorExamples.FORBIDDEN
                            )
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description = "선택 곡 준비 정보 또는 활성 회원이 없음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "TRACK_SELECTED_TRACK_CACHE_NOT_FOUND",
                                            summary = "선택 곡 준비 정보가 만료되었거나 없음",
                                            value = TodaySongSwaggerErrorExamples.TRACK_SELECTED_TRACK_CACHE_NOT_FOUND
                                    ),
                                    @ExampleObject(
                                            name = "MEMBER_NOT_FOUND",
                                            summary = "활성 회원을 찾을 수 없음",
                                            value = TodaySongSwaggerErrorExamples.MEMBER_NOT_FOUND
                                    )
                            }
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409",
                    description = "활성 곡이 있거나 오늘(KST) 보관한 곡이 있음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "TODAY_SONG_REGISTRATION_CONFLICT",
                                    summary = "오늘의 곡 등록 제한",
                                    value = TodaySongSwaggerErrorExamples.TODAY_SONG_REGISTRATION_CONFLICT
                            )
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "500",
                    description = "선택 곡 캐시 처리 실패",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "TRACK_CACHE_ERROR",
                                            summary = "곡 캐시 처리 오류",
                                            value = TodaySongSwaggerErrorExamples.TRACK_CACHE_ERROR
                                    ),
                                    @ExampleObject(
                                            name = "TRACK_SELECTED_TRACK_CACHE_READER_NOT_AVAILABLE",
                                            summary = "선택 곡 캐시 조회 기능 사용 불가",
                                            value = TodaySongSwaggerErrorExamples.TRACK_SELECTED_TRACK_CACHE_READER_NOT_AVAILABLE
                                    ),
                                    @ExampleObject(
                                            name = "TRACK_SELECTED_TRACK_CACHE_INVALID",
                                            summary = "선택 곡 캐시 데이터 오류",
                                            value = TodaySongSwaggerErrorExamples.TRACK_SELECTED_TRACK_CACHE_INVALID
                                    )
                            }
                    ))
    })
    ResponseEntity<ApiResponse<TodaySongResponse.Created>> createTodaySong(
            @Parameter(hidden = true) AuthMember authMember,
            @Valid @RequestBody TodaySongRequest.Create request
    );

    @Operation(
            summary = "오늘의 곡 상세 조회",
            description = "재생에 필요한 YouTube 영상 ID와 시작 위치, 실패 보고에 필요한 iTunes 곡 ID를 반환합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "상세 조회 성공"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "오늘의 곡 ID가 올바르지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "COMMON_400_VALIDATION_FAILED",
                                            summary = "오늘의 곡 ID가 양수가 아님",
                                            value = TodaySongSwaggerErrorExamples.ID_VALIDATION_FAILED
                                    ),
                                    @ExampleObject(
                                            name = "COMMON_400_TYPE_MISMATCH",
                                            summary = "오늘의 곡 ID가 숫자가 아님",
                                            value = CommonSwaggerErrorExamples.TYPE_MISMATCH
                                    )
                            }
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description = "인증 정보가 없거나 유효하지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "COMMON_401_UNAUTHORIZED",
                                    summary = "인증 필요",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED
                            )
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description = "볼 수 없는 오늘의 곡",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "TODAY_SONG_NOT_FOUND",
                                    summary = "존재하지 않거나 만료·보관·삭제된 오늘의 곡",
                                    value = TodaySongSwaggerErrorExamples.TODAY_SONG_NOT_FOUND
                            )
                    ))
    })
    ApiResponse<TodaySongResponse.Detail> getTodaySong(
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") Long todaySongId
    );

    @Operation(
            summary = "오늘의 곡 보관",
            description = "작성자가 활성 곡을 보관합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "보관 성공"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "오늘의 곡 ID가 올바르지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "COMMON_400_VALIDATION_FAILED",
                                            summary = "오늘의 곡 ID가 양수가 아님",
                                            value = TodaySongSwaggerErrorExamples.ID_VALIDATION_FAILED
                                    ),
                                    @ExampleObject(
                                            name = "COMMON_400_TYPE_MISMATCH",
                                            summary = "오늘의 곡 ID가 숫자가 아님",
                                            value = CommonSwaggerErrorExamples.TYPE_MISMATCH
                                    )
                            }
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description = "인증 정보가 없거나 유효하지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "COMMON_401_UNAUTHORIZED",
                                    summary = "인증 필요",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED
                            )
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403",
                    description = "스토리 변경 권한 없음 또는 CSRF 검증 실패",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "TODAY_SONG_FORBIDDEN",
                                            summary = "작성자가 아님",
                                            value = TodaySongSwaggerErrorExamples.TODAY_SONG_FORBIDDEN
                                    ),
                                    @ExampleObject(
                                            name = "COMMON_403_FORBIDDEN",
                                            summary = "CSRF 검증 실패",
                                            value = CommonSwaggerErrorExamples.FORBIDDEN
                                    )
                            }
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description = "활성 오늘의 곡 또는 회원이 없음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "TODAY_SONG_NOT_FOUND",
                                            summary = "존재하지 않거나 만료·보관·삭제된 오늘의 곡",
                                            value = TodaySongSwaggerErrorExamples.TODAY_SONG_NOT_FOUND
                                    ),
                                    @ExampleObject(
                                            name = "MEMBER_NOT_FOUND",
                                            summary = "활성 회원을 찾을 수 없음",
                                            value = TodaySongSwaggerErrorExamples.MEMBER_NOT_FOUND
                                    )
                            }
                    ))
    })
    ApiResponse<Void> archiveTodaySong(
            @Parameter(hidden = true) AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") Long todaySongId
    );

    @Operation(
            summary = "오늘의 곡 삭제",
            description = "작성자가 활성 곡을 삭제합니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "삭제 성공"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "오늘의 곡 ID가 올바르지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "COMMON_400_VALIDATION_FAILED",
                                            summary = "오늘의 곡 ID가 양수가 아님",
                                            value = TodaySongSwaggerErrorExamples.ID_VALIDATION_FAILED
                                    ),
                                    @ExampleObject(
                                            name = "COMMON_400_TYPE_MISMATCH",
                                            summary = "오늘의 곡 ID가 숫자가 아님",
                                            value = CommonSwaggerErrorExamples.TYPE_MISMATCH
                                    )
                            }
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401",
                    description = "인증 정보가 없거나 유효하지 않음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "COMMON_401_UNAUTHORIZED",
                                    summary = "인증 필요",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED
                            )
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403",
                    description = "스토리 변경 권한 없음 또는 CSRF 검증 실패",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "TODAY_SONG_FORBIDDEN",
                                            summary = "작성자가 아님",
                                            value = TodaySongSwaggerErrorExamples.TODAY_SONG_FORBIDDEN
                                    ),
                                    @ExampleObject(
                                            name = "COMMON_403_FORBIDDEN",
                                            summary = "CSRF 검증 실패",
                                            value = CommonSwaggerErrorExamples.FORBIDDEN
                                    )
                            }
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description = "활성 오늘의 곡 또는 회원이 없음",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "TODAY_SONG_NOT_FOUND",
                                            summary = "존재하지 않거나 만료·보관·삭제된 오늘의 곡",
                                            value = TodaySongSwaggerErrorExamples.TODAY_SONG_NOT_FOUND
                                    ),
                                    @ExampleObject(
                                            name = "MEMBER_NOT_FOUND",
                                            summary = "활성 회원을 찾을 수 없음",
                                            value = TodaySongSwaggerErrorExamples.MEMBER_NOT_FOUND
                                    )
                            }
                    ))
    })
    ApiResponse<Void> deleteTodaySong(
            @Parameter(hidden = true) AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") Long todaySongId
    );
}
