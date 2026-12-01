package com.example.plimap.domain.member.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.member.dto.Pagination;
import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.global.apiPayload.ApiResponse;
import com.example.plimap.global.swagger.CommonSwaggerErrorExamples;
import com.example.plimap.global.swagger.ErrorApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Member V2", description = "회원 API V2")
public interface MemberControllerDocsV2 {

    @Operation(
            summary = "플러 추천",
            description = "추천 플러 목록을 조회한다."
    )
    @ApiResponses({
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
    public  ApiResponse<Pagination<MemberResponse.MemberRecommend>> getRecommendMembers(
            @AuthenticationPrincipal AuthMember authMember,
            @Min(1) @RequestParam(required = false, defaultValue = "2") Integer pageSize,
            @RequestParam(required = false) String cursor
    );

    @Operation(
            summary = "회원 차단",
            description = """
                    경로의 memberId에 해당하는 회원을 차단합니다. 차단하면 서로의 팔로우(양방향)와 서로의 핀에 누른 좋아요가 삭제되고,
                    이후 서로의 핀·프로필·알림이 보이지 않고 서로 팔로우할 수 없습니다. 상대에게 알림은 가지 않습니다. 자기 자신은 차단할 수 없습니다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "400",
                    description = "자기 자신을 차단하려는 경우",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "MEMBER_CANNOT_BLOCK_SELF",
                                    summary = "자기 자신 차단",
                                    value = MemberSwaggerErrorExamples.CANNOT_BLOCK_SELF
                            )
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description = "차단 대상 회원을 찾을 수 없는 경우",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "MEMBER_NOT_FOUND",
                                    summary = "회원 없음",
                                    value = MemberSwaggerErrorExamples.MEMBER_NOT_FOUND
                            )
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "409",
                    description = "이미 차단한 회원인 경우",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "MEMBER_ALREADY_BLOCKED",
                                    summary = "이미 차단함",
                                    value = MemberSwaggerErrorExamples.ALREADY_BLOCKED
                            )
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
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "요청 성공")
    })
    ApiResponse<Void> block(AuthMember authMember, Long memberId);

    @Operation(
            summary = "회원 차단 해제",
            description = "차단 기록만 삭제합니다. 신고로 생긴 차단도 해제할 수 있으며, 차단할 때 삭제된 팔로우·좋아요는 복원되지 않습니다."
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "404",
                    description = "차단하지 않은 회원인 경우",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorApiResponse.class),
                            examples = @ExampleObject(
                                    name = "MEMBER_NOT_BLOCKED",
                                    summary = "차단 관계 없음",
                                    value = MemberSwaggerErrorExamples.NOT_BLOCKED
                            )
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
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "요청 성공")
    })
    ApiResponse<Void> unblock(AuthMember authMember, Long memberId);

    @Operation(
            summary = "내 차단 목록 조회",
            description = """
                    내가 차단한 회원(직접 차단 + 신고로 자동 차단)을 닉네임 순으로 반환합니다.
                    정렬: 한글(가나다) → 영문(ABC) → 숫자·기호. 나를 차단한 회원은 포함하지 않습니다.
                    """
    )
    @ApiResponses({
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
                    )),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(
                    responseCode = "200",
                    description = "요청 성공")
    })
    ApiResponse<List<MemberResponse.BlockedItem>> getBlockedMembers(AuthMember authMember);
}
