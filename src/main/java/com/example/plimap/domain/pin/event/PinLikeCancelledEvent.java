package com.example.plimap.domain.pin.event;

public record PinLikeCancelledEvent(Long pinId, Long pinOwnerId, Long likerId) {}
