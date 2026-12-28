package io.github.pavelvoid.linktracker.scrapper;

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

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.properties.SchedulerProperties;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkCheckerService;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkEvent;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkEventFormatter;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkUpdateScheduler;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkUpdateUseCase;
import io.github.pavelvoid.linktracker.scrapper.scheduler.NotificationDispatchService;
import io.github.pavelvoid.linktracker.scrapper.sender.MessageSender;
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
    private LinkCheckerService checkerService;

    @Mock
    private LinkEventFormatter formatter;

    @Mock
    private MessageSender messageSender;

    @Mock
    private NotificationDispatchService dispatchService;

    private LinkUpdateScheduler scheduler;

    @BeforeEach
    void setUp() {
        SchedulerProperties schedulerProperties = new SchedulerProperties();
        schedulerProperties.setBatchSize(100);
        schedulerProperties.setParallelism(1);
        schedulerProperties.setReportChatId(-1);

        scheduler = new LinkUpdateScheduler(
                useCase, checkerService, formatter, messageSender, dispatchService, schedulerProperties);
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

        LinkEvent event = new LinkEvent("GITHUB", "PR", "title", "user", recent, "preview");
        when(checkerService.check(eq(changedUrl), any())).thenReturn(List.of(event));
        when(checkerService.check(eq(unchangedUrl), any())).thenReturn(List.of());
        when(formatter.format(any())).thenReturn("formatted");

        scheduler.checkUpdates();

        ArgumentCaptor<List<LinkUpdate>> captor = ArgumentCaptor.captor();
        verify(dispatchService, times(1)).sendAndMarkChecked(eq(1L), captor.capture(), any());

        LinkUpdate sentUpdate = captor.getValue().getFirst();
        assertThat(sentUpdate.url()).isEqualTo(changedUrl);
        assertThat(sentUpdate.tgChatIds()).containsExactlyInAnyOrder(100L, 200L);
        assertThat(sentUpdate.tgChatIds()).doesNotContain(300L);

        verify(useCase, times(1)).updateLastChecked(eq(2L), any());
    }

    @Test
    @DisplayName("Планировщик не отправляет обновление, если ссылка не изменилась")
    void checkUpdates_noChanges_doesNotNotify() {
        Instant now = Instant.now();
        LinkUpdateUseCase.LinkToCheck link = new LinkUpdateUseCase.LinkToCheck(1L, "https://github.com/user/repo", now);

        when(useCase.findLinksToCheck(anyInt())).thenReturn(List.of(link));
        when(checkerService.check(anyString(), any())).thenReturn(List.of());

        scheduler.checkUpdates();

        verify(dispatchService, never()).sendAndMarkChecked(anyLong(), any(), any());
        verify(useCase, times(1)).updateLastChecked(eq(1L), any());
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

        LinkEvent event = new LinkEvent("STACKOVERFLOW", "ANSWER", "question", "user", recent, "preview");
        when(checkerService.check(anyString(), any())).thenReturn(List.of(event));
        when(formatter.format(any())).thenReturn("formatted");

        scheduler.checkUpdates();

        ArgumentCaptor<List<LinkUpdate>> captor = ArgumentCaptor.captor();
        verify(dispatchService).sendAndMarkChecked(eq(1L), captor.capture(), any());
        assertThat(captor.getValue().getFirst().tgChatIds()).containsExactly(42L);
    }

    @Test
    @DisplayName("GitHub возвращает ошибку 5xx → Scrapper не падает, обновление не отправляется")
    void checkUpdates_githubReturns5xx_doesNotCrashAndDoesNotNotify() {
        LinkUpdateUseCase.LinkToCheck link = new LinkUpdateUseCase.LinkToCheck(
                1L, "https://github.com/user/repo", Instant.now().minusSeconds(3600));

        when(useCase.findLinksToCheck(anyInt())).thenReturn(List.of(link));
        when(checkerService.check(anyString(), any()))
                .thenThrow(HttpServerErrorException.InternalServerError.create(
                        org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                        "Internal Server Error",
                        null,
                        null,
                        null));

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();
        verify(dispatchService, never()).sendAndMarkChecked(anyLong(), any(), any());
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
        when(checkerService.check(eq("https://github.com/broken/repo"), any()))
                .thenThrow(new RuntimeException("Connection timeout"));
        LinkEvent event = new LinkEvent("GITHUB", "PR", "title", "user", recent, "preview");
        when(checkerService.check(eq("https://github.com/ok/repo"), any())).thenReturn(List.of(event));
        when(formatter.format(any())).thenReturn("formatted");
        when(useCase.findChatIdsByLinkId(2L)).thenReturn(List.of(200L));

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();

        ArgumentCaptor<List<LinkUpdate>> captor = ArgumentCaptor.captor();
        verify(dispatchService, times(1)).sendAndMarkChecked(eq(2L), captor.capture(), any());
        assertThat(captor.getValue().getFirst().tgChatIds()).containsExactly(200L);
        verify(useCase, never()).updateLastChecked(eq(2L), any());
    }

    @Test
    void savesEveryEventInOneTransactionWithBoundedRecipientBatches() {
        Instant before = Instant.now();
        var link = new LinkUpdateUseCase.LinkToCheck(1L, "https://github.com/user/repo", Instant.EPOCH);
        when(useCase.findLinksToCheck(anyInt())).thenReturn(List.of(link));
        when(useCase.findChatIdsByLinkId(1L))
                .thenReturn(
                        java.util.stream.LongStream.rangeClosed(1, 1001).boxed().toList());
        when(checkerService.check(eq(link.url()), any()))
                .thenReturn(List.of(
                        new LinkEvent("GitHub", "Issue", "first", "user", before, "preview", "github:issue:1"),
                        new LinkEvent("GitHub", "Issue", "second", "user", before, "preview", "github:issue:2")));
        when(formatter.format(any())).thenReturn("same text");
        scheduler.checkUpdates();
        ArgumentCaptor<List<LinkUpdate>> batch = ArgumentCaptor.captor();
        verify(dispatchService).sendAndMarkChecked(eq(1L), batch.capture(), any());
        assertThat(batch.getValue())
                .extracting(LinkUpdate::eventId)
                .containsExactly("github:issue:1", "github:issue:1", "github:issue:2", "github:issue:2");
        assertThat(batch.getValue()).extracting(u -> u.tgChatIds().size()).containsExactly(1000, 1, 1000, 1);
        verify(useCase, never()).updateLastChecked(anyLong(), any());
    }
}
