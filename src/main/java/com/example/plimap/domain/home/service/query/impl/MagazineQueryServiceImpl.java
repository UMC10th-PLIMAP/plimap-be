package com.example.plimap.domain.home.service.query.impl;

import com.example.plimap.domain.home.dto.MagazineDetail;
import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.entity.MagazinePost;
import com.example.plimap.domain.home.entity.MagazineSyncState;
import com.example.plimap.domain.home.enums.MagazineSlot;
import com.example.plimap.domain.home.exception.HomeErrorCode;
import com.example.plimap.domain.home.exception.HomeException;
import com.example.plimap.domain.home.repository.magazine.MagazinePostRepository;
import com.example.plimap.domain.home.repository.magazine.MagazineSyncStateRepository;
import com.example.plimap.domain.home.service.MagazineSlotPolicy;
import com.example.plimap.domain.home.service.query.MagazineQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MagazineQueryServiceImpl implements MagazineQueryService {

    private final MagazinePostRepository posts;
    private final MagazineSyncStateRepository syncStates;
    private final ProfileImageStorage storage;
    private final Clock clock;

    @Override
    public HomeResponse.Magazine getHomeMagazine(Long excludeCurationId) {
        List<MagazinePost> visible = posts.findAllByVisibleTrueOrderByPostedAtDescIdDesc();
        // EnumMap이라 선언 순서(NEW, POPULAR, PICK, STORY)로 순회하고, 이것이 응답 순서가 된다.
        Map<MagazineSlot, MagazinePost> slots =
                MagazineSlotPolicy.assignFixed(visible, MagazineSlotPolicy.today(clock));
        List<MagazinePost> pickCandidates = visible.stream()
                .filter(post -> post.isAssignable() && !slots.containsValue(post))
                .collect(Collectors.toCollection(ArrayList::new));
        if (pickCandidates.size() > 1) {
            pickCandidates.removeIf(post -> post.getId().equals(excludeCurationId));
        }
        if (!pickCandidates.isEmpty()) {
            slots.put(MagazineSlot.PICK,
                    pickCandidates.get(ThreadLocalRandom.current().nextInt(pickCandidates.size())));
        }
        return new HomeResponse.Magazine(slots.entrySet().stream()
                .map(entry -> HomeResponse.MagazinePost.of(
                        entry.getValue(), entry.getKey(), thumbnailUrl(entry.getValue()),
                        imageUrls(entry.getValue())))
                .toList());
    }

    @Override
    public MagazineDetail getHomeMagazineDetail(Long curationId) {
        return detail(posts.findById(curationId).filter(MagazinePost::isAssignable));
    }

    @Override
    public MagazineDetail getDetail(Long postId) {
        return detail(posts.findById(postId));
    }

    private MagazineDetail detail(Optional<MagazinePost> found) {
        MagazinePost post = found.orElseThrow(() -> new HomeException(HomeErrorCode.MAGAZINE_POST_NOT_FOUND));
        return MagazineDetail.of(post, imageUrls(post));
    }

    @Override
    public MagazineOverview getOverview() {
        List<MagazinePost> all = posts.findAllByOrderByPostedAtDescIdDesc();
        // 홈과 같은 기준으로 고정 슬롯을 표시한다. PICK은 조회마다 달라 표시하지 않는다.
        Map<Long, MagazineSlot> slotsByPostId =
                MagazineSlotPolicy.assignFixed(all, MagazineSlotPolicy.today(clock)).entrySet().stream()
                        .collect(Collectors.toMap(entry -> entry.getValue().getId(), Map.Entry::getKey));
        List<MagazineOverview.Post> result = all.stream()
                .map(post -> MagazineOverview.Post.of(post, slotsByPostId.get(post.getId()), thumbnailUrl(post)))
                .toList();
        MagazineSyncState state = syncStates.findById(MagazineSyncState.SINGLE_ROW_ID).orElseThrow();
        return new MagazineOverview(result, MagazineOverview.Sync.from(state));
    }

    // 캐러셀은 모든 장을 자체 스토리지로 옮겼을 때만 그 주소를 쓴다. 캐러셀이 아니면 대표 이미지가 곧 썸네일이다.
    private List<String> imageUrls(MagazinePost post) {
        List<String> objectKeys = post.getImageObjectKeys();
        if (!objectKeys.isEmpty() && objectKeys.size() == post.getImageUrls().size()) {
            return objectKeys.stream().map(storage::getPublicUrlOrNull).toList();
        }
        return post.isCarousel() || post.getImageUrls().isEmpty()
                ? post.getImageUrls() : List.of(thumbnailUrl(post));
    }

    private String thumbnailUrl(MagazinePost post) {
        String storedUrl = storage.getPublicUrlOrNull(post.getThumbnailObjectKey());
        return storedUrl == null ? post.getThumbnailUrl() : storedUrl;
    }
}
