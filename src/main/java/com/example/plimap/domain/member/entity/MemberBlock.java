package com.example.plimap.domain.member.entity;

import com.example.plimap.domain.member.enums.BlockSource;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Getter
@Entity
@Table(name = "member_block")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberBlock {

    @EmbeddedId
    private MemberBlockId id;

    @MapsId("blockerId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "blocker_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_member_block_blocker"))
    private Member blocker;

    @MapsId("blockedId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "blocked_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_member_block_blocked"))
    private Member blocked;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 10)
    private BlockSource source;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private MemberBlock(Member blocker, Member blocked, BlockSource source) {
        this.blocker = blocker;
        this.blocked = blocked;
        this.source = source;
        this.id = new MemberBlockId(blocker.getId(), blocked.getId());
    }

    public static MemberBlock create(Member blocker, Member blocked, BlockSource source) {
        return new MemberBlock(blocker, blocked, source);
    }
}
