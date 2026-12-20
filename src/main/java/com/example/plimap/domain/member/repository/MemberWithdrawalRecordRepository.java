package com.example.plimap.domain.member.repository;

import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import com.example.plimap.domain.member.entity.MemberWithdrawalRecord;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberWithdrawalRecordRepository extends JpaRepository<MemberWithdrawalRecord, Long> {

    long countByReasonAndWithdrawnAtGreaterThanEqualAndWithdrawnAtLessThan(
            WithdrawnBanReason reason, Instant from, Instant to);
}
