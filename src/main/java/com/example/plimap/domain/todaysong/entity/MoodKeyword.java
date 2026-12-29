package com.example.plimap.domain.todaysong.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record MoodKeyword(
        @Column(nullable = false, length = 20) String keyword,
        @Column(nullable = false) int weight,
        @Column(length = 30) String hint
) {}
