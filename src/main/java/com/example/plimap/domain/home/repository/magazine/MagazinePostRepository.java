package com.example.plimap.domain.home.repository.magazine;

import com.example.plimap.domain.home.entity.MagazinePost;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

// 주간 랭킹 배치(WeeklyRankingBatchConfiguration)가 이 하위 패키지를 저장소 스캔에서 뺀다.
public interface MagazinePostRepository extends JpaRepository<MagazinePost, Long> {

    // 게시일 최신순. 같은 시각이면 나중에 들어온 게시물이 먼저다. 슬롯 배정도 이 순서를 따른다.
    List<MagazinePost> findAllByOrderByPostedAtDescIdDesc();

    List<MagazinePost> findAllByVisibleTrueOrderByPostedAtDescIdDesc();

    boolean existsByLastRevisitedOn(LocalDate date);

    // 썸네일을 이미 자체 스토리지에 저장한 게시물
    @Query("select p.instagramId from MagazinePost p where p.thumbnailObjectKey is not null")
    Set<String> findInstagramIdsWithStoredThumbnail();

    @Query("select p.thumbnailObjectKey from MagazinePost p where p.thumbnailObjectKey in :objectKeys")
    Set<String> findStoredThumbnailObjectKeys(Collection<String> objectKeys);
}
