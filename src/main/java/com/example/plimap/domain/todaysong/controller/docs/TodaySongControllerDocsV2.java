package com.example.plimap.domain.todaysong.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;
import com.example.plimap.global.apiPayload.ApiResponse;
import com.example.plimap.global.swagger.CommonSwaggerErrorExamples;
import com.example.plimap.global.swagger.ErrorApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.context.request.WebRequest;

@Tag(name = "Today Song V2", description = "오늘의 곡 API V2")
public interface TodaySongControllerDocsV2 {

    @Operation(
            summary = "오늘의 곡 홈 슬롯 조회",
            description = """
                    첫 칸에 표시할 내 활성 곡, 등록 가능 여부, 타인 슬롯을 조회합니다.
                    팔로잉의 활성 곡은 모두 포함합니다. 9개 미만이면 안 읽은 장르 추천, 안 읽은 최근 등록,
                    내가 최근에 읽은 비팔로잉 곡 순으로 타인 슬롯을 최대 9개까지 채웁니다.
                    장르 추천은 공통 장르 수가 많은 순이며, 동점이면 무작위로 뽑습니다.
                    반환 순서는 안 읽은 팔로잉(등록 최신순), 안 읽은 비팔로잉(등록 최신순),
                    읽은 곡(팔로잉과 비팔로잉을 합쳐 최근에 읽은 순)입니다.
                    정렬은 목록 조회 시 적용됩니다. 상세에서 홈으로 돌아오면 앱은 마지막 목록 순서를 유지합니다.
                    타인 슬롯에는 양방향 차단 관계이거나 신고 누적으로 숨겨진 작성자의 곡이 표시되지 않습니다.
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
                    활성 기분 이모지와 검색 키워드를 표시 순서대로 조회합니다.
                    앱은 기분 이름과 키워드로 검색하고 assetUrl의 이미지를 표시합니다.
                    이미지 URL과 키워드가 포함된 목록의 버전을 ETag로도 제공합니다.
                    """,
            parameters = @Parameter(name = "If-None-Match", in = ParameterIn.HEADER,
                    description = "이전에 받은 ETag. 같은 버전이면 304를 반환합니다.",
                    schema = @Schema(type = "string"))
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "기분 이모지 목록 조회 성공",
                    headers = @Header(name = "ETag", description = "목록 버전", schema = @Schema(type = "string"))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "304", description = "기분 이모지 목록 변경 없음",
                    content = @Content, headers = @Header(name = "ETag", schema = @Schema(type = "string"))),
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
    ResponseEntity<ApiResponse<TodaySongResponse.EmojiList>> getMoodEmojis(@Parameter(hidden = true) WebRequest request);

