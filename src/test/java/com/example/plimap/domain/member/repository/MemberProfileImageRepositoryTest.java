package com.example.plimap.domain.member.repository;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.support.PostgisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
@Transactional
class MemberProfileImageRepositoryTest {

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void 읽은_뒤_회원이_바뀌지_않았으면_이미지_키만_바꾼다() {
        // given: 사진이 없던 회원
        Member member = memberRepository.saveAndFlush(
                Member.builder().nickname("사진없음").status(MemberStatus.ACTIVE).build());

        // when
        int updated = memberRepository.replaceProfileImageObjectKeyIfUnchanged(
                member.getId(), MemberStatus.ACTIVE, "", "members/new.webp", Instant.now());

        // then
        entityManager.clear();
        assertThat(updated).isEqualTo(1);
        Member reloaded = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(reloaded.getProfileImageObjectKey()).isEqualTo("members/new.webp");
        assertThat(reloaded.getNickname()).isEqualTo("사진없음");
    }

    @Test
    void 읽은_뒤_관리자_벌점으로_사진이_지워지고_정지되면_갱신하지_않는다() {
        // given: 업로드 시작 시 ACTIVE + old 키였는데, 그사이 벌점으로 사진이 지워지고 정지됨
        Member member = memberRepository.saveAndFlush(Member.builder()
                .nickname("벌점닉네임").status(MemberStatus.SUSPENDED).build());

        // when
        int updated = memberRepository.replaceProfileImageObjectKeyIfUnchanged(
                member.getId(), MemberStatus.ACTIVE, "members/old.webp", "members/new.webp", Instant.now());

        // then
        entityManager.clear();
        assertThat(updated).isZero();
        assertThat(memberRepository.findById(member.getId()).orElseThrow().getProfileImageObjectKey()).isNull();
    }

    @Test
    void 상태는_같아도_읽은_뒤_다른_업로드로_이미지_키가_바뀌었으면_갱신하지_않는다() {
        // given: ACTIVE 회원의 현재 키가 업로드 시작 때 읽은 키와 다름
        Member member = memberRepository.saveAndFlush(Member.builder()
                .nickname("동시업로드").status(MemberStatus.ACTIVE).profileImageObjectKey("members/other.webp").build());

        // when
        int updated = memberRepository.replaceProfileImageObjectKeyIfUnchanged(
                member.getId(), MemberStatus.ACTIVE, "members/old.webp", "members/new.webp", Instant.now());

        // then
        entityManager.clear();
        assertThat(updated).isZero();
        assertThat(memberRepository.findById(member.getId()).orElseThrow().getProfileImageObjectKey())
                .isEqualTo("members/other.webp");
    }
}
