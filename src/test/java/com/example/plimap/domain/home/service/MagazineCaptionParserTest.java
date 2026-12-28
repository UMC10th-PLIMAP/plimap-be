package com.example.plimap.domain.home.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class MagazineCaptionParserTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "겨울 플리\n본문", "-\n\n겨울 플리\n\n본문", " - \r\n\r\n  겨울 플리  \r\n본문", "- 겨울 플리\n본문", "-겨울 플리",
            "\n. . .\n—\n겨울 플리", "\u2800\n\u3164겨울 플리\u200B\n본문", "🎧🎄\n겨울 플리", "-\n🍔 겨울 플리", "- ❄️ 겨울 플리",
            "1️⃣\n겨울 플리", "1️⃣ 겨울 플리"})
    void 구분선과_빈_줄과_이모지_줄을_건너뛴_첫_문구를_타이틀로_쓴다(String caption) {
        assertThat(MagazineCaptionParser.title(caption)).isEqualTo("겨울 플리");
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
        assertThat(MagazineCaptionParser.title(caption)).isEqualTo(title);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"-", "- ", "-\n\n", "\u2800\n—\n🎧", "- 🎧", "1️⃣"})
    void 문구가_없으면_타이틀이_없다(String caption) {
        assertThat(MagazineCaptionParser.title(caption)).isNull();
    }

    @Test
    void 긴_타이틀은_이모지를_반으로_자르지_않고_200자로_자른다() {
        // given
        String caption = "-\n" + "가".repeat(199) + "😀끝";

        // when
        String title = MagazineCaptionParser.title(caption);

        // then
        assertThat(title).isEqualTo("가".repeat(199) + "😀");
    }

    @Test
    void 본문은_구분선_타이틀_해시태그를_빼고_줄바꿈과_이모지를_살린다() {
        // given
        String caption = """
                -
                🍔 존박의 맥도날드 주문 랩, 나도 해보러 감

                근데 막상 매장 앞에 서니까…
                햄버거만 생각나 🍟

                그래서 #존박 노래를 준비했습니다. 1위는 #1 이에요
                \u2800
                #플리맵 #plimap #존박
                #맥도날드#맥날랩
                """;

        // when & then
        assertThat(MagazineCaptionParser.body(caption)).isEqualTo("""
                근데 막상 매장 앞에 서니까…
                햄버거만 생각나 🍟

                그래서 노래를 준비했습니다. 1위는 #1 이에요""");
        assertThat(MagazineCaptionParser.hashtags(caption))
                .containsExactly("존박", "플리맵", "plimap", "맥도날드", "맥날랩");
    }

    @Test
    void 링크에_든_우물정은_해시태그로_보지_않는다() {
        String caption = "- 제목\n링크 https://x.kr/#abc 끝 #플리맵";

        assertThat(MagazineCaptionParser.body(caption)).isEqualTo("링크 https://x.kr/#abc 끝");
        assertThat(MagazineCaptionParser.hashtags(caption)).containsExactly("플리맵");

        String symbolBeforeHash = "- 제목\nhttps://x.kr/album_(live)#tracks #플리맵#존박";
        assertThat(MagazineCaptionParser.body(symbolBeforeHash)).isEqualTo("https://x.kr/album_(live)#tracks");
        assertThat(MagazineCaptionParser.hashtags(symbolBeforeHash)).containsExactly("플리맵", "존박");
    }

    @Test
    void 본문이나_해시태그가_없으면_빈_값이다() {
        assertThat(MagazineCaptionParser.body(null)).isEmpty();
        assertThat(MagazineCaptionParser.body("- 타이틀만")).isEmpty();
        assertThat(MagazineCaptionParser.body("🎧")).isEmpty();
        assertThat(MagazineCaptionParser.hashtags(null)).isEmpty();
        assertThat(MagazineCaptionParser.hashtags("C#minor 1️⃣ #️⃣ #2026")).isEmpty();
    }
}
