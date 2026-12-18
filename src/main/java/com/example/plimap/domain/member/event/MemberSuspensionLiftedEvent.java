package com.example.plimap.domain.member.event;

import com.example.plimap.domain.member.entity.Member;

public record MemberSuspensionLiftedEvent(Member member) {}
