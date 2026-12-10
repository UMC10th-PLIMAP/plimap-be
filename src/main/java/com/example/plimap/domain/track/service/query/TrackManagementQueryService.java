package com.example.plimap.domain.track.service.query;

import com.example.plimap.domain.track.dto.GenreMappingSummary;
import com.example.plimap.domain.track.dto.TrackManagementInfo;
import java.util.List;

// 관리자 곡 관리(ADM-07) 조회
public interface TrackManagementQueryService {

    List<GenreMappingSummary> findGenreMappingSummaries();

    // 없으면 TRACK_NOT_FOUND
    TrackManagementInfo getTrackInfo(Long trackId);
}
