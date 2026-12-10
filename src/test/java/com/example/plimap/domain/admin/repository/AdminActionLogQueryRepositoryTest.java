package com.example.plimap.domain.admin.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.plimap.domain.admin.entity.AdminActionLog;
import com.example.plimap.domain.admin.enums.AdminAction;
import com.example.plimap.domain.admin.enums.AdminActionTargetType;
import com.example.plimap.domain.admin.repository.query.AdminActionLogQueryRepository;
import com.example.plimap.support.PostgisContainerConfiguration;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Import(PostgisContainerConfiguration.class)
@Transactional
class AdminActionLogQueryRepositoryTest {

    // 다른 테스트가 커밋한 로그와 섞이지 않도록 이 테스트만 쓰는 관리자 ID로 거른다.
    private static final Long ADMIN_ID = 7_700_001L;
    private static final Long OTHER_ADMIN_ID = 7_700_002L;
    private static final Instant FROM = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-01T00:00:00Z");

    @Autowired
    private AdminActionLogRepository adminActionLogRepository;

    @Autowired
    private AdminActionLogQueryRepository adminActionLogQueryRepository;

    @Autowired
    private EntityManager entityManager;

    private AdminActionLog older;
    private AdminActionLog newer;
    private AdminActionLog emailView;

    @BeforeEach
    void setUp() {
        older = save(ADMIN_ID, AdminAction.PIN_PENALTY, 10L, "2026-11-01T00:00:00Z");
        newer = save(ADMIN_ID, AdminAction.PROFILE_PENALTY, 20L, "2026-11-20T00:00:00Z");
        emailView = save(ADMIN_ID, AdminAction.MEMBER_EMAIL_VIEW, 10L, "2026-11-30T23:59:59Z");
        save(ADMIN_ID, AdminAction.PIN_PENALTY, 10L, "2026-12-01T00:00:00Z"); // 종료 시각은 포함하지 않는다
        save(ADMIN_ID, AdminAction.PIN_PENALTY, 10L, "2026-10-31T23:59:59Z"); // 기간 전
        save(OTHER_ADMIN_ID, AdminAction.PIN_PENALTY, 10L, "2026-11-10T00:00:00Z");
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void 기간_안의_로그를_최신순으로_조회한다() {
        Page<AdminActionLog> page = search(null, null, PageRequest.of(0, 10));

        assertThat(page.getContent()).extracting(AdminActionLog::getId)
                .containsExactly(emailView.getId(), newer.getId(), older.getId());
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void 액션과_대상_회원으로_거른다() {
        assertThat(search(AdminAction.PIN_PENALTY, null, PageRequest.of(0, 10)).getContent())
                .extracting(AdminActionLog::getId).containsExactly(older.getId());
        assertThat(search(null, 10L, PageRequest.of(0, 10)).getContent())
                .extracting(AdminActionLog::getId).containsExactly(emailView.getId(), older.getId());
    }

    @Test
    void 페이지를_나눠_조회한다() {
        Page<AdminActionLog> second = search(null, null, PageRequest.of(1, 2));

        assertThat(second.getContent()).extracting(AdminActionLog::getId).containsExactly(older.getId());
        assertThat(second.getTotalElements()).isEqualTo(3);
    }

    private Page<AdminActionLog> search(AdminAction action, Long targetMemberId, PageRequest pageable) {
        return adminActionLogQueryRepository.searchLogs(FROM, TO, ADMIN_ID, action, targetMemberId, pageable);
    }

    private AdminActionLog save(Long adminId, AdminAction action, Long targetMemberId, String createdAt) {
        AdminActionLog log = adminActionLogRepository.saveAndFlush(AdminActionLog.create(
                adminId, action, AdminActionTargetType.MEMBER, targetMemberId, targetMemberId, "요약", null, null));
        entityManager.createQuery("update AdminActionLog l set l.createdAt = :createdAt where l.id = :id")
                .setParameter("createdAt", Instant.parse(createdAt))
                .setParameter("id", log.getId())
                .executeUpdate();
        return log;
    }
}
