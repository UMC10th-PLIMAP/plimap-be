package com.example.plimap.domain.member.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.member.enums.MemberRole;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.report.enums.ReportCategory;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

class MemberTest {

    @Test
    void 정지_종료_시각과_같은_시각은_만료로_판정한다() {
        Instant end = Instant.parse("2026-12-19T00:00:00Z");
        Member member = Member.builder().nickname("테스트").build();
        ReflectionTestUtils.setField(member, "status", MemberStatus.SUSPENDED);
        ReflectionTestUtils.setField(member, "suspendedUntil", end);

        assertThat(member.isSuspensionExpiredAt(end.minusNanos(1))).isFalse();
        assertThat(member.isSuspensionExpiredAt(end)).isTrue();
    }

    @Test
    void 이름에_빈_문자열을_보내면_null로_삭제된다() {
        // given
        Member member = Member.builder()
                .nickname("닉네임")
                .name("이예림")
                .role(MemberRole.USER)
                .build();

        // when
        member.updateProfile(null, "", null);

        // then
        assertThat(member.getName()).isNull();
    }

    @Test
    void 이름에_null을_보내면_기존_값이_유지된다() {
        // given
        Member member = Member.builder()
                .nickname("닉네임")
                .name("이예림")
                .role(MemberRole.USER)
                .build();

        // when
        member.updateProfile(null, null, null);

        // then
        assertThat(member.getName()).isEqualTo("이예림");
    }

    @Test
    void 이름에_값을_보내면_그_값으로_변경된다() {
        // given
        Member member = Member.builder()
                .nickname("닉네임")
                .name("이예림")
                .role(MemberRole.USER)
                .build();

        // when
        member.updateProfile(null, "새이름", null);

        // then
        assertThat(member.getName()).isEqualTo("새이름");
    }

    @ParameterizedTest
    @CsvSource({"0, ONE_DAY, 1", "1, THREE_DAYS, 3", "2, FIVE_DAYS, 5"})
    void 벌점_단계에_따라_정지_기간이_정해진다(int currentPoint, SuspensionPeriod expectedPeriod, long days) {
        // given
        Member member = Member.create(MemberRole.USER);
        ReflectionTestUtils.setField(member, "penaltyPoint", currentPoint);
        Instant before = Instant.now();

        // when
        boolean withdrawalRequired = member.applyPenalty(ReportCategory.ABUSE_OR_HATE_SPEECH, null);

        // then
        assertThat(withdrawalRequired).isFalse();
        assertThat(member.getPenaltyPoint()).isEqualTo(currentPoint + 1);
        assertThat(member.getStatus()).isEqualTo(MemberStatus.SUSPENDED);
        assertThat(member.getLastPenaltyPeriod()).isEqualTo(expectedPeriod);
        assertThat(member.getLastPenaltyCategory()).isEqualTo(ReportCategory.ABUSE_OR_HATE_SPEECH);
        assertThat(member.getSuspendedUntil()).isAfterOrEqualTo(before.plus(Duration.ofDays(days)));
    }

    @Test
    void 벌점_4점이_되면_자동_탈퇴_대상이다() {
        // given: 정지 중에 받은 벌점도 다음 단계로 바로 넘어간다.
        Member member = Member.create(MemberRole.USER);
        ReflectionTestUtils.setField(member, "penaltyPoint", 3);
        ReflectionTestUtils.setField(member, "status", MemberStatus.SUSPENDED);

        // when
        boolean withdrawalRequired = member.applyPenalty(ReportCategory.OTHER, "기타 사유");

        // then
        assertThat(withdrawalRequired).isTrue();
        assertThat(member.getPenaltyPoint()).isEqualTo(4);
    }

    @Test
    void 정지_중_받은_벌점이_기존_정지_종료_시각을_앞당기지_않는다() {
        // given: 5일 정지 중인 회원(벌점 1점)
        Member member = Member.create(MemberRole.USER);
        member.applySanction(SuspensionPeriod.FIVE_DAYS, ReportCategory.OTHER, "기타 사유");
        Instant fiveDaysLater = member.getSuspendedUntil();

        // when: 다음 벌점 단계는 3일 정지
        member.applyPenalty(ReportCategory.COMMERCIAL_OR_PROMOTIONAL, null);

        // then
        assertThat(member.getPenaltyPoint()).isEqualTo(2);
        assertThat(member.getSuspendedUntil()).isEqualTo(fiveDaysLater);
    }

    @Test
    void 프로필_벌점이면_사진과_자기소개를_지우고_닉네임을_바꾼다() {
        // given
        Member member = Member.builder()
                .nickname("닉네임")
                .introduction("자기소개")
                .profileImageObjectKey("profiles/1.png")
                .role(MemberRole.USER)
                .build();
        ReflectionTestUtils.setField(member, "reportCount", 3);

        // when
        member.penalizeProfile("착한뱁새");

        // then
        assertThat(member.getNickname()).isEqualTo("착한뱁새");
        assertThat(member.getProfileImageObjectKey()).isNull();
        assertThat(member.getIntroduction()).isNull();
        assertThat(member.getReportCount()).isZero();
    }
}
