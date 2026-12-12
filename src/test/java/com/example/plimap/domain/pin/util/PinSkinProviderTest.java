package com.example.plimap.domain.pin.util;

import com.example.plimap.domain.pin.dto.PinSkinProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class PinSkinProviderTest {

    private PinSkinProperties pinSkinProperties;

    private final Long pinId = 123L;

    private final LocalDateTime startAt =
            LocalDateTime.of(2026, 12, 20, 0, 0);

    private final LocalDateTime endAt =
            LocalDateTime.of(2026, 12, 26, 0, 0);

    @BeforeEach
    void setUp() {
        pinSkinProperties = new PinSkinProperties();
        pinSkinProperties.setStartAt(startAt);
        pinSkinProperties.setEndAt(endAt);
    }

    @Test
    void 이벤트_기간이_아니면_DEFAULT를_반환한다() {
        // given
        PinSkinProvider provider = createPinSkinProvider(
                LocalDateTime.of(2026, 12, 31, 0, 0)
        );

        // when
        String result = provider.getPinSkin(pinId);

        // then
        assertThat(result).isEqualTo("DEFAULT");
    }

    @Test
    void 이벤트_기간_내에는_pin_ID에_대응하는_크리스마스_스킨을_반환한다() {
        // given
        PinSkinProvider provider = createPinSkinProvider(
                LocalDateTime.of(2026, 12, 24, 12, 0)
        );

        // when
        String result = provider.getPinSkin(pinId);

        // then
        int expectedIndex = Math.floorMod(Long.hashCode(pinId), 10) + 1;
        String expected = "XMAS_%02d".formatted(expectedIndex);

        assertThat(result).isEqualTo(expected);
    }

    @Test
    void 이벤트_시작과_종료_경계를_검증한다() {
        // given
        int expectedIndex = Math.floorMod(Long.hashCode(pinId), 10) + 1;
        String expectedSkin = "XMAS_%02d".formatted(expectedIndex);

        // when & then
        assertThat(createPinSkinProvider(startAt.minusNanos(1))
                .getPinSkin(pinId)).isEqualTo("DEFAULT");

        assertThat(createPinSkinProvider(startAt)
                .getPinSkin(pinId)).isEqualTo(expectedSkin);

        assertThat(createPinSkinProvider(endAt.minusNanos(1))
                .getPinSkin(pinId)).isEqualTo(expectedSkin);

        assertThat(createPinSkinProvider(endAt)
                .getPinSkin(pinId)).isEqualTo("DEFAULT");
    }

    private PinSkinProvider createPinSkinProvider(LocalDateTime dateTime) {
        ZoneId seoul = ZoneId.of("Asia/Seoul");

        Clock fixedClock = Clock.fixed(
                dateTime.atZone(seoul).toInstant(),
                seoul
        );

        return new PinSkinProvider(pinSkinProperties, fixedClock);
    }
}