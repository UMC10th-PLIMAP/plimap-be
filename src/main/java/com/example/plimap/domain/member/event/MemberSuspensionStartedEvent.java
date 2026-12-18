package com.example.plimap.domain.member.event;

import java.util.UUID;

public record MemberSuspensionStartedEvent(Long memberId, UUID episodeId) {}
