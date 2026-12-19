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
import java.util.List;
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
    public HomeResponse.Magazine getHomeMagazine() {
        List<MagazinePost> visible = posts.findTop4ByVisibleTrueOrderByPostedAtDescIdDesc();
        List<HomeResponse.MagazinePost> result = new ArrayList<>();
        for (int i = 0; i < visible.size(); i++) {
            result.add(HomeResponse.MagazinePost.of(visible.get(i), MagazineSlot.ofIndex(i)));
        }
        return new HomeResponse.Magazine(result);
    }

    @Override
    public MagazineOverview getOverview() {
        List<MagazineOverview.Post> result = new ArrayList<>();
        int visibleIndex = 0;
        for (MagazinePost post : posts.findAllByOrderByPostedAtDescIdDesc()) {
            // 홈과 같은 순서로 노출 게시물에만 슬롯을 매긴다.
            MagazineSlot slot = post.isVisible() ? MagazineSlot.ofIndex(visibleIndex++) : null;
            result.add(MagazineOverview.Post.of(post, slot));
        }
        MagazineSyncState state = syncStates.findById(MagazineSyncState.SINGLE_ROW_ID).orElseThrow();
        return new MagazineOverview(result, MagazineOverview.Sync.from(state));
    }
}
