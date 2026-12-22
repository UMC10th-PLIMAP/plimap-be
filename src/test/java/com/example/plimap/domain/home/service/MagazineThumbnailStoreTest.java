package com.example.plimap.domain.home.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.plimap.global.external.instagram.InstagramClientException;
import com.example.plimap.global.external.instagram.InstagramMediaClient;
import com.example.plimap.global.external.instagram.dto.InstagramImage;
import com.example.plimap.global.external.storage.ProfileImageObjectKeyGenerator;
import com.example.plimap.global.external.storage.ProfileImageObjectKeyValidator;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import com.example.plimap.global.external.storage.ProfileImageStorageException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;

@ExtendWith(MockitoExtension.class)
class MagazineThumbnailStoreTest {

    private static final String URL = "https://cdn.test/1.jpg";
    private static final byte[] CONTENT = {1, 2, 3};

    @Mock
    private InstagramMediaClient instagramMediaClient;
    @Mock
    private ProfileImageStorage storage;

    private MagazineThumbnailStore store;

    @BeforeEach
    void setUp() {
        store = new MagazineThumbnailStore(instagramMediaClient, storage, new ProfileImageObjectKeyGenerator());
    }

    @Test
    void 이미지를_받아_magazine_경로에_저장한다() {
        // given
        when(instagramMediaClient.downloadImage(URL))
                .thenReturn(new InstagramImage(CONTENT, MediaType.parseMediaType("image/jpeg;charset=UTF-8")));

        // when
        Optional<String> objectKey = store.store("1", URL);

        // then
        assertThat(objectKey).get().asString().startsWith("magazine/").endsWith(".jpg");
        assertThatCode(() -> ProfileImageObjectKeyValidator.validate(objectKey.orElseThrow())).doesNotThrowAnyException();
        verify(storage).upload(objectKey.orElseThrow(), CONTENT, MediaType.IMAGE_JPEG);
    }

    @Test
    void 다운로드나_업로드가_실패하거나_이미지가_아니면_비운다() {
        // given
        when(instagramMediaClient.downloadImage("https://cdn.test/fail.jpg"))
                .thenThrow(new InstagramClientException("Instagram image download responded 403"));
        when(instagramMediaClient.downloadImage("https://cdn.test/page.html"))
                .thenReturn(new InstagramImage(CONTENT, MediaType.TEXT_HTML));

        // when & then
        assertThat(store.store("1", "https://cdn.test/fail.jpg")).isEmpty();
        assertThat(store.store("1", "https://cdn.test/page.html")).isEmpty();
        assertThat(store.store("1", null)).isEmpty();
        verifyNoInteractions(storage);

        when(instagramMediaClient.downloadImage(URL)).thenReturn(new InstagramImage(CONTENT, MediaType.IMAGE_PNG));
        doThrow(new ProfileImageStorageException("실패", null)).when(storage).upload(any(), eq(CONTENT), any());
        assertThat(store.store("1", URL)).isEmpty();
        // 응답만 놓친 경우를 대비해 만든 키를 지운다
        verify(storage).delete(startsWith("magazine/"));
    }

    @Test
    void 삭제가_하나_실패해도_나머지를_지운다() {
        // given
        doThrow(new ProfileImageStorageException("실패", null)).when(storage).delete("a");

        // when
        store.deleteAll(List.of("a", "b"));

        // then
        verify(storage).delete("b");
    }

    @Test
    void 제한_시간이_지나면_나머지_삭제를_멈춘다() {
        // when
        store.deleteAll(List.of("a", "b"), Duration.ofNanos(-1));

        // then
        verifyNoInteractions(storage);
    }
}
