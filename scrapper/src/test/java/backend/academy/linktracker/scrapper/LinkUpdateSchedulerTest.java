package backend.academy.linktracker.scrapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import backend.academy.linktracker.scrapper.client.BotClient;
import backend.academy.linktracker.scrapper.client.GithubClient;
import backend.academy.linktracker.scrapper.client.StackoverflowClient;
import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.model.TrackedLink;
import backend.academy.linktracker.scrapper.properties.StackoverflowProperties;
import backend.academy.linktracker.scrapper.repository.LinkRepository;
import backend.academy.linktracker.scrapper.scheduler.LinkUpdateScheduler;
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
    private LinkRepository linkRepository;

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

        scheduler = new LinkUpdateScheduler(
                linkRepository, githubClient, stackoverflowClient, botClient, stackoverflowProperties);
    }

    @Test
    @DisplayName("Планировщик отправляет обновление только подписчикам обновлённой ссылки")
    void checkUpdates_sendsUpdateOnlyToSubscribersOfChangedLink() {
        String changedUrl = "https://github.com/user/repo";
        String unchangedUrl = "https://github.com/other/repo";

        Instant past = Instant.now().minusSeconds(7200); // 2 часа назад — дата последней проверки
        Instant recent = Instant.now().plusSeconds(10); // "свежее" обновление на GitHub

        // Двое подписаны на changedUrl, один — на unchangedUrl
        TrackedLink link1 = new TrackedLink(1L, 100L, changedUrl, List.of(), past);
        TrackedLink link2 = new TrackedLink(2L, 200L, changedUrl, List.of(), past);
        TrackedLink link3 = new TrackedLink(3L, 300L, unchangedUrl, List.of(), past);

        when(linkRepository.findAll()).thenReturn(List.of(link1, link2, link3));

        // changedUrl обновился (recent > past)
        when(githubClient.getRepository("user", "repo"))
                .thenReturn(new GithubClient.GithubRepoResponse(recent, recent));
        // unchangedUrl не обновлялся (past == past)
        when(githubClient.getRepository("other", "repo")).thenReturn(new GithubClient.GithubRepoResponse(past, past));

        scheduler.checkUpdates();

        // Должен быть ровно один вызов botClient.sendUpdate — для changedUrl
        ArgumentCaptor<LinkUpdate> captor = ArgumentCaptor.forClass(LinkUpdate.class);
        verify(botClient, times(1)).sendUpdate(captor.capture());

        LinkUpdate sentUpdate = captor.getValue();
        assertThat(sentUpdate.url()).isEqualTo(changedUrl);
        // Обновление получили chatId 100 и 200, но не 300
        assertThat(sentUpdate.tgChatIds()).containsExactlyInAnyOrder(100L, 200L);
        assertThat(sentUpdate.tgChatIds()).doesNotContain(300L);
    }

    @Test
    @DisplayName("Планировщик не отправляет обновление, если ссылка не изменилась")
    void checkUpdates_noChanges_doesNotNotify() {
        Instant now = Instant.now();
        TrackedLink link = new TrackedLink(1L, 100L, "https://github.com/user/repo", List.of(), now);

        when(linkRepository.findAll()).thenReturn(List.of(link));
        when(githubClient.getRepository("user", "repo"))
                .thenReturn(new GithubClient.GithubRepoResponse(now.minusSeconds(100), now.minusSeconds(100)));

        scheduler.checkUpdates();

        verify(botClient, never()).sendUpdate(any());
    }

    @Test
    @DisplayName("Планировщик обрабатывает StackOverflow ссылки и уведомляет при обновлении")
    void checkUpdates_stackoverflowLinkUpdated_notifiesSubscriber() {
        Instant past = Instant.now().minusSeconds(3600);
        Instant recent = Instant.now().plusSeconds(10);

        TrackedLink link = new TrackedLink(1L, 42L, "https://stackoverflow.com/questions/12345", List.of(), past);

        when(linkRepository.findAll()).thenReturn(List.of(link));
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
    }

    @Test
    @DisplayName("GitHub возвращает ошибку 5xx → Scrapper не падает, обновление не отправляется")
    void checkUpdates_githubReturns5xx_doesNotCrashAndDoesNotNotify() {
        TrackedLink link = new TrackedLink(
                1L,
                100L,
                "https://github.com/user/repo",
                List.of(),
                Instant.now().minusSeconds(3600));

        when(linkRepository.findAll()).thenReturn(List.of(link));
        when(githubClient.getRepository(anyString(), anyString()))
                .thenThrow(HttpServerErrorException.InternalServerError.create(
                        org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                        "Internal Server Error",
                        null,
                        null,
                        null));

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();
        verify(botClient, never()).sendUpdate(any());
    }

    @Test
    @DisplayName("GitHub возвращает некорректное тело (RuntimeException) → Scrapper не падает")
    void checkUpdates_githubInvalidBody_doesNotCrash() {
        TrackedLink link = new TrackedLink(
                1L,
                100L,
                "https://github.com/user/repo",
                List.of(),
                Instant.now().minusSeconds(3600));

        when(linkRepository.findAll()).thenReturn(List.of(link));
        when(githubClient.getRepository(anyString(), anyString()))
                .thenThrow(new org.springframework.web.client.RestClientException(
                        "Could not extract response: no suitable HttpMessageConverter"));

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();
        verify(botClient, never()).sendUpdate(any());
    }

    @Test
    @DisplayName("StackOverflow возвращает ошибку 4xx → Scrapper не падает, обновление не отправляется")
    void checkUpdates_stackoverflowReturns4xx_doesNotCrashAndDoesNotNotify() {
        TrackedLink link = new TrackedLink(
                1L,
                100L,
                "https://stackoverflow.com/questions/9999",
                List.of(),
                Instant.now().minusSeconds(3600));

        when(linkRepository.findAll()).thenReturn(List.of(link));
        when(stackoverflowClient.getQuestion(anyLong(), anyString(), anyString(), anyString()))
                .thenThrow(org.springframework.web.client.HttpClientErrorException.BadRequest.create(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "Bad Request", null, null, null));

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();
        verify(botClient, never()).sendUpdate(any());
    }

    @Test
    @DisplayName("StackOverflow возвращает пустой список items → обновление не отправляется")
    void checkUpdates_stackoverflowEmptyItems_doesNotNotify() {
        TrackedLink link = new TrackedLink(
                1L,
                100L,
                "https://stackoverflow.com/questions/9999",
                List.of(),
                Instant.now().minusSeconds(3600));

        when(linkRepository.findAll()).thenReturn(List.of(link));
        when(stackoverflowClient.getQuestion(anyLong(), anyString(), anyString(), anyString()))
                .thenReturn(new StackoverflowClient.StackoverflowResponse(List.of()));

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();
        verify(botClient, never()).sendUpdate(any());
    }

    @Test
    @DisplayName("StackOverflow возвращает null → обновление не отправляется")
    void checkUpdates_stackoverflowNullResponse_doesNotNotify() {
        TrackedLink link = new TrackedLink(
                1L,
                100L,
                "https://stackoverflow.com/questions/9999",
                List.of(),
                Instant.now().minusSeconds(3600));

        when(linkRepository.findAll()).thenReturn(List.of(link));
        when(stackoverflowClient.getQuestion(anyLong(), anyString(), anyString(), anyString()))
                .thenReturn(null);

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();
        verify(botClient, never()).sendUpdate(any());
    }

    @Test
    @DisplayName("Одна ссылка падает с ошибкой, другая обрабатывается корректно")
    void checkUpdates_oneErrorOneLinkOk_secondLinkIsStillProcessed() {
        Instant past = Instant.now().minusSeconds(3600);
        Instant recent = Instant.now().plusSeconds(10);

        TrackedLink broken = new TrackedLink(1L, 100L, "https://github.com/broken/repo", List.of(), past);
        TrackedLink ok = new TrackedLink(2L, 200L, "https://github.com/ok/repo", List.of(), past);

        when(linkRepository.findAll()).thenReturn(List.of(broken, ok));
        when(githubClient.getRepository("broken", "repo")).thenThrow(new RuntimeException("Connection timeout"));
        when(githubClient.getRepository("ok", "repo")).thenReturn(new GithubClient.GithubRepoResponse(recent, recent));

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();

        // Второй линк должен отправить обновление несмотря на ошибку первого
        ArgumentCaptor<LinkUpdate> captor = ArgumentCaptor.forClass(LinkUpdate.class);
        verify(botClient, times(1)).sendUpdate(captor.capture());
        assertThat(captor.getValue().tgChatIds()).containsExactly(200L);
    }
}
