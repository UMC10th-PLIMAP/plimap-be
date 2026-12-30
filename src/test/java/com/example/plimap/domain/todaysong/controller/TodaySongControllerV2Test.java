package com.example.plimap.domain.todaysong.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static com.example.plimap.domain.todaysong.enums.MoodSelectionSource.GRID;
import static com.example.plimap.domain.todaysong.enums.MoodSelectionSource.SEARCH;

import com.example.plimap.domain.auth.service.command.impl.CustomOAuthService;
import com.example.plimap.domain.auth.service.command.impl.OAuthFailureHandler;
import com.example.plimap.domain.auth.service.command.impl.OAuthSuccessHandler;
import com.example.plimap.domain.member.entity.Member;
import com.example.plimap.domain.member.repository.MemberRepository;
import com.example.plimap.domain.member.service.command.MemberCommandService;
import com.example.plimap.domain.todaysong.dto.request.TodaySongRequest;
import com.example.plimap.domain.todaysong.dto.response.TodaySongResponse;
import com.example.plimap.domain.todaysong.service.command.TodaySongCommandService;
import com.example.plimap.domain.todaysong.service.query.TodaySongQueryService;
import com.example.plimap.global.apiPayload.exception.GlobalExceptionHandler;
import com.example.plimap.global.config.CorsConfig;
import com.example.plimap.global.config.SecurityConfig;
import com.example.plimap.global.security.HttpCookieOAuth2AuthorizationRequestRepository;
import com.example.plimap.global.security.JwtUtil;
import com.example.plimap.global.security.SecurityErrorResponseHandler;
import com.example.plimap.global.security.TokenBlacklistService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TodaySongControllerV2.class)
@Import({SecurityConfig.class, CorsConfig.class, SecurityErrorResponseHandler.class, GlobalExceptionHandler.class})
@ActiveProfiles("test")
class TodaySongControllerV2Test {

