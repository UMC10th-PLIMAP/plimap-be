package com.example.plimap.domain.admin.controller.docs;

import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.pin.enums.PinReportFilter;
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
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Admin V2", description = "관리자 API (v2)")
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
                responseCode = "403",
                description = "ADMIN 권한이 없는 경우",
                content = @Content(
                        mediaType = "application/json",
                        schema = @Schema(implementation = ErrorApiResponse.class),
                        examples = @ExampleObject(
                                name = "COMMON_403_FORBIDDEN",
                                summary = "관리자 권한 필요",
                                value = CommonSwaggerErrorExamples.FORBIDDEN
                        )
                ))
})
public interface AdminControllerDocsV2 {

    @Operation(
            summary = "신고된 프로필 목록 조회",
            description = """
                    신고가 1건 이상 누적된 회원 프로필을 신고 누적 수(reportCount) 내림차순으로 조회합니다(ADM-04).
                    신고 누적으로 숨겨진 프로필도 그대로 보여 줍니다.
                    각 항목에는 처리 전 신고의 사유(신고ID/카테고리/상세/신고자/신고일) 목록이 함께 포함됩니다.

                    - filter=ALL: 신고가 1건 이상인 모든 프로필
                    - filter=AUTO_HIDDEN: 신고 누적 수가 10회 이상이라 숨겨진 프로필
                    - filter=BELOW_THRESHOLD: 신고 누적 수가 10회 미만인 프로필

                    page는 1 이상, pageSize는 1~100이며 기본 20입니다. 범위를 벗어나면 400을 반환합니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "필터·페이지 요청 값의 타입 또는 범위가 올바르지 않은 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = {
                            @ExampleObject(
                                    name = "COMMON_400_VALIDATION_FAILED",
                                    summary = "페이지 범위 검증 실패",
                                    value = CommonSwaggerErrorExamples.VALIDATION_FAILED
                            ),
                            @ExampleObject(
                                    name = "COMMON_400_TYPE_MISMATCH",
                                    summary = "필터 또는 페이지 타입 오류",
                                    value = CommonSwaggerErrorExamples.TYPE_MISMATCH
                            )
                    }
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.ReportedMemberPage> getReportedMembers(
            @RequestParam(defaultValue = "ALL") PinReportFilter filter,
            @Min(1) @RequestParam(defaultValue = "1") Integer page,
            @Min(1) @Max(100) @RequestParam(defaultValue = "20") Integer pageSize
    );
}
