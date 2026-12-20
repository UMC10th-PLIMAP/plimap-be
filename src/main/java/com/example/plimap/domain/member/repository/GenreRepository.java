package com.example.plimap.domain.member.repository;

import com.example.plimap.domain.member.entity.Genre;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GenreRepository extends JpaRepository<Genre, Long> {

    @Query("select g from Genre g where g.isActive = true order by g.displayOrder asc, g.id asc")
    List<Genre> findActiveOrderByDisplayOrder();
}
