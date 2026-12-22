package com.example.plimap.domain.home.service;

import com.example.plimap.global.external.instagram.InstagramMediaClient;
import com.example.plimap.global.external.instagram.dto.InstagramImage;
import com.example.plimap.global.external.storage.ProfileImageObjectKeyGenerator;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

// 인스타 CDN 썸네일을 자체 스토리지(프로필 이미지와 같은 버킷)에 복사한다(HM-05).
@Slf4j
@Component
@RequiredArgsConstructor
public class MagazineThumbnailStore {

    private static final Map<String, String> EXTENSIONS = Map.of("jpeg", "jpg", "png", "png", "webp", "webp");

    private final InstagramMediaClient instagramMediaClient;
    private final ProfileImageStorage storage;
    private final ProfileImageObjectKeyGenerator objectKeyGenerator;

    // 저장한 객체 키. 한 게시물의 실패가 나머지 동기화를 막지 않도록 실패하면 비워서 돌려준다.
    public Optional<String> store(String instagramId, String imageUrl) {
        try {
            if (imageUrl == null) {
                throw new IllegalStateException("no image url");
            }
            InstagramImage image = instagramMediaClient.downloadImage(imageUrl);
            MediaType type = image.contentType();
            String extension = "image".equals(type.getType()) ? EXTENSIONS.get(type.getSubtype()) : null;
            if (extension == null) {
                throw new IllegalStateException("unsupported content type " + type);
            }
            String objectKey = objectKeyGenerator.generateMagazine(extension);
            storage.upload(objectKey, image.content(), new MediaType(type.getType(), type.getSubtype()));
            return Optional.of(objectKey);
        } catch (RuntimeException exception) {
            log.warn("Magazine thumbnail store failed: instagramId={}, reason={}", instagramId, exception.getMessage());
            return Optional.empty();
        }
    }

    // 쓰지 않게 된 객체를 지운다. 실패해도 파일만 남으므로 기록만 한다.
    public void deleteAll(Collection<String> objectKeys) {
        for (String objectKey : objectKeys) {
            try {
                storage.delete(objectKey);
            } catch (RuntimeException exception) {
                log.warn("Magazine thumbnail delete failed: objectKey={}", objectKey, exception);
            }
        }
    }
}
