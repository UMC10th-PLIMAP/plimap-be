package com.example.plimap.domain.home.service;

import com.example.plimap.global.external.instagram.InstagramMediaClient;
import com.example.plimap.global.external.instagram.dto.InstagramImage;
import com.example.plimap.global.external.storage.ProfileImageObjectKeyGenerator;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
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

    private static final Duration DELETE_TIMEOUT = Duration.ofSeconds(5);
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
            try {
                storage.upload(objectKey, image.content(), new MediaType(type.getType(), type.getSubtype()));
            } catch (RuntimeException exception) {
                // 저장은 됐는데 응답만 놓쳤을 수 있어 지워 둔다.
                deleteAll(List.of(objectKey));
                throw exception;
            }
            return Optional.of(objectKey);
        } catch (RuntimeException exception) {
            log.warn("Magazine thumbnail store failed: instagramId={}, reason={}", instagramId, exception.getMessage());
            return Optional.empty();
        }
    }

    // 쓰지 않게 된 객체를 지운다. 실패해도 파일만 남으므로 기록만 한다.
    // 스토리지가 느릴 때 동기화 요청이 제한 시간(60초)을 넘기지 않도록, 정해 둔 시간이 지나면 남은 키를 기록하고 멈춘다.
    public void deleteAll(Collection<String> objectKeys) {
        deleteAll(objectKeys, DELETE_TIMEOUT);
    }

    void deleteAll(Collection<String> objectKeys, Duration timeout) {
        List<String> remaining = new ArrayList<>(objectKeys);
        long startedAt = System.nanoTime();
        for (String objectKey : objectKeys) {
            if (System.nanoTime() - startedAt > timeout.toNanos()) {
                log.warn("Magazine thumbnail delete stopped by timeout: objectKeys={}", remaining);
                return;
            }
            remaining.remove(objectKey);
            try {
                storage.delete(objectKey);
            } catch (RuntimeException exception) {
                log.warn("Magazine thumbnail delete failed: objectKey={}", objectKey, exception);
            }
        }
    }
}
