package com.example.plimap.domain.member.service.command.impl;

import com.example.plimap.domain.member.converter.MemberConverter;
import com.example.plimap.domain.member.dto.request.MemberReqDTO;
import com.example.plimap.domain.member.dto.response.MemberResponse;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.entity.MemberFollow;
import com.example.plimap.domain.member.entity.MemberFollowId;
import com.example.plimap.domain.member.enums.BlockSource;
import com.example.plimap.domain.member.enums.MemberStatus;
import com.example.plimap.domain.member.enums.SuspensionPeriod;
import com.example.plimap.domain.member.event.MemberFollowedEvent;
import com.example.plimap.domain.member.event.MembersBlockedEvent;
import com.example.plimap.domain.member.event.MemberSuspendedEvent;
import com.example.plimap.domain.member.event.MemberSuspensionStartedEvent;
import com.example.plimap.domain.member.event.MemberSuspensionLiftedEvent;
import com.example.plimap.domain.member.event.OnboardingCompletedEvent;
import com.example.plimap.domain.member.event.MemberUnfollowedEvent;
import com.example.plimap.domain.member.event.ProfileImageDiscardedEvent;
import com.example.plimap.domain.member.exception.MemberErrorCode;
import com.example.plimap.domain.member.exception.MemberException;
import com.example.plimap.domain.member.repository.MemberBlockRepository;
import com.example.plimap.domain.member.repository.MemberFollowRepository;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.member.service.query.MemberQueryService;
import com.example.plimap.domain.pin.service.command.PinCommandService;
import com.example.plimap.domain.report.enums.ReportCategory;
import com.example.plimap.global.external.storage.ProfileImageObjectKeyGenerator;
import com.example.plimap.global.external.storage.ProfileImageStorage;
import com.example.plimap.global.external.storage.ProfileImageStorageException;
import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberCommandServiceImpl implements MemberCommandService {

    private static final long MAX_PROFILE_IMAGE_SIZE = 5 * 1024 * 1024;
    private static final MediaType IMAGE_WEBP = MediaType.parseMediaType("image/webp");

    private final MemberRepository memberRepository;
    private final MemberFollowRepository memberFollowRepository;
    private final MemberBlockRepository memberBlockRepository;
    private final PinCommandService pinCommandService;
    private final MemberQueryService memberQueryService;
    private final ApplicationEventPublisher eventPublisher;
    private final ProfileImageStorage profileImageStorage;
    private final ProfileImageObjectKeyGenerator profileImageObjectKeyGenerator;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Member getActiveMemberForUpdate(Long memberId) {
        return memberRepository.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .filter(member -> member.getStatus() == MemberStatus.ACTIVE)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    @Override
    @Transactional
    public Member completeOnboarding(Long memberId, MemberReqDTO.Onboarding request) {
        Member member = memberRepository.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));

        if (member.isOnboarded()) {
            throw new MemberException(MemberErrorCode.ALREADY_ONBOARDED);
        }

        if (memberQueryService.isNicknameForbidden(request.getNickname())) {
            throw new MemberException(MemberErrorCode.NICKNAME_FORBIDDEN_WORD);
        }
        if (!memberQueryService.isNicknameAvailable(request.getNickname())) {
            throw new MemberException(MemberErrorCode.NICKNAME_DUPLICATE);
        }

        try {
            member.completeOnboarding(request.getNickname());
            memberRepository.flush();
        } catch (DataIntegrityViolationException e) {
            // 동시에 같은 닉네임으로 온보딩을 완료하는 경우 사전 체크를 통과했더라도
            // DB의 대소문자 무시 유니크 인덱스(uk_member_nickname_ci)에서 최종적으로 걸러진다.
            throw new MemberException(MemberErrorCode.NICKNAME_DUPLICATE, e);
        }

        eventPublisher.publishEvent(new OnboardingCompletedEvent(memberId));
        return member;
    }

    @Override
    @Transactional
    public MemberResponse.Profile updateProfile(Long memberId, MemberReqDTO.UpdateProfile request) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));

        boolean nicknameChanged = request.nickname() != null
                && !request.nickname().equalsIgnoreCase(member.getNickname());
        if (nicknameChanged) {
            if (memberQueryService.isNicknameForbidden(request.nickname())) {
                throw new MemberException(MemberErrorCode.NICKNAME_FORBIDDEN_WORD);
            }
            if (!memberQueryService.isNicknameAvailable(request.nickname())) {
                throw new MemberException(MemberErrorCode.NICKNAME_DUPLICATE);
            }
        }

        try {
            member.updateProfile(request.nickname(), request.name(), request.introduction());
            memberRepository.flush();
        } catch (DataIntegrityViolationException e) {
            if (!nicknameChanged) {
                throw e;
            }
            // 동시에 같은 닉네임으로 변경하는 경우 사전 체크를 통과했더라도
            // DB의 대소문자 무시 유니크 인덱스(uk_member_nickname_ci)에서 최종적으로 걸러진다.
            throw new MemberException(MemberErrorCode.NICKNAME_DUPLICATE, e);
        }

        String profileImageUrl = profileImageStorage.getPublicUrlOrNull(member.getProfileImageObjectKey());
        return MemberConverter.toProfile(member, profileImageUrl);
    }

    @Override
    public MemberResponse.ProfileImage uploadProfileImage(Long memberId, MultipartFile image) {
        // 의도적으로 @Transactional을 붙이지 않는다: Supabase 업로드/삭제는 네트워크 I/O라
        // 트랜잭션으로 묶으면 DB 커넥션을 오래 점유하고, 커밋 전에 이전 이미지를 지우면
        // 커밋 실패 시 DB는 이전 objectKey를 가리키는데 실제 객체는 이미 삭제된 상태가 된다.
        // findById/saveAndFlush는 Spring Data JPA가 각각 자체 트랜잭션으로 짧게 처리하므로,
        // 이전 이미지 삭제는 이 DB 갱신이 실제로 커밋된 뒤에만 실행된다.
        validateImageMetadata(image);
        byte[] content = readContent(image);
        validateWebpSignature(content);

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        String oldObjectKey = member.getProfileImageObjectKey();

        String newObjectKey = profileImageObjectKeyGenerator.generate(memberId);
        try {
            profileImageStorage.upload(newObjectKey, content, IMAGE_WEBP);
        } catch (ProfileImageStorageException e) {
            throw new MemberException(MemberErrorCode.PROFILE_IMAGE_UPLOAD_FAILED, e);
        }

        // 엔티티 전체를 저장하지 않고 이미지 키만 바꾼다. 업로드 중 관리자 벌점 등으로 회원이 바뀌었으면
        // 그 변경을 덮어쓰지 않도록 저장하지 않고 실패시킨다.
        try {
            int updated = memberRepository.replaceProfileImageObjectKeyIfUnchanged(
                    memberId, member.getStatus(), oldObjectKey == null ? "" : oldObjectKey, newObjectKey, Instant.now());
            if (updated == 0) {
                throw new MemberException(MemberErrorCode.PROFILE_IMAGE_CONFLICT);
            }
        } catch (RuntimeException persistenceException) {
            deleteNewProfileImageAfterPersistenceFailure(newObjectKey, persistenceException);
            throw persistenceException;
        }

        if (oldObjectKey != null) {
            try {
                profileImageStorage.delete(oldObjectKey);
            } catch (ProfileImageStorageException e) {
                log.warn("이전 프로필 이미지 삭제 실패: objectKey={}", oldObjectKey, e);
            }
        }

        URI publicUrl = profileImageStorage.getPublicUrl(newObjectKey);
        return MemberConverter.toProfileImage(newObjectKey, publicUrl);
    }

    @Override
    public void removeProfileImage(Long memberId) {
        // uploadProfileImage와 동일한 이유로 @Transactional을 붙이지 않는다: 스토리지 삭제는
        // DB 갱신이 실제로 커밋된 뒤에만 실행되어야 커밋 실패 시 파일이 먼저 사라지는 불일치를 막는다.
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        String oldObjectKey = member.getProfileImageObjectKey();
        if (oldObjectKey == null) {
            throw new MemberException(MemberErrorCode.PROFILE_IMAGE_NOT_FOUND);
        }

        member.removeProfileImage();
        memberRepository.saveAndFlush(member);

        try {
            profileImageStorage.delete(oldObjectKey);
        } catch (ProfileImageStorageException e) {
            log.warn("프로필 이미지 삭제 실패: objectKey={}", oldObjectKey, e);
        }
    }

    private void deleteNewProfileImageAfterPersistenceFailure(
            String newObjectKey,
            RuntimeException persistenceException
    ) {
        try {
            profileImageStorage.delete(newObjectKey);
        } catch (ProfileImageStorageException cleanupException) {
            persistenceException.addSuppressed(cleanupException);
            log.warn(
                    "프로필 이미지 DB 반영 실패 후 신규 이미지 삭제 실패: objectKey={}",
                    newObjectKey,
                    cleanupException
            );
        }
    }

    private void validateImageMetadata(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new MemberException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
        if (image.getSize() > MAX_PROFILE_IMAGE_SIZE) {
            throw new MemberException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
        if (!IMAGE_WEBP.equals(parseContentType(image.getContentType()))) {
            throw new MemberException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
    }

    private byte[] readContent(MultipartFile image) {
        try {
            return image.getBytes();
        } catch (IOException e) {
            throw new MemberException(MemberErrorCode.INVALID_PROFILE_IMAGE, e);
        }
    }

    private void validateWebpSignature(byte[] content) {
        if (!hasWebpSignature(content)) {
            throw new MemberException(MemberErrorCode.INVALID_PROFILE_IMAGE);
        }
    }

    private MediaType parseContentType(String contentType) {
        try {
            return contentType == null ? null : MediaType.parseMediaType(contentType);
        } catch (InvalidMediaTypeException e) {
            return null;
        }
    }

    private boolean hasWebpSignature(byte[] content) {
        if (content.length < 12) {
            return false;
        }
        boolean hasRiffHeader = content[0] == 'R' && content[1] == 'I' && content[2] == 'F' && content[3] == 'F';
        boolean hasWebpMarker = content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P';
        return hasRiffHeader && hasWebpMarker;
    }

    @Override
    @Transactional
    public void follow(Long followerId, Long followingId) {
        if (followerId.equals(followingId)) {
            throw new MemberException(MemberErrorCode.CANNOT_FOLLOW_SELF);
        }

        Member[] pair = lockMemberPair(followerId, followingId);
        Member follower = pair[0];
        Member following = pair[1];

        // 차단 관계에서는 서로 보이지 않으므로 프로필 조회와 같은 "볼 수 없는 프로필"로 응답한다.
        if (memberBlockRepository.existsBetween(followerId, followingId)) {
            throw new MemberException(MemberErrorCode.PROFILE_NOT_VISIBLE);
        }

        MemberFollowId id = new MemberFollowId(followerId, followingId);
        if (memberFollowRepository.existsById(id)) {
            throw new MemberException(MemberErrorCode.ALREADY_FOLLOWING);
        }

        MemberFollowedEvent event = new MemberFollowedEvent(followerId, followingId);
        try {
            memberFollowRepository.saveAndFlush(MemberFollow.create(follower, following));
        } catch (DataIntegrityViolationException e) {
            // 동시에 같은 대상을 팔로우하는 경우 사전 체크를 통과했더라도
            // 복합 PK(pk_member_follow)에서 최종적으로 걸러진다.
            throw new MemberException(MemberErrorCode.ALREADY_FOLLOWING, e);
        }

        memberFollowRepository.recordNotificationEvent(followerId, followingId, event.eventId());
        eventPublisher.publishEvent(event);
    }

    @Override
    @Transactional
    public void unfollow(Long followerId, Long followingId) {
        if (followerId.equals(followingId)) {
            throw new MemberException(MemberErrorCode.CANNOT_UNFOLLOW_SELF);
        }

        memberRepository.findByIdAndDeletedAtIsNullForUpdate(Math.min(followerId, followingId));
        memberRepository.findByIdAndDeletedAtIsNullForUpdate(Math.max(followerId, followingId));
        long deletedCount = memberFollowRepository.deleteByIdFollowerIdAndIdFollowingId(followerId, followingId);
        if (deletedCount == 0) {
            throw new MemberException(MemberErrorCode.NOT_FOLLOWING);
        }
        eventPublisher.publishEvent(new MemberUnfollowedEvent(followerId, followingId));
    }

    @Override
    @Transactional
    public void block(Long blockerId, Long blockedId) {
        blockInternal(blockerId, blockedId, BlockSource.MANUAL);
    }

    @Override
    @Transactional
    public void blockInternal(Long blockerId, Long blockedId, BlockSource source) {
        if (blockerId.equals(blockedId)) {
            throw new MemberException(MemberErrorCode.CANNOT_BLOCK_SELF);
        }

        lockMemberPair(blockerId, blockedId);

        // 팔로우(양방향)와 서로 누른 좋아요를 지운 뒤 차단 기록을 저장한다. 한 트랜잭션이라 중간 실패 시 전부 롤백된다.
        memberFollowRepository.deleteByIdFollowerIdAndIdFollowingId(blockerId, blockedId);
        memberFollowRepository.deleteByIdFollowerIdAndIdFollowingId(blockedId, blockerId);
        pinCommandService.deleteMutualLikes(blockerId, blockedId);

        // MemberBlock은 ID를 직접 지정해 save()가 merge로 동작하므로(중복을 조용히 덮어씀) INSERT 전용 쿼리를 쓴다.
        // 이미 차단했거나 동시에 같은 요청이 들어오면 0건이 삽입되고, 예외로 트랜잭션 전체(팔로우·좋아요 삭제 포함)가 롤백된다.
        if (memberBlockRepository.insertIfAbsent(blockerId, blockedId, source.name()) == 0) {
            throw new MemberException(MemberErrorCode.ALREADY_BLOCKED);
        }
        eventPublisher.publishEvent(new MembersBlockedEvent(blockerId, blockedId));
    }

    // 같은 두 회원에 대한 팔로우와 차단이 동시에 실행되면 차단 뒤에도 팔로우 행이 남을 수 있다.
    // 두 회원 행을 ID 오름차순으로 잠가(교착 방지) 먼저 잡은 쪽이 커밋될 때까지 다른 쪽이 기다리게 한다.
    // 반환 배열은 인자 순서(first, second)를 따른다.
    private Member[] lockMemberPair(Long firstId, Long secondId) {
        boolean firstIsLower = firstId < secondId;
        Member lower = lockActiveMember(firstIsLower ? firstId : secondId);
        Member higher = lockActiveMember(firstIsLower ? secondId : firstId);
        return firstIsLower ? new Member[]{lower, higher} : new Member[]{higher, lower};
    }

    private Member lockActiveMember(Long memberId) {
        return memberRepository.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    @Override
    @Transactional
    public void unblock(Long blockerId, Long blockedId) {
        // 차단 기록만 지운다. 차단할 때 삭제된 팔로우·좋아요는 복원하지 않는다.
        long deletedCount = memberBlockRepository.deleteByIdBlockerIdAndIdBlockedId(blockerId, blockedId);
        if (deletedCount == 0) {
            throw new MemberException(MemberErrorCode.NOT_BLOCKED);
        }
    }

    @Override
    @Transactional
    public void increaseReportCount(Long memberId) {
        memberRepository.increaseReportCount(memberId);
    }

    @Override
    @Transactional
    public void decreaseReportCount(Long memberId) {
        memberRepository.decreaseReportCount(memberId);
    }

    @Override
    @Transactional
    public boolean applySanction(Long memberId, SuspensionPeriod period, ReportCategory reasonCategory, String reasonDetail) {
        // PESSIMISTIC_WRITE로 조회해 동시에 들어온 벌점 부여 요청이 서로의 증가분을
        // 덮어쓰지 않도록 직렬화한다(같은 회원에 대한 두 번째 요청은 첫 번째가 커밋될 때까지 대기).
        Member member = memberRepository.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        MemberStatus previousStatus = member.getStatus();
        boolean withdrawalRequired = member.applySanction(period, reasonCategory, reasonDetail);
        memberRepository.save(member);
        if (member.getStatus() == MemberStatus.SUSPENDED && !withdrawalRequired) {
            eventPublisher.publishEvent(new MemberSuspendedEvent(memberId));
            if (previousStatus == MemberStatus.ACTIVE) {
                eventPublisher.publishEvent(new MemberSuspensionStartedEvent(memberId, java.util.UUID.randomUUID()));
            }
        }
        return withdrawalRequired;
    }

    @Override
    @Transactional
    public boolean applyPenalty(Long memberId, ReportCategory reasonCategory, String reasonDetail) {
        // applySanction과 같이 잠금 조회로 동시 벌점의 증가분이 서로 덮어쓰지 않게 한다.
        Member member = memberRepository.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        MemberStatus previousStatus = member.getStatus();
        boolean withdrawalRequired = member.applyPenalty(reasonCategory, reasonDetail);
        memberRepository.save(member);
        if (member.getStatus() == MemberStatus.SUSPENDED && !withdrawalRequired) {
            eventPublisher.publishEvent(new MemberSuspendedEvent(memberId));
            if (previousStatus == MemberStatus.ACTIVE) {
                eventPublisher.publishEvent(new MemberSuspensionStartedEvent(memberId, java.util.UUID.randomUUID()));
            }
        }
        return withdrawalRequired;
    }

    @Override
    @Transactional
    public void penalizeProfile(Long memberId, String newNickname) {
        // 읽는 시점에 잠가야 이후 applyPenalty가 같은 영속성 컨텍스트의 오래된 벌점 값을 쓰지 않는다.
        Member member = memberRepository.findByIdAndDeletedAtIsNullForUpdate(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        String oldObjectKey = member.getProfileImageObjectKey();

        try {
            member.penalizeProfile(newNickname);
            memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new MemberException(MemberErrorCode.NICKNAME_DUPLICATE, e);
        }
        if (oldObjectKey != null) {
            eventPublisher.publishEvent(new ProfileImageDiscardedEvent(oldObjectKey));
        }
    }

    @Override
    @Transactional
    public void changeInternal(Long memberId, boolean internal) {
        if (memberRepository.updateInternal(memberId, internal) == 0) {
            throw new MemberException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
    }

    @Override
    @Transactional
    public void recordActivity(Long memberId) {
        memberRepository.updateLastActiveAt(memberId, Instant.now());
    }

    @Override
    @Transactional
    public Member liftSuspension(Long memberId) {
        boolean lifted = memberRepository.liftExpiredSuspension(memberId, Instant.now()) == 1;
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        if (lifted) {
            eventPublisher.publishEvent(new MemberSuspensionLiftedEvent(member));
        }
        return member;
    }

    @Override
    @Transactional
    public void replacePenalizedNickname(Long memberId, String newNickname) {
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));

        try {
            member.replaceNicknameForPenalty(newNickname);
            memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new MemberException(MemberErrorCode.NICKNAME_DUPLICATE, e);
        }
    }

    @Override
    @Transactional
    public void resetReportCount(Long memberId) {
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));
        member.resetReportCount();
        memberRepository.save(member);
    }

    @Override
    @Transactional
    public void regenerateNickname(Long memberId, String newNickname) {
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new MemberException(MemberErrorCode.MEMBER_NOT_FOUND));

        try {
            member.regenerateNickname(newNickname);
            memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new MemberException(MemberErrorCode.NICKNAME_DUPLICATE, e);
        }
    }
}
