package com.example.plimap.domain.member.entity;

import com.example.plimap.domain.pin.entity.Pin;
import com.example.plimap.domain.pin.entity.PinTag;
import com.example.plimap.domain.pin.entity.Tag;
import com.example.plimap.global.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(name = "member_genre")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberGenre extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "display_order", nullable = false)
    private Short displayOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "member_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_member_genre_member"))
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "genre_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_member_genre_genre"))
    private Genre genre;

    @Builder
    public MemberGenre(Member member, Genre genre, Short displayOrder) {
        this.member = member;
        this.genre = genre;
        this.displayOrder = displayOrder;
    }

    public static MemberGenre create(Member member, Genre genre, Short displayOrder) {
        return MemberGenre.builder()
                .member(member)
                .genre(genre)
                .displayOrder(displayOrder)
                .build();
    }
}
