package com.example.plimap.domain.notification.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.notification.service.query.NotificationQueryService;
import com.example.plimap.support.PostgisContainerConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {"plimap.fcm.enabled=false", "plimap.fcm.outbox-enabled=false"})
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
class NotificationLifecycleDisabledIntegrationTest {

    @Autowired private MemberRepository members;
    @Autowired private MemberCommandService commands;
    @Autowired private NotificationQueryService queries;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void 푸시_비활성화에서도_회수된_팔로우_알림을_새_알림으로_대체한다() {
        Long actor = createMember();
        Long recipient = createMember();
        commands.follow(actor, recipient);
        Long notificationId = queries.findNotifications(recipient, null, 10).data().getFirst().notificationId();

        commands.unfollow(actor, recipient);
        assertThat(queries.findNotifications(recipient, null, 10).data()).isEmpty();
        commands.follow(actor, recipient);

        assertThat(queries.findNotifications(recipient, null, 10).data())
                .singleElement().satisfies(item -> assertThat(item.notificationId()).isNotEqualTo(notificationId));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notification_push_outbox WHERE recipient_id = ?",
                Integer.class, recipient)).isZero();
    }

    private Long createMember() {
        return members.save(Member.builder().nickname(UUID.randomUUID().toString().substring(0, 8))
                .name("테스트").build()).getId();
    }
}
