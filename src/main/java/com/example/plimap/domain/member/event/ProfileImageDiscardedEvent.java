package com.example.plimap.domain.member.event;

// DB에서 더 이상 가리키지 않는 프로필 이미지. 저장소 파일은 커밋 이후에 지운다.
public record ProfileImageDiscardedEvent(String profileImageObjectKey) {}
