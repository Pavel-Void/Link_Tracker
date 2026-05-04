package backend.academy.linktracker.scrapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import backend.academy.linktracker.scrapper.client.BotClient;
import backend.academy.linktracker.scrapper.client.GithubClient;
import backend.academy.linktracker.scrapper.client.StackoverflowClient;
import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.properties.StackoverflowProperties;
import backend.academy.linktracker.scrapper.scheduler.LinkUpdateScheduler;
import backend.academy.linktracker.scrapper.scheduler.LinkUpdateUseCase;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.HttpServerErrorException;

@ExtendWith(MockitoExtension.class)
class LinkUpdateSchedulerTest {

    @Mock
    private LinkUpdateUseCase useCase;

    @Mock
    private GithubClient githubClient;

    @Mock
    private StackoverflowClient stackoverflowClient;

    @Mock
    private BotClient botClient;

    private StackoverflowProperties stackoverflowProperties;
    private LinkUpdateScheduler scheduler;

    @BeforeEach
    void setUp() {
        stackoverflowProperties = new StackoverflowProperties();
        stackoverflowProperties.setKey("test-key");
        stackoverflowProperties.setAccessToken("test-token");

        scheduler =
                new LinkUpdateScheduler(useCase, githubClient, stackoverflowClient, botClient, stackoverflowProperties);
    }

    @Test
    @DisplayName("Планировщик отправляет обновление только подписчикам обновлённой ссылки")
    void checkUpdates_sendsUpdateOnlyToSubscribersOfChangedLink() {
        String changedUrl = "https://github.com/user/repo";
        String unchangedUrl = "https://github.com/other/repo";

        Instant past = Instant.now().minusSeconds(7200);
        Instant recent = Instant.now().plusSeconds(10);

        LinkUpdateUseCase.LinkToCheck changed = new LinkUpdateUseCase.LinkToCheck(1L, changedUrl, past);
        LinkUpdateUseCase.LinkToCheck unchanged = new LinkUpdateUseCase.LinkToCheck(2L, unchangedUrl, past);

        when(useCase.findLinksToCheck(anyInt())).thenReturn(List.of(changed, unchanged));
        when(useCase.findChatIdsByLinkId(1L)).thenReturn(List.of(100L, 200L));

        when(githubClient.getRepository("user", "repo"))
                .thenReturn(new GithubClient.GithubRepoResponse(recent, recent));
        when(githubClient.getRepository("other", "repo")).thenReturn(new GithubClient.GithubRepoResponse(past, past));

        scheduler.checkUpdates();

        ArgumentCaptor<LinkUpdate> captor = ArgumentCaptor.forClass(LinkUpdate.class);
        verify(botClient, times(1)).sendUpdate(captor.capture());

        LinkUpdate sentUpdate = captor.getValue();
        assertThat(sentUpdate.url()).isEqualTo(changedUrl);
        assertThat(sentUpdate.tgChatIds()).containsExactlyInAnyOrder(100L, 200L);
        assertThat(sentUpdate.tgChatIds()).doesNotContain(300L);

        verify(useCase, times(1)).updateLastChecked(1L, recent);
        verify(useCase, never()).updateLastChecked(eq(2L), any());
    }

    @Test
    @DisplayName("Планировщик не отправляет обновление, если ссылка не изменилась")
    void checkUpdates_noChanges_doesNotNotify() {
        Instant now = Instant.now();
        LinkUpdateUseCase.LinkToCheck link = new LinkUpdateUseCase.LinkToCheck(1L, "https://github.com/user/repo", now);

        when(useCase.findLinksToCheck(anyInt())).thenReturn(List.of(link));
        when(githubClient.getRepository("user", "repo"))
                .thenReturn(new GithubClient.GithubRepoResponse(now.minusSeconds(100), now.minusSeconds(100)));

        scheduler.checkUpdates();

        verify(botClient, never()).sendUpdate(any());
        verify(useCase, never()).updateLastChecked(anyLong(), any());
    }

    @Test
    @DisplayName("Планировщик обрабатывает StackOverflow ссылки и уведомляет при обновлении")
    void checkUpdates_stackoverflowLinkUpdated_notifiesSubscriber() {
        Instant past = Instant.now().minusSeconds(3600);
        Instant recent = Instant.now().plusSeconds(10);

        LinkUpdateUseCase.LinkToCheck link =
                new LinkUpdateUseCase.LinkToCheck(1L, "https://stackoverflow.com/questions/12345", past);

        when(useCase.findLinksToCheck(anyInt())).thenReturn(List.of(link));
        when(useCase.findChatIdsByLinkId(1L)).thenReturn(List.of(42L));

        when(stackoverflowClient.getQuestion(
                        12345L,
                        "stackoverflow",
                        stackoverflowProperties.getKey(),
                        stackoverflowProperties.getAccessToken()))
                .thenReturn(new StackoverflowClient.StackoverflowResponse(
                        List.of(new StackoverflowClient.StackoverflowItem(12345L, recent))));

        scheduler.checkUpdates();

        ArgumentCaptor<LinkUpdate> captor = ArgumentCaptor.forClass(LinkUpdate.class);
        verify(botClient).sendUpdate(captor.capture());
        assertThat(captor.getValue().tgChatIds()).containsExactly(42L);
        verify(useCase).updateLastChecked(1L, recent);
    }

    @Test
    @DisplayName("GitHub возвращает ошибку 5xx → Scrapper не падает, обновление не отправляется")
    void checkUpdates_githubReturns5xx_doesNotCrashAndDoesNotNotify() {
        LinkUpdateUseCase.LinkToCheck link = new LinkUpdateUseCase.LinkToCheck(
                1L, "https://github.com/user/repo", Instant.now().minusSeconds(3600));

        when(useCase.findLinksToCheck(anyInt())).thenReturn(List.of(link));
        when(githubClient.getRepository(anyString(), anyString()))
                .thenThrow(HttpServerErrorException.InternalServerError.create(
                        org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                        "Internal Server Error",
                        null,
                        null,
                        null));

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();
        verify(botClient, never()).sendUpdate(any());
        verify(useCase, never()).updateLastChecked(anyLong(), any());
    }

    @Test
    @DisplayName("Одна ссылка падает с ошибкой, другая обрабатывается корректно")
    void checkUpdates_oneErrorOneLinkOk_secondLinkIsStillProcessed() {
        Instant past = Instant.now().minusSeconds(3600);
        Instant recent = Instant.now().plusSeconds(10);

        LinkUpdateUseCase.LinkToCheck broken =
                new LinkUpdateUseCase.LinkToCheck(1L, "https://github.com/broken/repo", past);
        LinkUpdateUseCase.LinkToCheck ok = new LinkUpdateUseCase.LinkToCheck(2L, "https://github.com/ok/repo", past);

        when(useCase.findLinksToCheck(anyInt())).thenReturn(List.of(broken, ok));
        when(githubClient.getRepository("broken", "repo")).thenThrow(new RuntimeException("Connection timeout"));
        when(githubClient.getRepository("ok", "repo")).thenReturn(new GithubClient.GithubRepoResponse(recent, recent));
        when(useCase.findChatIdsByLinkId(2L)).thenReturn(List.of(200L));

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();

        ArgumentCaptor<LinkUpdate> captor = ArgumentCaptor.forClass(LinkUpdate.class);
        verify(botClient, times(1)).sendUpdate(captor.capture());
        assertThat(captor.getValue().tgChatIds()).containsExactly(200L);
        verify(useCase).updateLastChecked(2L, recent);
    }
}
