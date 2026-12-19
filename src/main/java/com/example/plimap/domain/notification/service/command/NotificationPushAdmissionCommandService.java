package com.example.plimap.domain.notification.service.command;

import com.example.plimap.domain.notification.repository.NotificationPushDeliveryRepository.Attempt;
import java.util.UUID;

public interface NotificationPushAdmissionCommandService {
    boolean route(Long outboxId, UUID lease);
    Attempt prepare(Long outboxId, Long deliveryId, UUID lease);
    void deleteExpiredHistoryBatch();
    void cleanupDigests();
}
