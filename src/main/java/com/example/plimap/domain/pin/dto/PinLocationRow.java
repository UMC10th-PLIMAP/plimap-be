package com.example.plimap.domain.pin.dto;

// 핀 삭제 후 곡 0건 정리에 필요한 핀의 위치 정보
public record PinLocationRow(Long pinId, Long placeTrackId) {
}
