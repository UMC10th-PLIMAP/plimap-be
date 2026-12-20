package com.example.plimap.domain.pin.event;

import java.util.UUID;

public record PinLikedEvent(Long pinId, Long pinOwnerId, Long likerId, UUID eventId) {
    public PinLikedEvent(Long pinId, Long pinOwnerId, Long likerId) {
        this(pinId, pinOwnerId, likerId, UUID.randomUUID());
    }
}
