package com.example.plimap.domain.member.service.command;

import com.example.plimap.domain.member.dto.request.MemberReqDTO;
import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.enums.BlockSource;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.report.enums.ReportCategory;
import org.springframework.web.multipart.MultipartFile;

public interface MemberCommandService {

    Member getActiveMemberForUpdate(Long memberId);

    Member completeOnboarding(Long memberId, MemberReqDTO.Onboarding request);

    MemberResponse.Profile updateProfile(Long memberId, MemberReqDTO.UpdateProfile request);

    MemberResponse.ProfileImage uploadProfileImage(Long memberId, MultipartFile image);

    void removeProfileImage(Long memberId);

    void follow(Long followerId, Long followingId);

    void unfollow(Long followerId, Long followingId);

    void block(Long blockerId, Long blockedId);

    // 직접 차단과 신고 시 자동 차단이 공유하는 처리(팔로우·좋아요 삭제 + 차단 기록 저장)
    void blockInternal(Long blockerId, Long blockedId, BlockSource source);

    void unblock(Long blockerId, Long blockedId);

    void increaseReportCount(Long memberId);

    void decreaseReportCount(Long memberId);

    // 반환값이 true면 자동 탈퇴 대상이다. 탈퇴(하드 삭제)는 MemberWithdrawalCommandService가 처리한다.
    boolean applySanction(Long memberId, SuspensionPeriod period, ReportCategory reasonCategory, String reasonDetail);

    // 벌점 단계로 정지 기간을 정한다. 반환값이 true면 자동 탈퇴 대상이다.
    boolean applyPenalty(Long memberId, ReportCategory reasonCategory, String reasonDetail);

    // 사진·자기소개를 지우고 닉네임을 바꾼다. 사진 파일은 커밋 이후에 지운다.
    void penalizeProfile(Long memberId, String newNickname);

    Member liftSuspension(Long memberId);

    void replacePenalizedNickname(Long memberId, String newNickname);

    void resetReportCount(Long memberId);

    void regenerateNickname(Long memberId, String newNickname);

    // 내부 계정 지정·해제(ADM-05). 탈퇴 회원은 대상이 아니다.
    void changeInternal(Long memberId, boolean internal);

    // 로그인·토큰 재발급 때 최근 접속 시각을 남긴다(ADM-05).
    void recordActivity(Long memberId);
}
