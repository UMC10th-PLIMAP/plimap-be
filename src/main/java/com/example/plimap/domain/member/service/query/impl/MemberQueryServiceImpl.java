package com.example.plimap.domain.member.service.query.impl;

import com.example.plimap.domain.auth.enums.AuthProvider;
import com.example.plimap.domain.auth.enums.WithdrawnBanReason;
import com.example.plimap.domain.member.NicknameOrder;
import com.example.plimap.domain.member.converter.MemberConverter;
import com.example.plimap.domain.member.dto.GenreOption;
import com.example.plimap.domain.member.dto.Pagination;
import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.entity.MemberBlock;
import com.example.plimap.domain.member.entity.MemberFollow;
import com.example.plimap.domain.member.entity.MemberFollowId;
import com.example.plimap.domain.member.entity.QMemberGenre;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.NicknameCheckFailReason;
import com.example.plimap.domain.member.exception.MemberErrorCode;
import com.example.plimap.domain.member.exception.MemberException;
import com.example.plimap.domain.member.repository.GenreRepository;
import com.example.plimap.domain.member.repository.MemberBlockRepository;
import com.example.plimap.domain.member.repository.MemberFollowRepository;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.repository.MemberWithdrawalRecordRepository;
import com.example.plimap.domain.member.repository.query.MemberFollowRow;
import com.example.plimap.domain.member.repository.query.MemberQueryRepository;
import com.example.plimap.domain.member.repository.query.MemberRecommendRow;
import com.example.plimap.domain.member.repository.query.MemberSearchRow;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.pin.enums.PinReportFilter;
import com.example.plimap.domain.pin.service.query.PinQueryService;
import com.example.plimap.domain.report.service.query.ReportQueryService;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import com.querydsl.core.Tuple;
import com.querydsl.jpa.impl.JPAQueryFactory;
import com.vane.badwordfiltering.BadWordFiltering;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberQueryServiceImpl implements MemberQueryService {

    private static final int NICKNAME_MIN_LENGTH = 2;
    private static final int NICKNAME_MAX_LENGTH = 10;
    private static final Pattern NICKNAME_FORMAT = Pattern.compile("^[가-힣A-Za-z0-9]+$");
    // BadWordFiltering.check()는 대소문자를 구분하는 완전 일치 substring 검사라 브랜드 사칭 방지용 단어는 별도로 대소문자 무시 검사한다.
    private static final List<String> CUSTOM_FORBIDDEN_WORDS = List.of("plimap", "플리맵운영자", "플리맵사용자");
    // 벌점 닉네임 = 수식어 + 동물(정책 1-6). 20 × 38 = 760 조합이고 가장 긴 조합도 6자라 닉네임 제약(7자) 안에 든다.
    private static final List<String> PENALTY_NICKNAME_MODIFIERS = List.of(
            "착한", "순한", "쫄은", "머쓱", "흠칫", "예쁜", "슬픈", "못된", "멋진", "참한",
            "귀한", "수려한", "얌전한", "조용한", "순해진", "뉘우친", "소심한", "뻘쭘한", "울먹인", "배고픈"
    );
    private static final List<String> PENALTY_NICKNAME_ANIMALS = List.of(
            "뱁새", "참새", "제비", "까치", "타조", "백조", "매", "꿩", "기러기", "펭귄",
            "파랑새", "종달새", "꾀꼬리", "비둘기", "갈매기", "꿀벌", "나비", "여치", "매미", "나방",
            "누에", "풍뎅이", "굼벵이", "애벌레", "번데기", "곰", "말", "양", "개", "염소",
            "늑대", "미어캣", "쿼카", "낙타", "고양이", "햄스터", "돼지", "소"
    );

    private final MemberRepository memberRepository;
    private final MemberFollowRepository memberFollowRepository;
    private final MemberBlockRepository memberBlockRepository;
    private final MemberQueryRepository memberQueryRepository;
    private final ProfileImageStorage profileImageStorage;
    private final PinQueryService pinQueryService;
    private final ReportQueryService reportQueryService;
    private final BadWordFiltering badWordFiltering = new BadWordFiltering();
    private final MemberConverter memberConverter;
    private final JPAQueryFactory queryFactory;
    private final MemberWithdrawalRecordRepository memberWithdrawalRecordRepository;
    private final GenreRepository genreRepository;

    @Override
    public Member getActiveMember(Long memberId) {
        return memberRepository.findByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    @Override
    public Member getMemberById(Long memberId) {
        return findMemberById(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    @Override
    public Optional<Member> findMemberById(Long memberId) {
        return memberRepository.findById(memberId);
    }

    @Override
    public Page<Member> searchMembers(String query, MemberStatus status, Pageable pageable) {
        return memberQueryRepository.searchMembers(query, status, pageable);
    }

    @Override
    public Page<Member> searchMembersForAdmin(String query, MemberStatus status, AuthProvider provider,
                                              boolean includeInternal, Pageable pageable) {
        return memberQueryRepository.searchMembersForAdmin(query, status, provider, includeInternal, pageable);
    }

    @Override
    public Page<Member> findReportedMembers(PinReportFilter filter, Pageable pageable) {
        return memberQueryRepository.findReportedMembers(filter, pageable);
    }

    @Override
    public List<Member> findAllFollowers(Long memberId) {
        return memberFollowRepository.findAllByIdFollowingId(memberId, MemberStatus.ACTIVE).stream()
                .map(MemberFollow::getFollower)
                .toList();
    }

    @Override
    public boolean isFollowing(Long followerId, Long followingId) {
        return memberFollowRepository.existsById(new MemberFollowId(followerId, followingId));
    }

    @Override
    public boolean isNicknameAvailable(String nickname) {
        return !memberRepository.existsByNicknameIgnoreCaseAndDeletedAtIsNull(nickname);
    }

    @Override
    public String pickAvailablePenaltyNickname() {
        List<String> candidates = new ArrayList<>();
        for (String modifier : PENALTY_NICKNAME_MODIFIERS) {
            for (String animal : PENALTY_NICKNAME_ANIMALS) {
                candidates.add(modifier + animal);
            }
        }
        Collections.shuffle(candidates);
        // ponytail: 조합마다 사용 여부를 1건씩 조회한다. 사용 중인 조합이 많아지면 한 번에 조회하도록 바꾼다.
        for (String candidate : candidates) {
            if (isNicknameAvailable(candidate)) {
                return candidate;
            }
        }
        // 760 조합이 모두 사용 중이면 수식어·동물 목록을 늘려야 한다.
        throw new MemberException(MemberErrorCode.PENALTY_NICKNAME_POOL_EXHAUSTED);
    }

    @Override
    public boolean isNicknameForbidden(String nickname) {
        String lowerNickname = nickname.toLowerCase(Locale.ROOT);
        return badWordFiltering.check(nickname) || CUSTOM_FORBIDDEN_WORDS.stream().anyMatch(lowerNickname::contains);
    }

    @Override
    public NicknameCheckFailReason checkNicknameFailReason(String nickname) {
        if (nickname.length() < NICKNAME_MIN_LENGTH) {
            return NicknameCheckFailReason.TOO_SHORT;
        }
        if (nickname.length() > NICKNAME_MAX_LENGTH) {
            return NicknameCheckFailReason.TOO_LONG;
        }
        if (!NICKNAME_FORMAT.matcher(nickname).matches()) {
            return NicknameCheckFailReason.INVALID_FORMAT;
        }
        if (isNicknameForbidden(nickname)) {
            return NicknameCheckFailReason.FORBIDDEN_WORD;
        }
        if (!isNicknameAvailable(nickname)) {
            return NicknameCheckFailReason.DUPLICATE;
        }
        return null;
    }

    @Override
    public MemberResponse.MyProfile getMyProfile(Long memberId) {
        // 정지/탈퇴 회원도 자신의 상태(status/suspendedUntil/제재사유)를 조회할 수 있어야 하므로
        // 상태를 필터링하는 getActiveMember() 대신 상태 무관 조회를 사용한다.
        Member member = getMemberById(memberId);
        long followerCount = memberFollowRepository.countByIdFollowingId(memberId);
        long followingCount = memberFollowRepository.countByIdFollowerId(memberId);
        long pinCount = pinQueryService.countPinsByMemberId(memberId);
        boolean pinRegisteredToday = pinQueryService.hasRegisteredPinToday(memberId);
        String profileImageUrl = profileImageStorage.getPublicUrlOrNull(member.getProfileImageObjectKey());
        return MemberConverter.toMyProfile(member, profileImageUrl, followerCount, followingCount, pinCount, pinRegisteredToday);
    }

    @Override
    public MemberResponse.OtherProfile getOtherProfile(Long viewerId, Long targetMemberId) {
        if (viewerId.equals(targetMemberId)) {
            throw new MemberException(MemberErrorCode.CANNOT_VIEW_SELF_PROFILE);
        }

        Member member = getVisibleActiveMember(targetMemberId, viewerId);
        long followerCount = memberFollowRepository.countByIdFollowingId(targetMemberId);
        long followingCount = memberFollowRepository.countByIdFollowerId(targetMemberId);
        boolean isFollowing = memberFollowRepository.existsById(new MemberFollowId(viewerId, targetMemberId));
        boolean isFollowingViewer = memberFollowRepository.existsById(new MemberFollowId(targetMemberId, viewerId));
        long pinCount = pinQueryService.countPinsByMemberId(targetMemberId);
        String profileImageUrl = profileImageStorage.getPublicUrlOrNull(member.getProfileImageObjectKey());
        boolean reportedByMe = reportQueryService.existsMemberReport(viewerId, targetMemberId);
        return MemberConverter.toOtherProfile(member, profileImageUrl, followerCount, followingCount, isFollowing, isFollowingViewer, pinCount, reportedByMe);
    }

    @Override
    public Pagination<MemberResponse.FollowerItem> findFollowers(Long viewerId, Long memberId, String cursor, Integer pageSize) {
        getVisibleActiveMember(memberId, viewerId);
        Pagination<MemberFollowRow> rows = memberQueryRepository.findFollowersByMemberId(viewerId, memberId, cursor, pageSize);

        List<MemberResponse.FollowerItem> data = rows.data().stream()
                .map(row -> MemberConverter.toFollowerItem(row, profileImageStorage.getPublicUrlOrNull(row.profileImageObjectKey())))
                .toList();

        return MemberConverter.toPagination(data, rows.nextCursor(), rows.hasNext(), rows.pageSize());
    }

    @Override
    public Pagination<MemberResponse.FollowingItem> findFollowing(Long viewerId, Long memberId, String cursor, Integer pageSize) {
        getVisibleActiveMember(memberId, viewerId);
        Pagination<MemberFollowRow> rows = memberQueryRepository.findFollowingByMemberId(viewerId, memberId, cursor, pageSize);

        List<MemberResponse.FollowingItem> data = rows.data().stream()
                .map(row -> MemberConverter.toFollowingItem(row, profileImageStorage.getPublicUrlOrNull(row.profileImageObjectKey())))
                .toList();

        return MemberConverter.toPagination(data, rows.nextCursor(), rows.hasNext(), rows.pageSize());
    }

    @Override
    public List<MemberResponse.BlockedItem> findBlockedMembers(Long blockerId) {
        // ponytail: 차단 목록은 수십 건 규모라 페이지네이션 없이 전부 내려준다. 많아지면 커서 페이지네이션 추가.
        return memberBlockRepository.findAllByBlockerId(blockerId).stream()
                .map(MemberBlock::getBlocked)
                .sorted(Comparator.comparing(Member::getNickname, NicknameOrder.KOREAN_FIRST))
                .map(member -> new MemberResponse.BlockedItem(
                        member.getId(),
                        member.getNickname(),
                        profileImageStorage.getPublicUrlOrNull(member.getProfileImageObjectKey())))
                .toList();
    }

    @Override
    public Pagination<MemberResponse.SearchItem> searchActiveMembers(Long viewerId, String keyword, String cursor, Integer pageSize) {
        Pagination<MemberSearchRow> rows = memberQueryRepository.searchActiveMembers(viewerId, keyword, cursor, pageSize);

        List<MemberResponse.SearchItem> data = rows.data().stream()
                .map(row -> MemberConverter.toSearchItem(row, profileImageStorage.getPublicUrlOrNull(row.profileImageObjectKey())))
                .toList();

        return MemberConverter.toPagination(data, rows.nextCursor(), rows.hasNext(), rows.pageSize());
    }

    @Override
    public List<MemberResponse.MemberRecommend> getRecommendMembers(Long memberId) {
        List<MemberRecommendRow> rows = memberQueryRepository.getRecommendMembers(memberId);

        List<Long> memberIds = rows.stream()
                .map(MemberRecommendRow::id)
                .toList();

        Map<Long, List<String>> genresMap = memberIds.isEmpty()
                ? Map.of()
                : getMemberGenres(memberIds);

        return rows.stream()
                .map(row -> memberConverter.toMemberRecommend(
                        row,
                        genresMap.getOrDefault(row.id(), List.of())
                ))
                .toList();
    }

    @Override
    public Member getVisibleMember(Long targetMemberId, Long viewerId) {
        return getVisibleActiveMember(targetMemberId, viewerId);
    }

    private Member getVisibleActiveMember(Long targetMemberId, Long viewerId) {
        // 차단·신고 누적 숨김·탈퇴·없음을 구분하지 않고 같은 안내를 준다(정책 1-3 "볼 수 없는 프로필 안내").
        return memberQueryRepository.findVisibleActiveMember(targetMemberId, viewerId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.PROFILE_NOT_VISIBLE));
    }

    @Override
    public List<String> findGenreNames(Long memberId) {
        return getMemberGenres(List.of(memberId)).getOrDefault(memberId, List.of());
    }

    @Override
    public Map<Long, String> findNicknamesByIds(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        // 온보딩 전(닉네임 없음)·삭제·탈퇴 회원은 빼서 호출부가 닉네임을 null로 받게 한다. toMap은 null 값을 받지 않는다.
        return memberRepository.findAllById(memberIds).stream()
                .filter(member -> member.getNickname() != null)
                .filter(member -> member.getDeletedAt() == null && member.getStatus() != MemberStatus.WITHDRAWN)
                .collect(Collectors.toMap(Member::getId, Member::getNickname));
    }

    @Override
    public long countRealMembersJoinedSince(Instant joinedFrom) {
        return memberRepository.countRealMembersJoinedSince(joinedFrom);
    }

    @Override
    public long countSuspendedRealMembers(Instant now) {
        return memberRepository.countSuspendedRealMembers(now);
    }

    @Override
    public long countWithdrawals(WithdrawnBanReason reason, Instant from, Instant to) {
        return memberWithdrawalRecordRepository.countByReasonAndWithdrawnAtGreaterThanEqualAndWithdrawnAtLessThan(
                reason, from, to);
    }

    private Map<Long, List<String>> getMemberGenres(List<Long> memberIds) {
        QMemberGenre memberGenre = QMemberGenre.memberGenre;

        List<Tuple> results = queryFactory
                .select(
                        memberGenre.member.id,
                        memberGenre.genre.name
                )
                .from(memberGenre)
                .where(memberGenre.member.id.in(memberIds))
                .orderBy(memberGenre.displayOrder.asc())
                .fetch();

        Map<Long, List<String>> genresMap = new HashMap<>();

        for (Tuple result : results) {
            Long id = result.get(memberGenre.member.id);
            String genreName = result.get(memberGenre.genre.name);

            genresMap.computeIfAbsent(id, key -> new ArrayList<>())
                    .add(genreName);
        }

        return genresMap;
    }

    @Override
    public List<GenreOption> findActiveGenres() {
        return genreRepository.findActiveOrderByDisplayOrder().stream()
                .map(genre -> new GenreOption(genre.getId(), genre.getName()))
                .toList();
    }
}
