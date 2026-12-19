package com.example.plimap.domain.admin.dto.request;

import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AdminReqDTO {

    private static final String INVALID_DETAIL_MESSAGE = "제재 사유 상세 내용이 카테고리 조건에 맞지 않습니다.";

    private AdminReqDTO() {
    }

    @Schema(name = "AdminPenaltyDecisionRequest")
    public record PenaltyDecision(
            @NotNull(message = "벌점 부여 여부를 입력해주세요.")
            @Schema(description = "벌점 부여 여부(반려 처리만 지원, false 고정)", example = "false")
            Boolean grantPenalty
    ) {
    }

    @Schema(name = "AdminPinSanctionRequest")
    public record PinSanctionDecision(
            @NotNull(message = "제재 사유로 삼을 신고를 선택해주세요.")
            @Schema(description = "제재 사유로 지목할 신고 ID(해당 PIN에 걸린 신고 중 하나)", example = "1")
            Long reportId,

            @NotNull(message = "제재 기간을 선택해주세요.")
            @Schema(description = "제재 기간", example = "THREE_DAYS")
            SuspensionPeriod period
    ) {
    }

    @Schema(name = "AdminMemberSanctionRequest")
    public record MemberSanctionDecision(
            @NotNull(message = "제재 사유 카테고리를 선택해주세요.")
            @Schema(description = "제재 사유 카테고리", example = "ABUSE_OR_HATE_SPEECH")
            ReportCategory category,

            @Schema(description = "제재 사유 상세(카테고리가 OTHER일 때만 입력)", example = "지속적인 혐오 발언")
            String detail,

            @NotNull(message = "제재 기간을 선택해주세요.")
            @Schema(description = "제재 기간", example = "PERMANENT")
            SuspensionPeriod period
    ) {

        @JsonIgnore
        @Schema(hidden = true)
        @AssertTrue(message = INVALID_DETAIL_MESSAGE)
        public boolean isDetailValid() {
            if (category == null) {
                return true;
            }
            if (category == ReportCategory.OTHER) {
                return detail != null && !detail.isBlank();
            }
            return detail == null;
        }
    }

    @Schema(name = "AdminReportDecisionRequest")
    public record ReportDecision(
            @NotNull(message = "벌점 부여 여부를 입력해주세요.")
            @Schema(description = "true = 벌점 부여, false = 문제없음", example = "true")
            Boolean grantPenalty,

            @Schema(description = "벌점 사유 카테고리(벌점일 때 필수). 정지된 회원의 안내 화면에 보입니다.",
                    example = "ABUSE_OR_HATE_SPEECH")
            ReportCategory category,

            @Schema(description = "벌점 사유 상세(category가 OTHER일 때만 입력). 정지된 회원의 안내 화면에 보입니다.",
                    example = "지속적인 혐오 발언")
            String detail,

            @Size(max = 200, message = "처리 메모는 200자 이하로 입력해주세요.")
            @Schema(description = "처리 메모(선택, 200자 이하). 관리자 활동 로그에만 남습니다.", example = "욕설 신고 다수")
            String memo
    ) {

        @JsonIgnore
        @Schema(hidden = true)
        @AssertTrue(message = "벌점을 부여하려면 사유 카테고리를 선택해주세요.")
        public boolean isCategoryValid() {
            return !Boolean.TRUE.equals(grantPenalty) || category != null;
        }

        // 기타(OTHER) 사유만 상세 내용을 받는다(member.last_penalty_detail 제약과 같은 규칙).
        @JsonIgnore
        @Schema(hidden = true)
        @AssertTrue(message = INVALID_DETAIL_MESSAGE)
        public boolean isDetailValid() {
            if (category == ReportCategory.OTHER) {
                return detail != null && !detail.isBlank();
            }
            return detail == null;
        }
    }

    @Schema(name = "AdminMemberInternalRequest")
    public record ChangeInternal(
            @NotNull(message = "내부 계정 여부를 입력해주세요.")
            @Schema(description = "내부 계정 여부(통계·추천 제외용)", example = "true")
            Boolean isInternal
    ) {
    }

    @Schema(name = "AdminRankingExclusionRequest")
    public record RankingExclusion(
            @Size(max = 200, message = "제외 사유는 200자 이하로 입력해주세요.")
            @Schema(description = "제외 사유(선택, 200자 이하). 관리자 활동 로그에도 남습니다.", example = "같은 곡 반복 등록")
            String reason
    ) {
    }

    @Schema(name = "AdminMagazineVisibilityRequest")
    public record MagazineVisibility(
            @NotNull(message = "노출 여부를 입력해주세요.")
            @Schema(description = "홈 매거진 노출 여부", example = "false")
            Boolean visible
    ) {
    }

    @Schema(name = "AdminGenreMappingSaveRequest")
    public record GenreMappingSave(
            @NotBlank(message = "iTunes 장르를 입력해주세요.")
            @Size(max = 100, message = "iTunes 장르는 100자 이하로 입력해주세요.")
            @Schema(description = "iTunes 장르명(primaryGenreName)", example = "R&B/Soul")
            String itunesGenre,

            // 필드를 빠뜨리면 본문 해석 단계에서 400. 명시적인 null만 '매핑 안 함'으로 본다.
            @JsonProperty(required = true)
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "매핑할 플리맵 장르 ID. null이면 '매핑 안 함'. 필드는 반드시 보내야 한다",
                    example = "3", nullable = true)
            Long genreId
    ) {
    }

    @Schema(name = "AdminTrackGenreRequest")
    public record TrackGenre(
            // 필드를 빠뜨리면 본문 해석 단계에서 400. 명시적인 null만 지정 해제로 본다.
            @JsonProperty(required = true)
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "곡에 지정할 플리맵 장르 ID. null이면 지정을 해제하고 매핑 표를 따른다. 필드는 반드시 보내야 한다",
                    example = "3", nullable = true)
            Long genreId
    ) {
    }

    @Schema(name = "AdminTrackYoutubeVideoRequest")
    public record TrackYoutubeVideo(
            @NotBlank(message = "YouTube 영상 ID를 입력해주세요.")
            @Pattern(regexp = "^[A-Za-z0-9_-]{11}$", message = "올바른 YouTube 영상 ID가 아니에요.")
            @Schema(description = "교체할 YouTube 영상 ID(11자)", example = "dQw4w9WgXcQ")
            String youtubeVideoId
    ) {
    }
}
