package com.example.plimap.domain.pin.dto;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "pin.skin.christmas")
public class PinSkinProperties {

    private LocalDateTime startAt;
    private LocalDateTime endAt;
}
