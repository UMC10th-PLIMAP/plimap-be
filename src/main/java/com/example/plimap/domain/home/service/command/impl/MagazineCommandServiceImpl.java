package com.example.plimap.domain.home.service.command.impl;

import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.entity.MagazinePost;
import com.example.plimap.domain.home.entity.MagazineSyncState;
import com.example.plimap.domain.home.enums.MagazineSlot;
import com.example.plimap.domain.home.enums.MagazineSyncStatus;
import com.example.plimap.domain.home.exception.HomeErrorCode;
import com.example.plimap.domain.home.exception.HomeException;
import com.example.plimap.domain.home.repository.magazine.MagazinePostRepository;
import com.example.plimap.domain.home.repository.magazine.MagazineSyncStateRepository;
import com.example.plimap.domain.home.service.MagazineSlotPolicy;
import com.example.plimap.domain.home.service.MagazineThumbnailStore;
import com.example.plimap.domain.home.service.MagazineTitleParser;
import com.example.plimap.domain.home.service.command.MagazineCommandService;
import com.example.plimap.global.external.instagram.InstagramMediaClient;
import com.example.plimap.global.external.instagram.dto.InstagramMediaResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class MagazineCommandServiceImpl implements MagazineCommandService {

    // Cloud Run 요청 제한(60초) 안에 끝나도록, 시작한 지 이 시간이 지나면 새 썸네일 저장은 다음 동기화로 미룬다.
    private static final Duration THUMBNAIL_DEADLINE = Duration.ofSeconds(35);
    private static final DateTimeFormatter GRAPH_TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ");

    private final InstagramMediaClient instagramMediaClient;
    private final MagazinePostRepository posts;
    private final MagazineSyncStateRepository syncStates;
    private final MagazineThumbnailStore thumbnailStore;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    // 외부 API 호출은 트랜잭션 밖에서 하고, 반영과 결과 기록만 트랜잭션으로 묶는다.
    @Override
    public MagazineOverview.Sync sync() {
        // 순번은 조회 전에 DB에서 받아, 실행이 겹쳐도 어느 쪽 목록이 최신인지 시계와 관계없이 가린다.
        long generation = syncStates.nextGeneration();
        long startedAt = System.nanoTime();
        try {
            List<InstagramMediaResponse.Media> media = instagramMediaClient.fetchAllMedia();
            if (media.stream().anyMatch(item -> item.id() == null)) {
                // id 없는 게시물은 기존 게시물과 맞춰 볼 수 없어, 지우는 대신 이번 동기화를 실패로 둔다.
                throw new IllegalStateException("Instagram media without id");
            }
            Map<String, String> newThumbnails = storeNewThumbnails(media, startedAt);
            Instant syncedAt = Instant.now();
            thumbnailStore.deleteAll(applyInTransaction(media, newThumbnails, generation, syncedAt));
            return new MagazineOverview.Sync(syncedAt, MagazineSyncStatus.SUCCESS);
        } catch (RuntimeException exception) {
            log.warn("Magazine sync failed: {}", exception.getMessage());
            Instant failedAt = Instant.now();
            transactionTemplate.executeWithoutResult(status -> {
                MagazineSyncState state = lockState();
                // 늦게 시작한 실행이 이미 성공을 기록했으면 먼저 시작한 실행의 실패로 덮어쓰지 않는다.
                if (!state.isSupersededBy(generation)) {
                    state.recordFailure(failedAt, exception.getMessage());
                    // 인스타 호출이 계속 실패해도 저장된 게시물로 날마다 STORY를 바꾼다.
                    recordStory();
                }
            });
            return new MagazineOverview.Sync(failedAt, MagazineSyncStatus.FAILED);
        }
    }

    @Override
    @Transactional
    public boolean updateVisible(Long postId, boolean visible) {
        // 동기화와 겹쳐 STORY가 하루에 두 번 기록되지 않도록 같은 행을 잠근다.
        lockState();
        MagazinePost post = posts.findById(postId)
                .orElseThrow(() -> new HomeException(HomeErrorCode.MAGAZINE_POST_NOT_FOUND));
        if (post.isVisible() == visible) {
            return false;
        }
        // 오늘 이미 홈에 나간 STORY를 먼저 기록해, 다른 게시물을 노출해도 바뀌지 않게 한다.
        recordStory();
        post.updateVisible(visible);
        recordStory();
        return true;
    }

    // 동기화가 돌지 않은 날에도 재추천 이력이 남아 다음 날 다른 게시물로 넘어가게 한다.
    // ponytail: STORY 후보가 하나도 없는 동안은 조회마다 상태 행을 잠근다. 잠금 대기가 보이면 후보 유무를 먼저 확인한다.
    @Override
    @Transactional
    public void confirmTodayStory() {
        if (posts.existsByLastRevisitedOn(MagazineSlotPolicy.today(clock))) {
            return;
        }
        lockState();
        recordStory();
    }

    // 오늘의 STORY에 재추천 날짜를 남긴다. 이미 정한 게시물이 있으면 그대로 두고, 숨김·삭제됐으면 바로 다시 고른다.
    private void recordStory() {
        LocalDate today = MagazineSlotPolicy.today(clock);
        List<MagazinePost> all = posts.findAll();
        MagazinePost story = MagazineSlotPolicy.assignFixed(all, today).get(MagazineSlot.STORY);
        if (story == null) {
            return;
        }
        // 숨겨서 밀려난 게시물이 다시 노출돼도 오늘의 STORY를 되찾지 않도록, 오늘 날짜는 한 게시물에만 남긴다.
        all.stream().filter(post -> post != story && today.equals(post.getLastRevisitedOn()))
                .forEach(post -> post.revisitOn(today.minusDays(1)));
        story.revisitOn(today);
    }

    // 아직 저장하지 않은 게시물의 썸네일만 받아 저장한다(게시물 ID → 객체 키).
    // ponytail: 한 번 저장한 썸네일은 다시 받지 않는다. 캐러셀 첫 장을 지워 대표 이미지가 바뀌는 경우가 잦으면 비교를 넣는다.
    private Map<String, String> storeNewThumbnails(List<InstagramMediaResponse.Media> media, long startedAt) {
        Set<String> done = new HashSet<>(posts.findInstagramIdsWithStoredThumbnail());
        Map<String, String> stored = new HashMap<>();
        boolean attempted = false;
        for (InstagramMediaResponse.Media item : media) {
            // 반영할 때와 같이 같은 게시물은 먼저 온 응답만 쓴다. 다르게 고르면 쓰지 않는 파일이 남는다.
            if (!done.add(item.id()) || isIncomplete(item)) {
                continue;
            }
            // 목록 조회가 오래 걸려도 새 게시물이 계속 밀리지 않도록 한 건은 시도한다.
            if (attempted && System.nanoTime() - startedAt > THUMBNAIL_DEADLINE.toNanos()) {
                log.warn("Magazine thumbnail store stopped by deadline: stored={}", stored.size());
                break;
            }
            attempted = true;
            thumbnailStore.store(item.id(), thumbnailUrl(item)).ifPresent(key -> stored.put(item.id(), key));
        }
        return stored;
    }

    // 반영에 실패하면 방금 저장한 썸네일을 지운다. 커밋 응답만 놓쳤을 수 있어 DB에 남은 키는 지우지 않는다.
    private List<String> applyInTransaction(List<InstagramMediaResponse.Media> media,
                                            Map<String, String> newThumbnails, long generation, Instant syncedAt) {
        try {
            return transactionTemplate.execute(status -> apply(media, newThumbnails, generation, syncedAt));
        } catch (RuntimeException exception) {
            deleteUnreferenced(newThumbnails.values());
            throw exception;
        }
    }

    private void deleteUnreferenced(Collection<String> objectKeys) {
        if (objectKeys.isEmpty()) {
            return;
        }
        try {
            Set<String> referenced = posts.findStoredThumbnailObjectKeys(objectKeys);
            thumbnailStore.deleteAll(objectKeys.stream().filter(key -> !referenced.contains(key)).toList());
        } catch (RuntimeException exception) {
            log.warn("Magazine thumbnail cleanup skipped: objectKeys={}", objectKeys, exception);
        }
    }

    // 게시물을 반영하고, 더는 쓰지 않는 썸네일의 객체 키를 돌려준다. 파일은 커밋한 뒤에 지운다.
    private List<String> apply(List<InstagramMediaResponse.Media> media, Map<String, String> newThumbnails,
                               long generation, Instant syncedAt) {
        MagazineSyncState state = lockState();
        // 더 늦게 시작한 실행이 먼저 반영됐다면, 오래된 목록으로 게시물을 지우거나 되살리지 않는다.
        if (state.isSupersededBy(generation)) {
            log.info("Magazine sync skipped stale snapshot: generation={}", generation);
            return List.copyOf(newThumbnails.values());
        }
        // 좋아요 수가 바뀌기 전에 기록해, 오늘 이미 홈에 나간 STORY를 첫 동기화가 바꾸지 않게 한다.
        recordStory();
        List<String> unusedObjectKeys = new ArrayList<>();
        Map<String, MagazinePost> remaining = posts.findAll().stream()
                .collect(Collectors.toMap(MagazinePost::getInstagramId, Function.identity()));
        Set<String> seen = new HashSet<>();
        for (InstagramMediaResponse.Media item : media) {
            // 페이지를 읽는 사이 새 글이 올라오면 같은 게시물이 두 번 올 수 있다.
            if (!seen.add(item.id())) {
                continue;
            }
            MagazinePost existing = remaining.remove(item.id());
            if (isIncomplete(item)) {
                // 일시적으로 덜 온 응답 때문에 기존 게시물(관리자 노출 설정 포함)을 지우지 않는다.
                log.warn("Magazine sync skipped incomplete media: id={}", item.id());
                continue;
            }
            String newObjectKey = newThumbnails.get(item.id());
            if (existing == null && newObjectKey == null) {
                // 썸네일을 저장하지 못한 새 게시물은 등록하지 않고 다음 동기화 때 다시 시도한다(HM-05).
                continue;
            }
            MagazinePost post = upsert(existing, item);
            if (post.getThumbnailObjectKey() == null) {
                post.storeThumbnail(newObjectKey);
            } else if (newObjectKey != null) {
                // 겹쳐 실행된 동기화가 먼저 저장한 썸네일을 쓴다.
                unusedObjectKeys.add(newObjectKey);
            }
        }
        // 인스타에서 지운 게시물은 매거진에서도 지운다(ADM-06 정책 2).
        posts.deleteAll(remaining.values());
        remaining.values().stream().map(MagazinePost::getThumbnailObjectKey).filter(Objects::nonNull)
                .forEach(unusedObjectKeys::add);
        recordStory();
        state.recordSuccess(generation, syncedAt);
        return unusedObjectKeys;
    }

    private static boolean isIncomplete(InstagramMediaResponse.Media item) {
        return item.permalink() == null || item.timestamp() == null;
    }

    private MagazinePost upsert(MagazinePost existing, InstagramMediaResponse.Media item) {
        String title = MagazineTitleParser.parse(item.caption());
        if (title == null && (existing == null || existing.getTitle() != null)) {
            // 홈에서 빠지는 게시물. 운영자는 관리자 매거진 목록의 캡션 경고로 확인한다.
            log.warn("Magazine post hidden from home, no title in caption: instagramId={}", item.id());
        }
        String thumbnailUrl = thumbnailUrl(item);
        List<String> imageUrls = imageUrls(item, thumbnailUrl);
        Instant postedAt = OffsetDateTime.parse(item.timestamp(), GRAPH_TIMESTAMP).toInstant();
        int likeCount = likeCount(existing, item);
        if (existing == null) {
            return posts.save(MagazinePost.create(item.id(), item.caption(), title, item.mediaType(), thumbnailUrl,
                    imageUrls, item.permalink(), postedAt, likeCount));
        }
        existing.updateFromInstagram(item.caption(), title, item.mediaType(), thumbnailUrl, imageUrls,
                item.permalink(), postedAt, likeCount);
        return existing;
    }

    // 좋아요 수가 오지 않으면 마지막으로 받은 값을 유지한다.
    private static int likeCount(MagazinePost existing, InstagramMediaResponse.Media item) {
        if (item.likeCount() != null) {
            return item.likeCount();
        }
        return existing == null ? 0 : existing.getLikeCount();
    }

    private MagazineSyncState lockState() {
        return syncStates.findForUpdate(MagazineSyncState.SINGLE_ROW_ID).orElseThrow();
    }

    // 영상은 media_url이 영상 파일이라 thumbnail_url을 쓴다. 캐러셀의 media_url은 첫 장 이미지다.
    private static String thumbnailUrl(InstagramMediaResponse.Media item) {
        return "VIDEO".equals(item.mediaType()) ? item.thumbnailUrl() : item.mediaUrl();
    }

    private static List<String> imageUrls(InstagramMediaResponse.Media item, String thumbnailUrl) {
        if (item.children() == null || item.children().data().isEmpty()) {
            return thumbnailUrl == null ? List.of() : List.of(thumbnailUrl);
        }
        return item.children().data().stream()
                .map(child -> "VIDEO".equals(child.mediaType()) ? child.thumbnailUrl() : child.mediaUrl())
                .filter(Objects::nonNull)
                .toList();
    }
}
