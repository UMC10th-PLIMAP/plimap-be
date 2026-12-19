package com.example.plimap.domain.member.service.query;

import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import com.example.plimap.domain.member.dto.GenreOption;
import com.example.plimap.domain.member.dto.Pagination;
import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.NicknameCheckFailReason;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface MemberQueryService {

    Member getActiveMember(Long memberId);

    Member getMemberById(Long memberId);

    Optional<Member> findMemberById(Long memberId);

    Page<Member> searchMembers(String query, MemberStatus status, Pageable pageable);

    // 관리자 회원 목록 v2(ADM-05). 탈퇴 회원은 빼고, 내부 계정은 includeInternal일 때만 넣는다.
    Page<Member> searchMembersForAdmin(String query, MemberStatus status, AuthProvider provider, boolean includeInternal, Pageable pageable);

    Page<Member> findReportedMembers(PinReportFilter filter, Pageable pageable);

    List<Member> findAllFollowers(Long memberId);

    boolean isFollowing(Long followerId, Long followingId);

    boolean isNicknameAvailable(String nickname);

    String pickAvailablePenaltyNickname();

    boolean isNicknameForbidden(String nickname);

    NicknameCheckFailReason checkNicknameFailReason(String nickname);

    MemberResponse.MyProfile getMyProfile(Long memberId);

    MemberResponse.OtherProfile getOtherProfile(Long viewerId, Long targetMemberId);

    Pagination<MemberResponse.FollowerItem> findFollowers(Long viewerId, Long memberId, String cursor, Integer pageSize);

    Pagination<MemberResponse.FollowingItem> findFollowing(Long viewerId, Long memberId, String cursor, Integer pageSize);

    List<MemberResponse.BlockedItem> findBlockedMembers(Long blockerId);

    // 뷰어에게 보이는 활성 회원(차단·신고 누적 숨김 제외). 없으면 PROFILE_NOT_VISIBLE.
    Member getVisibleMember(Long targetMemberId, Long viewerId);

    Pagination<MemberResponse.SearchItem> searchActiveMembers(Long viewerId, String keyword, String cursor, Integer pageSize);

    List<MemberResponse.MemberRecommend> getRecommendMembers(Long memberId);

    // 회원이 고른 장르 이름(표시 순서대로)
    List<String> findGenreNames(Long memberId);

    // 회원 ID별 닉네임. 없는(탈퇴한) 회원은 결과에 넣지 않는다.
    Map<Long, String> findNicknamesByIds(Collection<Long> memberIds);

    // 대시보드 실사용자 수(탈퇴·삭제·내부 계정·관리자 제외). joinedFrom 이후 가입한 회원만 센다.
    long countRealMembersJoinedSince(Instant joinedFrom);

    long countSuspendedRealMembers(Instant now);

    // [from, to) 기간의 사유별 탈퇴 수(내부 계정 제외)
    long countWithdrawals(WithdrawnBanReason reason, Instant from, Instant to);

    // 선택 가능한 플리맵 장르(활성, 표시 순서)
    List<GenreOption> findActiveGenres();
}
