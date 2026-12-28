package io.github.pavelvoid.linktracker.scrapper.controller;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.pavelvoid.linktracker.scrapper.IntegrationTestBase;
import io.github.pavelvoid.linktracker.scrapper.dto.AddLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkResponse;
import io.github.pavelvoid.linktracker.scrapper.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.scrapper.dto.RemoveLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.exception.LinkNotFoundException;
import io.github.pavelvoid.linktracker.scrapper.service.ChatService;
import io.github.pavelvoid.linktracker.scrapper.service.LinkService;
import io.github.pavelvoid.linktracker.scrapper.service.cache.RedisCacheService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@DisplayName("LinksController Cache Tests")
class LinksControllerCacheTest extends IntegrationTestBase {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LinkService linkService;

    @MockitoBean
    private ChatService chatService;

    @MockitoBean
    private RedisCacheService cachingService;

    private MockMvc mockMvc;

    private static final String TG_CHAT_ID_HEADER = "Tg-Chat-Id";
    private static final long TEST_CHAT_ID = 12345L;

    private ListLinksResponse testResponse;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        when(chatService.isRegistered(anyLong())).thenReturn(true);
        testResponse = new ListLinksResponse(
                List.of(new LinkResponse(1L, "https://github.com/user/repo", List.of("test"))), 1);
    }

    @Test
    @DisplayName("GET/links должен использовать кэшированный ответ, если он доступен.")
    void getLinksUsesCache() throws Exception {
        when(cachingService.getFromCache(TEST_CHAT_ID)).thenReturn(testResponse);
        mockMvc.perform(get("/links").header(TG_CHAT_ID_HEADER, TEST_CHAT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.links[0].url").value("https://github.com/user/repo"));
        verify(linkService, never()).getLinks(TEST_CHAT_ID);
    }

    @Test
    @DisplayName("GET/links должен получать данные из службы при промахе кеша")
    void getLinksServiceWhenCacheMiss() throws Exception {
        when(cachingService.getFromCache(TEST_CHAT_ID)).thenReturn(null);
        when(linkService.getLinks(TEST_CHAT_ID)).thenReturn(testResponse);
        mockMvc.perform(get("/links").header(TG_CHAT_ID_HEADER, TEST_CHAT_ID)).andExpect(status().isOk());
        verify(linkService, times(1)).getLinks(TEST_CHAT_ID);
        verify(cachingService, times(1)).putInCache(TEST_CHAT_ID, testResponse);
    }

    @Test
    @DisplayName("POST/links должен сделать кеш недействительным после добавления")
    void postLinksInvalidatesCache() throws Exception {
        var addRequest = new AddLinkRequest("https://github.com/user/repo", List.of("tag1"));
        var linkResponse = new LinkResponse(1L, "https://github.com/user/repo", List.of("tag1"));
        when(linkService.addLink(TEST_CHAT_ID, addRequest)).thenReturn(linkResponse);
        mockMvc.perform(post("/links")
                        .header(TG_CHAT_ID_HEADER, TEST_CHAT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(addRequest)))
                .andExpect(status().isOk());
        verify(cachingService, times(1)).invalidateCache(TEST_CHAT_ID);
    }

    @Test
    @DisplayName("DELETE /links должен сделать кеш недействительным после удаления.")
    void deleteLinksInvalidatesCache() throws Exception {
        var removeRequest = new RemoveLinkRequest("https://github.com/user/repo");
        var linkResponse = new LinkResponse(1L, "https://github.com/user/repo", List.of());
        when(linkService.removeLink(TEST_CHAT_ID, removeRequest)).thenReturn(linkResponse);
        mockMvc.perform(delete("/links")
                        .header(TG_CHAT_ID_HEADER, TEST_CHAT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(removeRequest)))
                .andExpect(status().isOk());
        verify(cachingService, times(1)).invalidateCache(TEST_CHAT_ID);
    }

    @Test
    void deleteLegacyLinkRetriesWithNormalizedIdentifierOnlyAfterNotFound() throws Exception {
        var rawRequest = new RemoveLinkRequest("http://github.com/user/repo/");
        var normalizedRequest = new RemoveLinkRequest("https://github.com/user/repo");
        var response = new LinkResponse(1L, "https://github.com/user/repo", List.of());
        when(linkService.removeLink(TEST_CHAT_ID, rawRequest)).thenThrow(new LinkNotFoundException("not found"));
        when(linkService.removeLink(TEST_CHAT_ID, normalizedRequest)).thenReturn(response);

        mockMvc.perform(delete("/links")
                        .header(TG_CHAT_ID_HEADER, TEST_CHAT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rawRequest)))
                .andExpect(status().isOk());

        verify(linkService).removeLink(TEST_CHAT_ID, rawRequest);
        verify(linkService).removeLink(TEST_CHAT_ID, normalizedRequest);
        verify(cachingService).invalidateCache(TEST_CHAT_ID);
    }

    @Test
    @DisplayName("Инвалидация кеша должна быть вызвана как для L1, так и для L2.")
    void cacheInvalidationCoversBothLevels() throws Exception {
        when(cachingService.getFromCache(TEST_CHAT_ID)).thenReturn(testResponse);

        var addRequest = new AddLinkRequest("https://github.com/user/repo", List.of("github"));
        var linkResponse = new LinkResponse(2L, "https://github.com/user/repo", List.of("github"));
        when(linkService.addLink(TEST_CHAT_ID, addRequest)).thenReturn(linkResponse);

        mockMvc.perform(post("/links")
                        .header(TG_CHAT_ID_HEADER, TEST_CHAT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(addRequest)))
                .andExpect(status().isOk());

        verify(cachingService, times(1)).invalidateCache(TEST_CHAT_ID);

        when(cachingService.getFromCache(TEST_CHAT_ID)).thenReturn(null);
        when(linkService.getLinks(TEST_CHAT_ID)).thenReturn(testResponse);

        mockMvc.perform(get("/links").header(TG_CHAT_ID_HEADER, TEST_CHAT_ID)).andExpect(status().isOk());

        verify(linkService, times(1)).getLinks(TEST_CHAT_ID);
        verify(cachingService, times(1)).putInCache(TEST_CHAT_ID, testResponse);
    }
}
