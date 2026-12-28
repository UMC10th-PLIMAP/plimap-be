package com.example.plimap.domain.home.service.query;

import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.response.HomeResponse;

public interface MagazineQueryService {

    // 홈 매거진(HM-05): 노출 중인 게시물을 슬롯 순서대로 최대 4개. PICK은 호출할 때마다 랜덤으로 고른다.
    // excludeCurationId는 직전에 보여 준 PICK이며, 다른 후보가 있으면 빼고 고른다(null 가능).
    HomeResponse.Magazine getHomeMagazine(Long excludeCurationId);

    // 홈 매거진 게시물 상세(HM-05-01). 홈에 나올 수 없는 게시물(숨김, 영상, 타이틀 없음)이면 없는 게시물로 본다.
    MagazineDetail getHomeMagazineDetail(Long curationId);

    // 관리자 게시물 상세(ADM-06). 숨긴 게시물도 조회한다.
    MagazineDetail getDetail(Long postId);

    // 관리자 홈 운영(ADM-06): 전체 게시물과 마지막 동기화 결과
    MagazineOverview getOverview();
}
