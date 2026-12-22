package com.example.plimap.domain.home.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MagazineTitleParserTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "겨울 플리\n본문", "-\n\n겨울 플리\n\n본문", " - \r\n\r\n  겨울 플리  \r\n본문", "- 겨울 플리\n본문", "-겨울 플리",
            "\n. . .\n—\n겨울 플리", "\u2800\n\u3164겨울 플리\u200B\n본문", "🎧🎄\n겨울 플리", "-\n🍔 겨울 플리", "- ❄️ 겨울 플리",
            "1️⃣\n겨울 플리", "1️⃣ 겨울 플리"})
    void 구분선과_빈_줄과_이모지_줄을_건너뛴_첫_문구를_타이틀로_쓴다(String caption) {
        assertThat(MagazineTitleParser.parse(caption)).isEqualTo("겨울 플리");
    }

    // 실제 plimap_magazine 캡션
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "🎅🏻 엄마, 요즘 크리스마스에는 다 이 노래 들어요. | 엄마, 요즘 크리스마스에는 다 이 노래 들어요.",
            "🎧 김하온보다 김하온 같은 AI 래퍼가 등장했다? | 김하온보다 김하온 같은 AI 래퍼가 등장했다?",
            "머라이어 캐리 해동 완료 🎄 | 머라이어 캐리 해동 완료 🎄",
            "-10도 한파 플리 | -10도 한파 플리",
            "- 2026년 결산 | 2026년 결산",
            "2026년 결산 | 2026년 결산"})
    void 맨_앞_이모지와_구분선만_지우고_나머지는_남긴다(String caption, String title) {
        assertThat(MagazineTitleParser.parse(caption)).isEqualTo(title);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"-", "- ", "-\n\n", "\u2800\n—\n🎧", "- 🎧", "1️⃣"})
    void 문구가_없으면_타이틀이_없다(String caption) {
        assertThat(MagazineTitleParser.parse(caption)).isNull();
    }

    @Test
    void 긴_타이틀은_이모지를_반으로_자르지_않고_200자로_자른다() {
        // given
        String caption = "-\n" + "가".repeat(199) + "😀끝";

        // when
        String title = MagazineTitleParser.parse(caption);

        // then
        assertThat(title).isEqualTo("가".repeat(199) + "😀");
    }
}
