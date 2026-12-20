package com.example.plimap.domain.member.repository.query;

import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.member.dto.Pagination;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface MemberQueryRepository {

    Pagination<MemberFollowRow> findFollowersByMemberId(Long viewerId, Long memberId, String cursor, Integer pageSize);

    Pagination<MemberFollowRow> findFollowingByMemberId(Long viewerId, Long memberId, String cursor, Integer pageSize);

    Optional<Member> findVisibleActiveMember(Long targetMemberId, Long viewerId);

    Page<Member> searchMembers(String query, MemberStatus status, Pageable pageable);

    // 관리자 회원 목록 v2(ADM-05). 탈퇴 회원은 빼고, 내부 계정은 includeInternal일 때만 넣는다.
    Page<Member> searchMembersForAdmin(String query, MemberStatus status, AuthProvider provider, boolean includeInternal, Pageable pageable);

    Page<Member> findReportedMembers(PinReportFilter filter, Pageable pageable);

    Pagination<MemberSearchRow> searchActiveMembers(Long viewerId, String keyword, String cursor, Integer pageSize);

    List<MemberRecommendRow> getRecommendMembers(Long memberId);
}