    @Operation(
            summary = "오늘의 곡 등록",
            description = """
                    곡의 시작 위치부터 30초 구간과 기분 이모지를 오늘의 곡으로 등록합니다.
                    selectedVia와 searchKeyword는 둘 다 생략할 수 있습니다.
                    GRID는 검색어 없이 보내고, SEARCH는 앞뒤 공백을 제외한 1~20자의 검색어와 함께 보냅니다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "201",
                    description = "등록 성공"
            ),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "요청 본문, 재생 구간, 기분 이모지·선택 경로·검색어 또는 곡의 재생 정보가 올바르지 않음",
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
            description = """
                    재생 구간, YouTube 영상 ID와 iTunes 곡 ID를 반환합니다. 작성자(isMine=true)에게만
                    reactionSummary(반응자 수와 최초 반응이 가장 최근인 최대 3명)를 제공합니다.
                    타인에게는 myReactionEmojiId만 추가로 제공하며 반응 전에는 null입니다.
                    """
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
            @Parameter(hidden = true) AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") Long todaySongId
    );

    @Operation(summary = "오늘의 곡 읽음 기록", description = """
            본인 또는 타인의 곡 상세가 실제로 화면에 표시되면 호출합니다. 상세를 미리 불러올 때는 호출하지 않습니다.
            같은 곡을 다시 볼 때도 호출합니다. 가장 최근 읽은 시각을 저장합니다.
            곡이 만료됐거나 현재 볼 수 없으면 기록 없이 같은 성공 응답을 반환합니다.
            성공 시 응답 코드는 TODAY_SONG_VIEW_SUCCESS입니다.
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "읽음 요청 처리"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "잘못된 곡 ID",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(name = "COMMON_400_VALIDATION_FAILED",
                                            value = TodaySongSwaggerErrorExamples.ID_VALIDATION_FAILED),
                                    @ExampleObject(name = "COMMON_400_TYPE_MISMATCH",
                                            value = CommonSwaggerErrorExamples.TYPE_MISMATCH)
                            })),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "인증 필요",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "COMMON_401_UNAUTHORIZED",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "정지 계정, 탈퇴 계정 또는 CSRF 검증 실패",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(name = "MEMBER_SUSPENDED", value = TodaySongSwaggerErrorExamples.MEMBER_SUSPENDED),
                                    @ExampleObject(name = "MEMBER_WITHDRAWN", value = TodaySongSwaggerErrorExamples.MEMBER_WITHDRAWN),
                                    @ExampleObject(name = "COMMON_403_FORBIDDEN", value = CommonSwaggerErrorExamples.FORBIDDEN)
                            }))
    })
    ApiResponse<Void> recordView(
            @Parameter(hidden = true) AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") Long todaySongId
    );

    @Operation(summary = "오늘의 곡 반응 전송", description = """
            타인의 활성 곡에 최종 선택한 반응 하나를 저장합니다. 다른 이모지로 교체해도 최초 반응 순서는 유지됩니다.
            같은 이모지를 다시 보내면 변경 없이 성공합니다. 기분 이모지와 별도 목록을 사용합니다.
            성공 시 응답 코드는 TODAY_SONG_REACTED_SUCCESS입니다.
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "잘못된 곡 ID 또는 반응 이모지",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "TODAY_SONG_INVALID_REACTION_EMOJI",
                                    value = TodaySongSwaggerErrorExamples.TODAY_SONG_INVALID_REACTION_EMOJI))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "인증 필요",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "COMMON_401_UNAUTHORIZED",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "본인 곡 반응 또는 CSRF 검증 실패",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = {
                                    @ExampleObject(name = "TODAY_SONG_SELF_REACTION_FORBIDDEN",
                                            value = TodaySongSwaggerErrorExamples.TODAY_SONG_SELF_REACTION_FORBIDDEN),
                                    @ExampleObject(name = "COMMON_403_FORBIDDEN", value = CommonSwaggerErrorExamples.FORBIDDEN)
                            })),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "볼 수 없는 오늘의 곡",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "TODAY_SONG_NOT_FOUND",
                                    value = TodaySongSwaggerErrorExamples.TODAY_SONG_NOT_FOUND))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409", description = "만료된 곡",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "TODAY_SONG_EXPIRED",
                                    value = TodaySongSwaggerErrorExamples.TODAY_SONG_EXPIRED)))
    })
    ApiResponse<TodaySongResponse.MyReaction> react(
            @Parameter(hidden = true) AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") Long todaySongId,
            @Valid @RequestBody TodaySongRequest.Reaction request
    );

    @Operation(summary = "오늘의 곡 반응자 목록 조회", description = """
            작성자만 활성 곡의 반응자를 최초 반응이 오래된 순서로 조회합니다. count는 전체 유효 반응자 수입니다.
            첫 요청은 cursor를 생략하고 다음 요청부터 pagination.nextCursor를 전달합니다. 기본 20명, 최대 100명입니다.
            성공 시 응답 코드는 TODAY_SONG_REACTIONS_RETRIEVED_SUCCESS입니다.
            """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400", description = "잘못된 곡 ID, 커서 또는 조회 개수",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "TODAY_SONG_INVALID_CURSOR",
                                    value = TodaySongSwaggerErrorExamples.TODAY_SONG_INVALID_CURSOR))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "401", description = "인증 필요",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "COMMON_401_UNAUTHORIZED",
                                    value = CommonSwaggerErrorExamples.UNAUTHORIZED))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "403", description = "작성자만 조회 가능",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "TODAY_SONG_REACTIONS_FORBIDDEN",
                                    value = TodaySongSwaggerErrorExamples.TODAY_SONG_REACTIONS_FORBIDDEN))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404", description = "볼 수 없는 오늘의 곡",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(name = "TODAY_SONG_NOT_FOUND",
                                    value = TodaySongSwaggerErrorExamples.TODAY_SONG_NOT_FOUND)))
    })
    ApiResponse<TodaySongResponse.ReactionList> getReactions(
            @Parameter(hidden = true) AuthMember authMember,
            @Positive(message = "오늘의 곡 ID는 양수여야 합니다.") Long todaySongId,
            String cursor,
            @Min(value = 1, message = "조회 개수는 1 이상이어야 합니다.")
            @Max(value = 100, message = "조회 개수는 100 이하여야 합니다.")
            int pageSize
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
