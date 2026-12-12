package com.example.plimap.domain.member.event;

public record MemberUnfollowedEvent(Long followerId, Long followingId) {}