    private static final String ROOT = "/api/v2/today-songs";
    private static final String TOKEN = "test-access-token";
    private static final Instant EXPIRES_AT = Instant.parse("2026-11-30T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TodaySongCommandService todaySongCommandService;

    @MockitoBean
    private TodaySongQueryService todaySongQueryService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private MemberRepository memberRepository;

    @MockitoBean
    private MemberCommandService memberCommandService;

    @MockitoBean
    private TokenBlacklistService tokenBlacklistService;

    @MockitoBean
    private CustomOAuthService customOAuthService;

    @MockitoBean
    private OAuthSuccessHandler oAuthSuccessHandler;

    @MockitoBean
    private OAuthFailureHandler oAuthFailureHandler;

    @MockitoBean
    private HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository;

    @BeforeEach
    void setUp() {
        Member member = Member.builder().build();
        ReflectionTestUtils.setField(member, "id", 1L);
        when(jwtUtil.isValid(TOKEN)).thenReturn(true);
        when(jwtUtil.isAccessToken(TOKEN)).thenReturn(true);
        when(jwtUtil.getJti(TOKEN)).thenReturn("test-jti");
        when(jwtUtil.getMemberId(TOKEN)).thenReturn(1L);
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
    }

    @Test
    void 홈_슬롯의_순서와_노출_출처와_읽음_상태를_응답한다() throws Exception {
        // given
        var mine = new TodaySongResponse.MySlot(2L, null, "sun", "행복", "https://example.com/sun.svg", EXPIRES_AT, true);
        var follow = new TodaySongResponse.Slot(3L, new TodaySongResponse.Author(4L, "하루", null),
                null, "sun", "행복", "https://example.com/sun.svg", EXPIRES_AT.minusSeconds(86_400), EXPIRES_AT,
                TodaySongResponse.SlotSource.FOLLOWING, true, false);
        var recent = new TodaySongResponse.Slot(5L, new TodaySongResponse.Author(6L, "이틀", null),
                null, "sun", "행복", "https://example.com/sun.svg", EXPIRES_AT.minusSeconds(86_400), EXPIRES_AT,
                TodaySongResponse.SlotSource.RECENT, false, true);
        when(todaySongQueryService.getHomeSlots(1L))
                .thenReturn(new TodaySongResponse.HomeSlots(mine, false, List.of(follow, recent)));

        // when, then
        mockMvc.perform(get(ROOT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TODAY_SONG_SLOTS_RETRIEVED"))
                .andExpect(jsonPath("$.result.myTodaySong.todaySongId").value(2))
                .andExpect(jsonPath("$.result.myTodaySong.moodAssetUrl").value("https://example.com/sun.svg"))
                .andExpect(jsonPath("$.result.myTodaySong.isViewed").value(true))
                .andExpect(jsonPath("$.result.canRegister").value(false))
                .andExpect(jsonPath("$.result.slots[0].todaySongId").value(3))
                .andExpect(jsonPath("$.result.slots[0].source").value("FOLLOWING"))
                .andExpect(jsonPath("$.result.slots[0].moodAssetUrl").value("https://example.com/sun.svg"))
                .andExpect(jsonPath("$.result.slots[0].isFollowing").value(true))
                .andExpect(jsonPath("$.result.slots[0].isViewed").value(false))
                .andExpect(jsonPath("$.result.slots[1].todaySongId").value(5))
                .andExpect(jsonPath("$.result.slots[1].source").value("RECENT"))
                .andExpect(jsonPath("$.result.slots[1].isFollowing").value(false))
                .andExpect(jsonPath("$.result.slots[1].isViewed").value(true));
    }

    @Test
    void 인증되지_않은_홈_슬롯_조회는_401을_반환한다() throws Exception {
        // when, then
        mockMvc.perform(get(ROOT)).andExpect(status().isUnauthorized());
        verifyNoInteractions(todaySongQueryService);
    }

    @Test
    void 읽음_기록은_인증된_조회자로_처리하고_결과가_없는_200을_반환한다() throws Exception {
        // when, then
        mockMvc.perform(post(ROOT + "/3/views").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TODAY_SONG_VIEW_SUCCESS"))
                .andExpect(jsonPath("$.result").hasJsonPath())
                .andExpect(jsonPath("$.result").isEmpty());
        verify(todaySongCommandService).recordView(1L, 3L);
    }

    @Test
    void 읽음_기록에는_인증과_양수인_곡_ID가_필요하다() throws Exception {
        // when, then
        mockMvc.perform(post(ROOT + "/3/views")).andExpect(status().isForbidden());
        mockMvc.perform(post(ROOT + "/3/views").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(ROOT + "/0/views").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(todaySongCommandService);
    }

    @Test
    void 기분_목록에_검색_매핑과_버전을_응답하고_같은_ETag에는_본문을_생략한다() throws Exception {
        // given
        var happy = new TodaySongResponse.EmojiItem("happy", "행복해", "https://example.com/happy.svg", 1,
                List.of(new TodaySongResponse.EmojiKeyword("행복", 3, "기분이 좋은")));
        when(todaySongQueryService.getMoodEmojis())
                .thenReturn(new TodaySongResponse.EmojiList("mood-version", List.of(happy)));
        String etag = "W/\"mood-version\"";

        // when, then
        mockMvc.perform(get(ROOT + "/emojis").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(HttpHeaders.IF_NONE_MATCH, "W/\"old-version\""))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, etag))
                .andExpect(jsonPath("$.code").value("TODAY_SONG_EMOJIS_RETRIEVED"))
                .andExpect(jsonPath("$.result.version").value("mood-version"))
                .andExpect(jsonPath("$.result.emojis[0].emojiId").value("happy"))
                .andExpect(jsonPath("$.result.emojis[0].label").value("행복해"))
                .andExpect(jsonPath("$.result.emojis[0].assetUrl").value("https://example.com/happy.svg"))
                .andExpect(jsonPath("$.result.emojis[0].sortOrder").value(1))
                .andExpect(jsonPath("$.result.emojis[0].keywords[0].keyword").value("행복"))
                .andExpect(jsonPath("$.result.emojis[0].keywords[0].weight").value(3))
                .andExpect(jsonPath("$.result.emojis[0].keywords[0].hint").value("기분이 좋은"))
                .andExpect(jsonPath("$.result.recentEmojiIds").doesNotHaveJsonPath());
        mockMvc.perform(get(ROOT + "/emojis").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isNotModified())
                .andExpect(header().string(HttpHeaders.ETAG, etag))
                .andExpect(content().string(""));
    }

    @Test
    void 인증되지_않은_기분_이모지_조회는_401을_반환한다() throws Exception {
        // when, then
        mockMvc.perform(get(ROOT + "/emojis")).andExpect(status().isUnauthorized());
        verifyNoInteractions(todaySongQueryService);
    }

    @Test
    void 오늘의_곡_등록에_성공하면_201을_반환한다() throws Exception {
        // given
        when(todaySongCommandService.createTodaySong(1L, new TodaySongRequest.Create(2L, 10_000, "happy")))
                .thenReturn(new TodaySongResponse.Created(3L, null, "happy", "행복해",
                        "https://example.com/happy.svg", EXPIRES_AT));

        // when, then
        mockMvc.perform(post(ROOT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itunesTrackId":2,"clipStartMs":10000,"emojiId":"happy"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("TODAY_SONG_CREATED"))
                .andExpect(jsonPath("$.result.todaySongId").value(3))
                .andExpect(jsonPath("$.result.emojiId").value("happy"))
                .andExpect(jsonPath("$.result.moodAssetUrl").value("https://example.com/happy.svg"));
    }

    @Test
    void 전체_목록에서_기분을_고르면_검색어_없이_등록한다() throws Exception {
        // when, then
        mockMvc.perform(post(ROOT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itunesTrackId":2,"clipStartMs":10000,"emojiId":"sun","selectedVia":"GRID"}
                                """))
                .andExpect(status().isCreated());
        verify(todaySongCommandService).createTodaySong(1L, new TodaySongRequest.Create(2L, 10_000, GRID, null, "sun"));
    }

    @Test
    void 검색어는_앞뒤_공백을_빼고_스무_글자까지_등록한다() throws Exception {
        // given
        String keyword = "가".repeat(19) + "🎵";

        // when, then
        mockMvc.perform(post(ROOT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itunesTrackId":2,"clipStartMs":10000,"emojiId":"sun","selectedVia":"SEARCH",
                                "searchKeyword":"  %s  "}
                                """.formatted(keyword)))
                .andExpect(status().isCreated());
        verify(todaySongCommandService).createTodaySong(1L, new TodaySongRequest.Create(2L, 10_000, SEARCH, keyword, "sun"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"selectedVia\":\"SEARCH\"",
            "\"selectedVia\":\"SEARCH\",\"searchKeyword\":null",
            "\"selectedVia\":\"SEARCH\",\"searchKeyword\":\"\"",
            "\"selectedVia\":\"SEARCH\",\"searchKeyword\":\" \\t　\"",
            "\"selectedVia\":\"SEARCH\",\"searchKeyword\":\"123456789012345678901\"",
            "\"selectedVia\":\"SEARCH\",\"searchKeyword\":\"\\u0000\"",
            "\"selectedVia\":\"SEARCH\",\"searchKeyword\":123",
            "\"selectedVia\":\"GRID\",\"searchKeyword\":\"설렌다\"",
            "\"selectedVia\":\"GRID\",\"searchKeyword\":\"\"",
            "\"searchKeyword\":\"설렌다\"",
            "\"selectedVia\":\"UNKNOWN\"",
            "\"selectedVia\":\"search\",\"searchKeyword\":\"설렌다\"",
            "\"selectedVia\":0"
    })
    void 기분_선택_정보가_잘못되면_등록하지_않고_400을_반환한다(String selection) throws Exception {
        // when, then
        mockMvc.perform(post(ROOT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itunesTrackId":2,"clipStartMs":10000,"emojiId":"sun",%s}
                                """.formatted(selection)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(todaySongCommandService);
    }

    @Test
    void 재생_시작_위치가_음수이면_400을_반환한다() throws Exception {
        // when, then
        mockMvc.perform(post(ROOT).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itunesTrackId":2,"clipStartMs":-1,"emojiId":"happy"}
                                """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(todaySongCommandService);
    }

    @Test
    void 오늘의_곡_상세에_재생과_실패_보고에_필요한_값을_반환한다() throws Exception {
        // given
        when(todaySongQueryService.getTodaySong(1L, 3L)).thenReturn(new TodaySongResponse.Detail(
                3L, new TodaySongResponse.Author(4L, "하루", null),
                new TodaySongResponse.TrackInfo(2L, "video", "곡 제목", "가수", null),
                10_000, "sun", "행복", "https://example.com/sun.svg", EXPIRES_AT.minusSeconds(86_400), EXPIRES_AT,
                false, null, new TodaySongResponse.MyReaction(null)
        ));

        // when, then
        mockMvc.perform(get(ROOT + "/3").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isMine").value(false))
                .andExpect(jsonPath("$.result.myReactionEmojiId").hasJsonPath())
                .andExpect(jsonPath("$.result.myReactionEmojiId").doesNotExist())
                .andExpect(jsonPath("$.result.reactionSummary").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result.moodAssetUrl").value("https://example.com/sun.svg"))
                .andExpect(jsonPath("$.result.track.itunesTrackId").value(2))
                .andExpect(jsonPath("$.result.track.youtubeVideoId").value("video"))
                .andExpect(jsonPath("$.result.clipStartMs").value(10_000));
    }

    @Test
    void 내_상세에는_반응_요약만_표시한다() throws Exception {
        // given
        when(todaySongQueryService.getTodaySong(1L, 3L)).thenReturn(new TodaySongResponse.Detail(
                3L, new TodaySongResponse.Author(1L, "하루", null),
                new TodaySongResponse.TrackInfo(2L, "video", "곡 제목", "가수", null),
                10_000, "sun", "행복", "https://example.com/sun.svg", EXPIRES_AT.minusSeconds(86_400), EXPIRES_AT,
                true, new TodaySongResponse.ReactionSummary(0, List.of()), null
        ));

        // when, then
        mockMvc.perform(get(ROOT + "/3").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isMine").value(true))
                .andExpect(jsonPath("$.result.reactionSummary.count").value(0))
                .andExpect(jsonPath("$.result.myReactionEmojiId").doesNotHaveJsonPath());
    }

    @Test
    void 반응을_전송하면_저장한_이모지를_응답한다() throws Exception {
        // given
        when(todaySongCommandService.react(1L, 3L, new TodaySongRequest.Reaction("heart")))
                .thenReturn(new TodaySongResponse.MyReaction("heart"));

        // when, then
        mockMvc.perform(put(ROOT + "/3/reactions").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"emojiId\":\"heart\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TODAY_SONG_REACTED_SUCCESS"))
                .andExpect(jsonPath("$.result.myReactionEmojiId").value("heart"));
    }

    @Test
    void 반응자_목록은_기본_20명으로_조회한다() throws Exception {
        // given
        when(todaySongQueryService.getReactions(1L, 3L, null, 20))
                .thenReturn(new TodaySongResponse.ReactionList(0, List.of(), new TodaySongResponse.Pagination(null, false, 20)));

        // when, then
        mockMvc.perform(get(ROOT + "/3/reactions").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TODAY_SONG_REACTIONS_RETRIEVED_SUCCESS"))
                .andExpect(jsonPath("$.result.pagination.pageSize").value(20))
                .andExpect(jsonPath("$.result.reactions").isEmpty());
    }

    @Test
    void 반응_API는_인증과_입력값을_검증한다() throws Exception {
        // when, then
        mockMvc.perform(get(ROOT + "/3/reactions")).andExpect(status().isUnauthorized());
        mockMvc.perform(put(ROOT + "/3/reactions")).andExpect(status().isForbidden());
        mockMvc.perform(put(ROOT + "/3/reactions").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(ROOT + "/3/reactions?pageSize=101").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(ROOT + "/3/reactions").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"emojiId\":\"\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(todaySongCommandService, todaySongQueryService);
    }

    @Test
    void 인증되지_않은_상세_조회는_401을_반환한다() throws Exception {
        // when, then
        mockMvc.perform(get(ROOT + "/3")).andExpect(status().isUnauthorized());
        verifyNoInteractions(todaySongQueryService);
    }

    @Test
    void 오늘의_곡_ID가_양수가_아니면_400을_반환한다() throws Exception {
        // when, then
        mockMvc.perform(get(ROOT + "/0").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(todaySongQueryService);
    }

    @Test
    void 보관과_삭제는_공통_성공_응답을_반환한다() throws Exception {
        // when, then
        mockMvc.perform(patch(ROOT + "/3/archive").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TODAY_SONG_ARCHIVED"));
        mockMvc.perform(delete(ROOT + "/3").header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TODAY_SONG_DELETED"));
    }
}
