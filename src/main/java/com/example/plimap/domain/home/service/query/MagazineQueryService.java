package com.example.plimap.domain.home.service.query;

import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.response.HomeResponse;

public interface MagazineQueryService {

    // 홈 매거진(HM-05): 노출 중인 최신 게시물 4개를 슬롯 순서대로
    HomeResponse.Magazine getHomeMagazine();

    // 관리자 홈 운영(ADM-06): 전체 게시물과 마지막 동기화 결과
    MagazineOverview getOverview();
}
