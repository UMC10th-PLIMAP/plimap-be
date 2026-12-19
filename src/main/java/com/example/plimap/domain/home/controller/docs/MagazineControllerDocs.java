package com.example.plimap.domain.home.controller.docs;

import com.example.plimap.domain.auth.entity.AuthMember;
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
            plimap_magazine 인스타그램 게시물 중 관리자가 노출한 최신 게시물을 최대 4개 반환합니다(HM-05).
            - 게시일 최신순으로 NEW(새로 올라왔어요), POPULAR(요즘 인기있어요), PICK(플리맵 원픽), STORY(놓치기 아까운 이야기) 슬롯을 차례로 배정합니다.
            - posts가 비어 있으면 매거진 섹션을 숨깁니다.
            - 이미지 URL은 인스타그램 CDN 주소라 시간이 지나면 바뀝니다. 앱에 오래 캐시하지 마세요.
            """)
    @ApiResponses({@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "HOME_MAGAZINE_FETCHED_SUCCESS"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 필요")})
    ResponseEntity<ApiResponse<HomeResponse.Magazine>> getMagazine(
            @AuthenticationPrincipal @Parameter(hidden = true) AuthMember currentMember);
}
