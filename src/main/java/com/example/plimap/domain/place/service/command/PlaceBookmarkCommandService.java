package com.example.plimap.domain.place.service.command;

import com.example.plimap.domain.member.service.command.MemberInteractionLock;
import com.example.plimap.domain.notification.service.command.NotificationCommandService;
import com.example.plimap.domain.place.dto.response.PlaceResponse;
import com.example.plimap.domain.place.exception.PlaceErrorCode;
import com.example.plimap.domain.place.exception.PlaceException;
import com.example.plimap.domain.place.repository.PlaceBookmarkRepository;
import com.example.plimap.domain.place.repository.PlaceFirstPinRepository;
import com.example.plimap.domain.place.repository.PlaceFirstPinRepository.Target;
import com.example.plimap.domain.place.repository.PlaceRepository;
import com.example.plimap.global.visibility.Visibility;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

@Service
@RequiredArgsConstructor
public class PlaceBookmarkCommandService {

    private static final List<Integer> MILESTONES = List.of(1, 5, 10, 50, 100);

    private final PlaceRepository places;
    private final PlaceBookmarkRepository bookmarks;
    private final PlaceFirstPinRepository firstPins;
    private final MemberInteractionLock members;
    private final NotificationCommandService notifications;
    private final TransactionOperations transactions;

    @Value("${plimap.notification.pin-save-enabled:false}")
    private boolean enabled;

    public PlaceResponse.BookmarkResult changeBookmark(Long memberId, Long placeId, boolean saved) {
        // An unregistered place can acquire a first PIN while the request waits for its lock.
        // Drop the transaction before reacquiring the member and PIN locks in order.
        for (int attempt = 0; attempt < 3; attempt++) {
            BookmarkAttempt result = transactions.execute(status -> {
                if (!enabled && (saved || !notifications.hasFirstSaveToWithdraw(placeId, memberId))) {
                    updateBookmark(memberId, placeId, saved);
                    return new BookmarkAttempt(true, null);
                }
                Target before = firstPins.findActive(placeId).orElse(null);
                members.lock(before == null ? List.of(memberId) : List.of(memberId, before.ownerId()));
                if (before != null && !firstPins.tryLockPin(before.pinId())) {
                    status.setRollbackOnly();
                    return new BookmarkAttempt(false, before.pinId());
                }
                firstPins.lockPlace(placeId);
                Target target = firstPins.findActive(placeId).orElse(null);
                if (target != null && (before == null || !Objects.equals(before.pinId(), target.pinId()))) {
                    status.setRollbackOnly();
                    return new BookmarkAttempt(false, null);
                }

                int changed = updateBookmark(memberId, placeId, saved);
                if (changed == 1 && target != null && !memberId.equals(target.ownerId())) {
                    if (saved && enabled) {
                        onSaved(placeId, target, memberId);
                    } else if (!saved) {
                        notifications.withdrawFirstSave(target.ownerId(), memberId, target.pinId());
                    }
                }
                return new BookmarkAttempt(true, null);
            });
            if (result.completed()) {
                return new PlaceResponse.BookmarkResult(placeId, saved);
            }
            if (result.busyPinId() != null) {
                // 탈퇴의 신고 정리는 PIN을 잡은 뒤 피신고 회원을 갱신할 수 있다.
                // 회원 락을 해제한 별도 트랜잭션에서만 PIN을 기다린다.
                transactions.executeWithoutResult(status -> firstPins.lockPin(result.busyPinId()));
            }
        }
        throw new ConcurrencyFailureException("장소의 최초 PIN 상태가 변경되었습니다.");
    }

    private int updateBookmark(Long memberId, Long placeId, boolean saved) {
        places.findByIdAndDeletedAtIsNull(placeId)
                .orElseThrow(() -> new PlaceException(PlaceErrorCode.PLACE_NOT_FOUND));
        return saved ? bookmarks.insertIfAbsent(placeId, memberId)
                : bookmarks.deleteByPlaceIdAndMemberId(placeId, memberId);
    }

    private void onSaved(Long placeId, Target target, Long actorId) {
        long count = firstPins.countSavers(placeId, target.ownerId());
        if (count > 100 || !MILESTONES.contains((int) count)) {
            return;
        }
        int step = (int) count;
        UUID eventId = UUID.randomUUID();
        if (firstPins.recordMilestone(target.pinId(), step, eventId)
                && target.reportCount() < Visibility.REPORT_HIDE_THRESHOLD) {
            notifications.createSaveNotification(target.ownerId(), actorId, target.pinId(), step, eventId);
        }
    }

    // Call only after proving the original PIN from authoritative history.
    public boolean initializeVerifiedFirstPin(Long placeId, Long pinId) {
        return Boolean.TRUE.equals(transactions.execute(status -> {
            firstPins.lockPin(pinId);
            firstPins.lockPlace(placeId);
            if (!firstPins.initializeVerifiedPin(placeId, pinId)) {
                return false;
            }
            var target = firstPins.findActive(placeId).orElseThrow();
            firstPins.seedReachedMilestones(placeId, target);
            return true;
        }));
    }

    public void initializeActiveMilestones(Long placeId) {
        transactions.executeWithoutResult(status -> {
            var before = firstPins.findActive(placeId).orElse(null);
            if (before == null) {
                return;
            }
            firstPins.lockPin(before.pinId());
            firstPins.lockPlace(placeId);
            firstPins.findActive(placeId).ifPresent(target -> firstPins.seedReachedMilestones(placeId, target));
        });
    }

    public void disableUnverifiedFirstPin(Long placeId) {
        transactions.executeWithoutResult(status -> firstPins.disableUnverified(placeId));
    }

    private record BookmarkAttempt(boolean completed, Long busyPinId) {}
}
