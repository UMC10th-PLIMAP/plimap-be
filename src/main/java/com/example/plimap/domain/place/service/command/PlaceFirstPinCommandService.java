package com.example.plimap.domain.place.service.command;

import com.example.plimap.domain.place.repository.PlaceFirstPinRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class PlaceFirstPinCommandService {
    private final PlaceFirstPinRepository repository;

    @Value("${plimap.notification.pin-save-enabled:false}")
    private boolean enabled;

    public void lockForRegistration(Long placeId) {
        repository.lockPlace(placeId);
    }

    public void register(Long placeId, Long pinId) {
        if (repository.register(placeId, pinId) && enabled) {
            var target = repository.findActive(placeId).orElseThrow();
            repository.seedReachedMilestones(placeId, target);
        }
    }

    public void disableDeleted(List<Long> pinIds) {
        repository.disableDeleted(pinIds);
    }
}
