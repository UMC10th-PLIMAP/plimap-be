package com.example.plimap.domain.admin.controller.docs;

import com.example.plimap.domain.admin.dto.request.AdminReqDTO;
import com.example.plimap.domain.admin.dto.response.AdminResponse;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.WeeklyRankingOverview;
import com.example.plimap.domain.member.enums.MemberStatus;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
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

    @Operation(
            summary = "핀 신고 처리",
            description = """
                    신고된 핀을 '문제없음' 또는 '벌점 부여'로 처리합니다(ADM-03). 신고 건수와 관계없이 처리할 수 있습니다.

                    - grantPenalty=false(문제없음): 핀 신고 누적을 0으로 되돌리고 처리 전 신고를 처리 완료로 바꿉니다.
                      핀과 작성자는 바뀌지 않으며 result는 null입니다.
                    - grantPenalty=true(벌점): 핀을 삭제하고(그 핀의 신고도 함께 삭제) 작성자에게 벌점 1점을 줍니다.
                      category는 필수이며 정지된 회원의 안내 화면에 사유로 보입니다.
                      category가 OTHER면 detail(상세 사유)이 필수이고, 그 외 카테고리는 detail을 보내지 않습니다.
                      정지 기간은 벌점으로 정해집니다: 1점 1일, 2점 3일, 3점 5일 정지, 4점 자동 탈퇴.
                      result에 처리 후 작성자 벌점·상태·정지 해제 일시를 담습니다. 자동 탈퇴면 authorStatus는 WITHDRAWN입니다.

                    memo(선택, 200자)는 관리자 활동 로그에 남고, 벌점을 준 경우 벌점 이력(회원 상세 penaltyHistory[].memo)에도 남습니다.
                    같은 핀에 동시에 벌점을 부여하면 먼저 끝난 처리만 반영되고, 나중 요청은 404입니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "grantPenalty 누락, 벌점인데 category 누락, OTHER인데 detail 누락(또는 OTHER가 아닌데 detail 입력), memo 200자 초과",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "COMMON_400_VALIDATION_FAILED",
                            summary = "요청 검증 실패",
                            value = CommonSwaggerErrorExamples.VALIDATION_FAILED
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "핀이 없거나 이미 삭제된 경우(다른 관리자가 먼저 처리했거나 작성자가 삭제)",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "PIN_NOT_FOUND",
                            summary = "핀 없음",
                            value = AdminSwaggerErrorExamples.PIN_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.PinReportResult> processPinReport(
            AuthMember authMember,
            @PathVariable Long pinId,
            @RequestBody @Valid AdminReqDTO.ReportDecision request
    );

    @Operation(
            summary = "프로필 신고 처리",
            description = """
                    신고된 프로필을 '문제없음' 또는 '벌점 부여'로 처리합니다(ADM-04).

                    - grantPenalty=false(문제없음): 회원 신고 누적을 0으로 되돌리고 처리 전 신고를 처리 완료로 바꿉니다.
                      프로필은 그대로이며 result는 null입니다.
                    - grantPenalty=true(벌점): 신고 사유와 관계없이 프로필 사진·자기소개를 삭제하고
                      닉네임을 '수식어 + 동물'(예: 착한뱁새)로 바꾼 뒤 벌점 1점을 줍니다. 정지가 풀려도 복구하지 않습니다.
                      category는 필수이며 정지된 회원의 안내 화면에 사유로 보입니다.
                      category가 OTHER면 detail(상세 사유)이 필수이고, 그 외 카테고리는 detail을 보내지 않습니다.
                      정지 기간은 벌점으로 정해집니다: 1점 1일, 2점 3일, 3점 5일 정지, 4점 자동 탈퇴.
                      result에 새 닉네임과 처리 후 벌점·상태·정지 해제 일시를 담습니다. 자동 탈퇴면 status는 WITHDRAWN입니다.

                    memo(선택, 200자)는 관리자 활동 로그에 남고, 벌점을 준 경우 벌점 이력(회원 상세 penaltyHistory[].memo)에도 남습니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "grantPenalty 누락, 벌점인데 category 누락, OTHER인데 detail 누락(또는 OTHER가 아닌데 detail 입력), memo 200자 초과",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "COMMON_400_VALIDATION_FAILED",
                            summary = "요청 검증 실패",
                            value = CommonSwaggerErrorExamples.VALIDATION_FAILED
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "회원이 없거나 이미 탈퇴한 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "MEMBER_NOT_FOUND",
                            summary = "회원 없음",
                            value = AdminSwaggerErrorExamples.MEMBER_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "500",
            description = "벌점 닉네임 조합(760개)이 모두 사용 중인 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "MEMBER_PENALTY_NICKNAME_POOL_EXHAUSTED",
                            summary = "벌점 닉네임 소진",
                            value = AdminSwaggerErrorExamples.PENALTY_NICKNAME_POOL_EXHAUSTED
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.ProfileReportResult> processProfileReport(
            AuthMember authMember,
            @PathVariable Long memberId,
            @RequestBody @Valid AdminReqDTO.ReportDecision request
    );

    @Operation(
            summary = "회원 목록 조회",
            description = """
                    회원을 가입일 내림차순으로 조회합니다(ADM-05). 탈퇴 회원은 조회되지 않습니다.

                    - query: 닉네임·이름·이메일 부분 일치(대소문자 무시)
                    - status: ACTIVE / SUSPENDED (생략하면 전체)
                    - provider: KAKAO / GOOGLE / APPLE (생략하면 전체)
                    - includeInternal: 내부 계정 포함 여부(기본 false)

                    이메일은 마스킹해서 내려 줍니다(예: hy***@gmail.com). 원문은 이메일 원문 조회 API를 씁니다.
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
                                    summary = "상태·가입 경로 또는 페이지 타입 오류",
                                    value = CommonSwaggerErrorExamples.TYPE_MISMATCH
                            )
                    }
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.MemberListPage> searchMembers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) MemberStatus status,
            @RequestParam(required = false) AuthProvider provider,
            @RequestParam(defaultValue = "false") boolean includeInternal,
            @Min(1) @RequestParam(defaultValue = "1") Integer page,
            @Min(1) @Max(100) @RequestParam(defaultValue = "20") Integer pageSize
    );

    @Operation(
            summary = "내부 계정 지정·해제",
            description = """
                    운영·테스트용 내부 계정을 지정하거나 해제합니다(ADM-05). 내부 계정은 회원 목록에서 기본으로 빠지고,
                    이후 통계·추천에서도 제외할 예정입니다. 변경은 관리자 활동 로그에 남습니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "isInternal 누락",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "COMMON_400_VALIDATION_FAILED",
                            summary = "요청 검증 실패",
                            value = CommonSwaggerErrorExamples.VALIDATION_FAILED
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "회원이 없거나 탈퇴한 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "MEMBER_NOT_FOUND",
                            summary = "회원 없음",
                            value = AdminSwaggerErrorExamples.MEMBER_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.MemberInternal> changeMemberInternal(
            AuthMember authMember,
            @PathVariable Long memberId,
            @RequestBody @Valid AdminReqDTO.ChangeInternal request
    );

    @Operation(
            summary = "회원 상세 조회",
            description = """
                    회원 상세를 조회합니다(ADM-05). 이메일은 마스킹해서 주고, 원문은 이메일 원문 조회 API로 봅니다.
                    - 기본 정보: 프로필 사진, 닉네임, 자기소개, 장르, 가입 경로, 가입일, 최근 접속일, 내부 계정 여부
                    - 활동: 등록 핀 수, 팔로워·팔로잉 수
                    - 벌점 이력(penaltyHistory): 전체 이력 최신순. sanction은 SUSPEND_1D / SUSPEND_3D / SUSPEND_5D / AUTO_WITHDRAW / PERMANENT_WITHDRAW(v1 영구 제재)
                    - 받은 신고(reportSummary): 핀·프로필 신고 수. pending은 처리 전, resolved는 처리 완료
                    lastActiveAt은 로그인·토큰 재발급 때 갱신하며, 그 뒤로 접속하지 않은 기존 회원은 null입니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "회원이 없거나 탈퇴한 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "MEMBER_NOT_FOUND",
                            summary = "회원 없음",
                            value = AdminSwaggerErrorExamples.MEMBER_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.MemberDetailV2> getMemberDetail(@PathVariable Long memberId);

    @Operation(
            summary = "회원 이메일 원문 조회",
            description = """
                    회원 이메일 원문을 조회합니다(ADM-05). 열람할 때마다 관리자 활동 로그에 기록합니다(원문은 기록하지 않음).
                    소셜 계정에 이메일이 없으면 email은 null입니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "회원이 없거나 탈퇴한 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "MEMBER_NOT_FOUND",
                            summary = "회원 없음",
                            value = AdminSwaggerErrorExamples.MEMBER_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.MemberEmail> getMemberEmail(
            AuthMember authMember,
            @PathVariable Long memberId
    );

    @Operation(
            summary = "관리자 활동 로그 조회",
            description = """
                    관리자 활동 로그를 최신순으로 조회합니다(ADM-08). 로그는 조회만 할 수 있고 수정·삭제할 수 없습니다.

                    - from, to: 조회 기간(KST 날짜, yyyy-MM-dd, 양 끝 포함). to를 생략하면 오늘, from을 생략하면 to까지 최근 30일
                    - adminId: 처리한 관리자 회원 ID
                    - action: 액션 종류(PIN_REPORT_DISMISS, PIN_PENALTY, PROFILE_REPORT_DISMISS, PROFILE_PENALTY,
                      NICKNAME_REGENERATE, MEMBER_INTERNAL_CHANGE, MEMBER_EMAIL_VIEW, ADMIN_LOGIN)
                    - targetMemberId: 대상 회원 ID(핀 제재는 작성자 ID로 찾습니다)

                    응답의 from·to는 실제로 적용한 기간입니다. adminNickname은 관리자 계정이 지워졌으면 null입니다.
                    page는 1 이상, pageSize는 1~100이며 기본 50입니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "조회 기간이 1년을 넘거나 시작일이 종료일보다 늦은 경우, 또는 필터·페이지 값이 올바르지 않은 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = {
                            @ExampleObject(
                                    name = "ADMIN_INVALID_ACTION_LOG_PERIOD",
                                    summary = "조회 기간 오류",
                                    value = AdminSwaggerErrorExamples.INVALID_ACTION_LOG_PERIOD
                            ),
                            @ExampleObject(
                                    name = "COMMON_400_VALIDATION_FAILED",
                                    summary = "페이지 범위 검증 실패",
                                    value = CommonSwaggerErrorExamples.VALIDATION_FAILED
                            ),
                            @ExampleObject(
                                    name = "COMMON_400_TYPE_MISMATCH",
                                    summary = "날짜·액션 또는 페이지 타입 오류",
                                    value = CommonSwaggerErrorExamples.TYPE_MISMATCH
                            )
                    }
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.ActionLogPage> searchActionLogs(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Long adminId,
            @RequestParam(required = false) AdminAction action,
            @RequestParam(required = false) Long targetMemberId,
            @Min(1) @RequestParam(defaultValue = "1") Integer page,
            @Min(1) @Max(100) @RequestParam(defaultValue = "50") Integer pageSize
    );

    @Operation(
            summary = "관리자 대시보드 조회",
            description = """
                    대시보드 지표를 조회합니다(ADM-01). 날짜 기준은 KST 00:00입니다.

                    - pendingReports: 신고가 쌓인 핀·프로필 수(신고 목록 전체 필터 결과 수와 같음)
                    - autoHidden: 그중 신고 10회 이상으로 자동 숨김된 수(신고 목록 자동 숨김 필터 결과 수와 같음)
                    - members.total / todayJoined: 실사용자 수와 오늘 가입 수
                    - pins.today / daily: 오늘 핀 등록 수, 오늘을 포함한 최근 7일 일별 등록 수(오래된 날부터, 없는 날은 0)
                    - suspendedNow: 지금 정지 중인 회원 수
                    - withdrawnThisMonth.voluntary / penalty: 이번 달 자발적·벌점 탈퇴 수
                    - generatedAt: 집계 시각

                    회원·핀·정지·탈퇴 지표는 내부 계정(is_internal)과 관리자 계정을 뺍니다. 핀 등록 수는 삭제된 핀도 그날 등록으로 셉니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.Dashboard> getDashboard();

    @Operation(
            summary = "주간 랭킹 현황 조회",
            description = """
                    홈 '이번 주 많이 꽂힌 곡'의 현재 스냅샷과 랭킹 제외 곡을 조회합니다(ADM-06).
                    - baseDate / aggregatedAt: 현재 스냅샷 기준일과 마지막 집계 시각. baseDate는 집계한 마지막 날(배치 실행일의 전날, KST)입니다. 매일 0시 배치가 정상이면 baseDate는 어제(KST)이고, 그보다 이전이면 오늘 배치가 아직 돌지 않았거나 실패한 것입니다.
                    - tracks: 순위 오름차순. excluded가 true인 곡은 이미 제외했지만 다음 배치 전이라 남아 있는 곡입니다.
                    - excludedTracks: 제외 곡(최근 제외순)
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<WeeklyRankingOverview> getWeeklyRanking();

    @Operation(
            summary = "주간 랭킹 곡 제외",
            description = """
                    어뷰징 대응으로 곡을 주간 랭킹에서 제외합니다(ADM-06). 다음 00시 배치부터 집계에서 빠지고,
                    현재 스냅샷은 다시 만들지 않습니다. 이미 제외된 곡이면 아무것도 바꾸지 않고 성공을 반환합니다.
                    요청 본문(사유)은 생략할 수 있습니다. 제외는 관리자 활동 로그에 남습니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "사유가 200자를 넘는 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "COMMON_400_VALIDATION_FAILED",
                            summary = "요청 검증 실패",
                            value = CommonSwaggerErrorExamples.VALIDATION_FAILED
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "곡이 없는 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "HOME_RANKING_TRACK_NOT_FOUND",
                            summary = "곡 없음",
                            value = AdminSwaggerErrorExamples.RANKING_TRACK_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<Void> excludeRankingTrack(
            AuthMember authMember,
            @PathVariable Long trackId,
            @RequestBody(required = false) @Valid AdminReqDTO.RankingExclusion request
    );

    @Operation(
            summary = "주간 랭킹 곡 제외 해제",
            description = """
                    곡의 주간 랭킹 제외를 해제합니다(ADM-06). 다음 00시 배치부터 다시 집계합니다.
                    제외되지 않은 곡이면 아무것도 바꾸지 않고 성공을 반환합니다. 해제는 관리자 활동 로그에 남습니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<Void> includeRankingTrack(
            AuthMember authMember,
            @PathVariable Long trackId
    );

    @Operation(
            summary = "매거진 게시물 조회",
            description = """
                    홈 매거진(HM-05)에 쓰는 plimap_magazine 인스타그램 게시물과 마지막 동기화 결과를 조회합니다(ADM-06).
                    - posts: 게시일 최신순. slot은 홈과 같은 기준(NEW: 7일 이내 최신, POPULAR: 30일 이내 좋아요 1위, STORY: 30일 지난 글 재추천)으로 배정한 값이며, 배정되지 않았으면 null입니다. PICK은 홈 조회마다 랜덤이라 표시하지 않습니다.
                    - captionValid가 false면 캡션에 문구가 없어 title이 null이며 홈에서 제외됩니다. visible은 그대로이고, 캡션을 고치면 다음 동기화 때 다시 노출됩니다.
                    - sync: 마지막 동기화 시도 시각과 결과(SUCCESS / FAILED). 한 번도 동기화하지 않았으면 둘 다 null입니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<MagazineOverview> getMagazine();

    @Operation(
            summary = "매거진 게시물 상세 조회",
            description = """
                    매거진 게시물의 본문, 카드뉴스 사진 전체, 해시태그를 조회합니다(ADM-06). 응답은 앱의 게시물 상세(HM-05-01)와 같고, 숨긴 게시물도 조회합니다.
                    인스타그램은 사진별 캡션을 제공하지 않으므로 글은 게시물 단위(body)입니다. 카드뉴스에 섞인 영상 칸은 뺍니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "게시물이 없는 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "HOME_MAGAZINE_POST_NOT_FOUND",
                            summary = "게시물 없음",
                            value = AdminSwaggerErrorExamples.MAGAZINE_POST_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<MagazineDetail> getMagazineDetail(@PathVariable Long postId);

    @Operation(
            summary = "매거진 노출 변경",
            description = """
                    게시물의 홈 매거진 노출 여부를 바꿉니다(ADM-06). 슬롯은 노출 게시물 기준으로 다시 계산됩니다.
                    이미 같은 값이면 아무것도 바꾸지 않고 성공을 반환합니다. 변경은 관리자 활동 로그에 남습니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "visible이 없는 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "COMMON_400_VALIDATION_FAILED",
                            summary = "요청 검증 실패",
                            value = CommonSwaggerErrorExamples.VALIDATION_FAILED
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "게시물이 없는 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "HOME_MAGAZINE_POST_NOT_FOUND",
                            summary = "게시물 없음",
                            value = AdminSwaggerErrorExamples.MAGAZINE_POST_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<Void> updateMagazineVisible(
            AuthMember authMember,
            @PathVariable Long postId,
            @RequestBody @Valid AdminReqDTO.MagazineVisibility request
    );

    @Operation(
            summary = "매거진 수동 동기화",
            description = """
                    인스타그램 게시물을 지금 다시 불러옵니다(ADM-06). 새 게시물은 노출 ON으로 추가하고, 기존 게시물의 노출 여부는 유지하며,
                    인스타그램에서 지운 게시물은 지웁니다. 썸네일 저장에 실패한 새 게시물은 등록하지 않고 다음 동기화 때 다시 시도합니다. 응답은 매거진 게시물 조회와 같은 형태입니다.
                    인스타그램 호출이 실패해도 200이며, 기존 게시물은 그대로 두고 sync.status = FAILED로 알려 줍니다(토큰·계정 설정 확인 필요).
                    실행은 성공·실패 모두 관리자 활동 로그에 남습니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<MagazineOverview> syncMagazine(AuthMember authMember);

    @Operation(
            summary = "장르 매핑 조회",
            description = """
                    iTunes 장르 → 플리맵 장르 매핑 표를 조회합니다(ADM-07).
                    - genres: 선택할 수 있는 플리맵 장르(프로필 장르 선택지와 같음)
                    - mappings: 정한 매핑. genre가 null이면 '매핑 안 함'으로 정한 장르입니다.
                    - unmappedGenres: 곡에는 있지만 아직 정하지 않은 iTunes 장르
                    두 목록 모두 곡 수 많은 순입니다. 곡 수는 iTunes 장르가 저장된 곡만 셉니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.GenreMappings> getGenreMappings();

    @Operation(
            summary = "장르 매핑 저장",
            description = """
                    iTunes 장르의 매핑을 저장합니다(ADM-07). 이미 있으면 덮어씁니다. genreId가 null이면 '매핑 안 함'입니다.
                    genreId 필드는 반드시 보내야 합니다. 빠뜨리면 기존 매핑을 덮지 않고 400을 줍니다.
                    iTunes 장르명에 '/'가 들어가는 경우(R&B/Soul 등)가 있어 경로가 아닌 본문으로 받습니다.
                    바꾼 매핑은 이후 조회·배치부터 반영됩니다. 변경은 관리자 활동 로그에 남습니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "iTunes 장르 누락·100자 초과, genreId 필드 누락, 또는 선택지에 없는 장르",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "ADMIN_INVALID_GENRE",
                            summary = "선택할 수 없는 장르",
                            value = AdminSwaggerErrorExamples.INVALID_GENRE
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<Void> saveGenreMapping(
            AuthMember authMember,
            @RequestBody @Valid AdminReqDTO.GenreMappingSave request
    );

    @Operation(
            summary = "곡 상세 조회",
            description = """
                    곡 관리 화면의 곡 상세를 조회합니다(ADM-07). 최종 장르(resolvedGenre)는
                    곡 단위 지정 → 매핑 표 → 없음 순으로 정합니다. 지정·매핑한 장르가 비활성화됐으면 건너뜁니다(지정 값은 genreOverride에 남습니다).
                    iTunes 정보는 저장을 시작하기 전에 만든 곡이면 다음 핀 등록 전까지 비어 있습니다(itunesTrackIds는 빈 목록, itunesGenre는 null).
                    싱글판·앨범판처럼 다른 iTunes 곡이 같은 영상으로 한 곡이 되면 itunesTrackIds에 모두 담깁니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "곡이 없는 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "TRACK_NOT_FOUND",
                            summary = "곡 없음",
                            value = AdminSwaggerErrorExamples.TRACK_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<AdminResponse.TrackDetail> getTrackDetail(@PathVariable Long trackId);

    @Operation(
            summary = "곡 장르 지정·해제",
            description = """
                    곡 단위로 장르를 지정합니다(ADM-07). 매핑 표보다 우선합니다. genreId가 null이면 지정을 해제하고 매핑 표를 따릅니다.
                    genreId 필드는 반드시 보내야 합니다. 빠뜨리면(예: 빈 본문 {}) 지정을 해제하지 않고 400을 줍니다.
                    변경은 관리자 활동 로그에 남습니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "genreId 필드 누락, 또는 선택지에 없는 장르",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "ADMIN_INVALID_GENRE",
                            summary = "선택할 수 없는 장르",
                            value = AdminSwaggerErrorExamples.INVALID_GENRE
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "곡이 없는 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "TRACK_NOT_FOUND",
                            summary = "곡 없음",
                            value = AdminSwaggerErrorExamples.TRACK_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<Void> overrideTrackGenre(
            AuthMember authMember,
            @PathVariable Long trackId,
            @RequestBody @Valid AdminReqDTO.TrackGenre request
    );

    @Operation(
            summary = "곡 YouTube 영상 교체",
            description = """
                    곡의 YouTube 영상을 바꿉니다(ADM-07). 기존 핀의 클립 시작점은 그대로 둡니다.
                    교체 뒤 같은 iTunes 곡을 고르면 YouTube를 다시 검색하지 않고 교체한 영상을 씁니다(iTunes 곡 ID가 연결된 곡만).
                    교체 전 영상으로 남은 선택·재생 실패 캐시는 재생 준비에서 무시하고, 재생 실패 캐시는 커밋 후 지웁니다.
                    캐시 삭제가 실패해도 교체는 성공으로 둡니다. 다시 지우려면 재생 실패 캐시 초기화를 부릅니다.
                    같은 곡을 동시에 바꾸면 차례로 처리합니다. 같은 영상이면 아무것도 바꾸지 않습니다. 변경은 관리자 활동 로그에 남습니다.
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "영상 ID 형식 오류(11자 영문·숫자·-·_)",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "COMMON_400_VALIDATION_FAILED",
                            summary = "요청 검증 실패",
                            value = CommonSwaggerErrorExamples.VALIDATION_FAILED
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "곡이 없는 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "TRACK_NOT_FOUND",
                            summary = "곡 없음",
                            value = AdminSwaggerErrorExamples.TRACK_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "409",
            description = "다른 곡이 이미 쓰는 영상",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "TRACK_YOUTUBE_VIDEO_ALREADY_USED",
                            summary = "영상 중복",
                            value = AdminSwaggerErrorExamples.YOUTUBE_VIDEO_ALREADY_USED
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<Void> changeTrackYoutubeVideo(
            AuthMember authMember,
            @PathVariable Long trackId,
            @RequestBody @Valid AdminReqDTO.TrackYoutubeVideo request
    );

    @Operation(
            summary = "곡 재생 실패 캐시 초기화",
            description = """
                    곡의 재생 실패 캐시(24시간)를 지워 바로 다시 고를 수 있게 합니다(ADM-07).
                    곡에 연결된 모든 iTunes 곡 ID의 캐시를 지웁니다(교체 전 영상의 실패 포함). 연결된 ID가 없거나 캐시가 없으면 아무것도 바꾸지 않고 성공을 반환합니다.
                    캐시가 있으면 활동 로그를 남긴 뒤 커밋 후 지웁니다(로그 없이 지워지는 일이 없습니다).
                    """
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "곡이 없는 경우",
            content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = ErrorApiResponse.class),
                    examples = @ExampleObject(
                            name = "TRACK_NOT_FOUND",
                            summary = "곡 없음",
                            value = AdminSwaggerErrorExamples.TRACK_NOT_FOUND
                    )
            ))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "요청 성공")
    ApiResponse<Void> clearTrackPlaybackFailure(
            AuthMember authMember,
            @PathVariable Long trackId
    );
}
