package com.example.plimap.domain.home.service.command.impl;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MagazineTitleParseTest {

    @ParameterizedTest
    @ValueSource(strings = {"-\n\n겨울 플리\n\n본문", "-\n겨울 플리", " - \r\n\r\n  겨울 플리  \r\n본문"})
    void 첫_줄이_대시뿐이면_다음_줄을_타이틀로_쓴다(String caption) {
        assertThat(MagazineCommandServiceImpl.parseTitle(caption)).isEqualTo("겨울 플리");
    }

    @ParameterizedTest
    @ValueSource(strings = {"- 겨울 플리\n본문", "-겨울 플리", "  - 겨울 플리  \r\n본문"})
    void 캡션_첫_줄이_대시로_시작하면_문구를_타이틀로_쓴다(String caption) {
        assertThat(MagazineCommandServiceImpl.parseTitle(caption)).isEqualTo("겨울 플리");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"겨울 플리\n- 본문", "-", "- ", "-\n\n", "\n- 겨울 플리", "🎅🏻 엄마, 요즘 크리스마스에는\n본문"})
    void 캡션_형식이_아니면_타이틀이_없다(String caption) {
        assertThat(MagazineCommandServiceImpl.parseTitle(caption)).isNull();
    }

    @Test
    void 타이틀은_200자로_자른다() {
        assertThat(MagazineCommandServiceImpl.parseTitle("- " + "가".repeat(250))).hasSize(200);
    }

    @Test
    void 긴_타이틀은_이모지를_반으로_자르지_않는다() {
        // given
        String caption = "- " + "가".repeat(199) + "😀끝";

        // when
        String title = MagazineCommandServiceImpl.parseTitle(caption);

        // then
        assertThat(title).isEqualTo("가".repeat(199) + "😀");
    }
}
