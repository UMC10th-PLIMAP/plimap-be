package com.example.plimap.domain.member.event;

import java.util.UUID;

public record MemberFollowedEvent(Long followerId, Long followingId, UUID eventId) {
    public MemberFollowedEvent(Long followerId, Long followingId) {
        this(followerId, followingId, UUID.randomUUID());
    }
}
