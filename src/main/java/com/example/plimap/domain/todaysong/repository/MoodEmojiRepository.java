package com.example.plimap.domain.todaysong.repository;

import com.example.plimap.domain.todaysong.entity.MoodEmoji;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MoodEmojiRepository extends JpaRepository<MoodEmoji, String> {

    Optional<MoodEmoji> findByIdAndActiveTrue(String id);

    @EntityGraph(attributePaths = "keywords")
    List<MoodEmoji> findAllByActiveTrueOrderBySortOrderAscIdAsc();
}
