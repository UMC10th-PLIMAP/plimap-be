package com.example.plimap.domain.pin.util;

import com.example.plimap.domain.pin.dto.PinSkinProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
@RequiredArgsConstructor
public class PinSkinProvider {

    private final PinSkinProperties properties;
    private final Clock clock;

    public String getPinSkin(Long pinId) {
        LocalDateTime now = LocalDateTime.now(clock.withZone(ZoneId.of("Asia/Seoul")));

        if (properties == null
                || properties.getStartAt() == null
                || properties.getEndAt() == null
                || now.isBefore(properties.getStartAt())
                || !now.isBefore(properties.getEndAt())) {
            return "DEFAULT";
        }

        int index = Math.floorMod(Long.hashCode(pinId), 10) + 1;
        return "XMAS_%02d".formatted(index);
    }
}