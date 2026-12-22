package com.example.plimap.global.external.storage;

import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class ProfileImageObjectKeyGenerator {

    public String generate(Long memberId) {
        if (memberId == null || memberId <= 0) {
            throw new IllegalArgumentException("memberId must be positive");
        }

        return "members/%d/%s.webp".formatted(memberId, UUID.randomUUID());
    }

    // 홈 매거진 썸네일. 프로필 이미지와 같은 버킷을 쓴다(HM-05).
    public String generateMagazine(String extension) {
        return "magazine/%s.%s".formatted(UUID.randomUUID(), extension);
    }
}
