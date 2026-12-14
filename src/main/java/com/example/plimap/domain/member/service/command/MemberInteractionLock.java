package com.example.plimap.domain.member.service.command;

import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MemberInteractionLock {

    private final JdbcClient jdbc;

    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(Collection<Long> memberIds) {
        List<Long> orderedIds = memberIds.stream().distinct().sorted().toList();
        jdbc.sql("""
                SELECT id FROM member WHERE id IN (:ids)
                ORDER BY id FOR NO KEY UPDATE
                """).param("ids", orderedIds).query(Long.class).list();
    }
}
