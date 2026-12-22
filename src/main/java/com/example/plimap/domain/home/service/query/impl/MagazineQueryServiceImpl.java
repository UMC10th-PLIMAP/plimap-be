package com.example.plimap.domain.home.service.query.impl;

import com.example.plimap.domain.home.dto.MagazineOverview;
import com.example.plimap.domain.home.dto.response.HomeResponse;
import com.example.plimap.domain.home.entity.MagazinePost;
import com.example.plimap.domain.home.entity.MagazineSyncState;
import com.example.plimap.domain.home.enums.MagazineSlot;
import com.example.plimap.domain.home.repository.magazine.MagazinePostRepository;
import com.example.plimap.domain.home.repository.magazine.MagazineSyncStateRepository;
import com.example.plimap.domain.home.service.query.MagazineQueryService;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MagazineQueryServiceImpl implements MagazineQueryService {

    private final MagazinePostRepository posts;
    private final MagazineSyncStateRepository syncStates;

    @Override
    public HomeResponse.Magazine getHomeMagazine(Long excludeCurationId) {
        List<MagazinePost> visible = posts.findAllByVisibleTrueOrderByPostedAtDescIdDesc();
        // EnumMap은 선언 순서(NEW, POPULAR, PICK, STORY)로 순회하므로 응답 순서가 된다.
        Map<MagazineSlot, MagazinePost> slots = new EnumMap<>(MagazineSlot.class);
        List<MagazinePost> pickCandidates = new ArrayList<>();
        for (int i = 0; i < visible.size(); i++) {
            MagazineSlot slot = MagazineSlot.ofIndex(i);
            if (slot != null) {
                slots.put(slot, visible.get(i));
            } else if (visible.get(i).isPickable()) {
                pickCandidates.add(visible.get(i));
            }
        }
        if (pickCandidates.size() > 1) {
            pickCandidates.removeIf(post -> post.getId().equals(excludeCurationId));
        }
        if (!pickCandidates.isEmpty()) {
            slots.put(MagazineSlot.PICK,
                    pickCandidates.get(ThreadLocalRandom.current().nextInt(pickCandidates.size())));
        }
        return new HomeResponse.Magazine(slots.entrySet().stream()
                .map(entry -> HomeResponse.MagazinePost.of(entry.getValue(), entry.getKey()))
                .toList());
    }

    @Override
    public MagazineOverview getOverview() {
        List<MagazineOverview.Post> result = new ArrayList<>();
        int visibleIndex = 0;
        for (MagazinePost post : posts.findAllByOrderByPostedAtDescIdDesc()) {
            // 홈과 같은 순서로 노출 게시물에만 고정 슬롯을 매긴다. PICK은 조회마다 달라 표시하지 않는다.
            MagazineSlot slot = post.isVisible() ? MagazineSlot.ofIndex(visibleIndex++) : null;
            result.add(MagazineOverview.Post.of(post, slot));
        }
        MagazineSyncState state = syncStates.findById(MagazineSyncState.SINGLE_ROW_ID).orElseThrow();
        return new MagazineOverview(result, MagazineOverview.Sync.from(state));
    }
}
