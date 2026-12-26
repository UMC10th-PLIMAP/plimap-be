package com.example.plimap.domain.home.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.global.apiPayload.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@Tag(name = "Home", description = "홈 화면 API")
public interface MagazineControllerDocs {

    @Operation(summary = "홈 매거진 조회", description = """
            plimap_magazine 인스타그램 게시물 중 관리자가 노출한 게시물을 최대 4개 반환합니다(HM-05).
            - 순서는 NEW(새로 올라왔어요), POPULAR(요즘 인기있어요), PICK(플리맵 원픽), STORY(놓치기 아까운 이야기)이며, 게시물이 없는 슬롯은 빠집니다.
            - NEW는 7일 이내 게시물 중 최신 1개, POPULAR는 30일 이내 게시물 중 좋아요가 가장 많은 1개입니다.
            - STORY는 30일이 지난 게시물 중 재추천한 지 가장 오래된 1개이며, KST 날짜가 바뀌면 다시 고릅니다.
            - 한 게시물은 한 슬롯에만 나오고, 조건에 맞는 게시물이 없는 슬롯은 다른 게시물로 채우지 않습니다. 영상과 타이틀이 없는 게시물은 제외합니다.
            - PICK은 나머지 게시물 중 조회할 때마다 랜덤 1개입니다.
            - 새로고침할 때 직전 PICK의 curationId를 excludeCurationId로 보내면 다른 후보가 있을 때 그 게시물을 빼고 고릅니다. 최초 진입 때는 보내지 않습니다.
            - posts가 비어 있으면 매거진 섹션을 숨깁니다.
            - thumbnailUrl은 자체 스토리지 주소입니다. 단, 아직 옮기지 못한 기존 게시물은 인스타그램 CDN 주소가 내려갑니다.
            - imageUrls도 자체 스토리지 주소이며, 아직 옮기지 못한 게시물은 인스타그램 CDN 주소가 내려갑니다. 영상 칸은 뺍니다.
            - 인스타그램 CDN 주소는 시간이 지나면 만료되므로 앱에 오래 캐시하지 마세요.
            """)
    @ApiResponses({@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "HOME_MAGAZINE_FETCHED_SUCCESS"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "excludeCurationId가 숫자가 아님"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요")})
    ResponseEntity<ApiResponse<HomeResponse.Magazine>> getMagazine(
            @AuthenticationPrincipal @Parameter(hidden = true) AuthMember currentMember,
            @Parameter(description = "직전에 보여 준 PICK의 curationId", example = "12") Long excludeCurationId);

    @Operation(summary = "홈 매거진 게시물 상세 조회", description = """
            홈 매거진 카드를 누르면 여는 게시물 상세입니다(HM-05-01).
            - body는 줄바꿈과 이모지를 그대로 담고, 맨 위 '-' 줄과 타이틀 줄, 해시태그는 뺍니다.
            - imageUrls는 카드뉴스 사진 전체이며 올린 순서입니다. 영상 칸은 뺍니다.
            - 숨김, 영상, 타이틀 없음으로 홈에 나오지 않는 게시물은 404입니다.
            """)
    @ApiResponses({@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "HOME_MAGAZINE_DETAIL_FETCHED_SUCCESS"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "curationId가 숫자가 아님"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "HOME_MAGAZINE_POST_NOT_FOUND")})
    ResponseEntity<ApiResponse<MagazineDetail>> getMagazineDetail(
            @AuthenticationPrincipal @Parameter(hidden = true) AuthMember currentMember,
            @Parameter(description = "홈 매거진 조회의 curationId", example = "12") Long curationId);
}
