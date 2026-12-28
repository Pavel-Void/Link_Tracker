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

@ExtendWith(MockitoExtension.class)
class LinkUpdateSchedulerParallelAndReportTest {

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

    private SchedulerProperties schedulerProperties;

    @BeforeEach
    void setUp() {
        schedulerProperties = new SchedulerProperties();
        schedulerProperties.setBatchSize(100);
        schedulerProperties.setParallelism(4);
        schedulerProperties.setReportChatId(123L);
    }

    @Test
    @DisplayName("Пакетная обработка (parallelism=4): все ссылки из батча обрабатываются")
    void checkUpdates_parallelism4_processesAllLinks() {
        LinkUpdateScheduler scheduler = new LinkUpdateScheduler(
                useCase, checkerService, formatter, messageSender, dispatchService, schedulerProperties);

        Instant past = Instant.now().minusSeconds(3600);
        List<LinkUpdateUseCase.LinkToCheck> links = List.of(
                new LinkUpdateUseCase.LinkToCheck(1L, "https://github.com/a/1", past),
                new LinkUpdateUseCase.LinkToCheck(2L, "https://github.com/a/2", past),
                new LinkUpdateUseCase.LinkToCheck(3L, "https://github.com/a/3", past),
                new LinkUpdateUseCase.LinkToCheck(4L, "https://github.com/a/4", past),
                new LinkUpdateUseCase.LinkToCheck(5L, "https://github.com/a/5", past),
                new LinkUpdateUseCase.LinkToCheck(6L, "https://github.com/a/6", past));

        when(useCase.findLinksToCheck(anyInt())).thenReturn(links);
        when(checkerService.check(anyString(), any())).thenReturn(List.of());

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();

        verify(checkerService, times(links.size())).check(anyString(), any());
        // lastChecked должен обновиться для каждой ссылки без изменений
        verify(useCase, times(links.size())).updateLastChecked(anyLong(), any());
        verify(dispatchService, never()).sendAndMarkChecked(anyLong(), any(), any());
        verify(messageSender, never()).send(any());
    }

    @Test
    @DisplayName("Пакетная обработка: часть ссылок падает, остальные обрабатываются + формируется отчёт")
    void checkUpdates_someLinksFail_errorsIsolated_reportIsSent() {
        LinkUpdateScheduler scheduler = new LinkUpdateScheduler(
                useCase, checkerService, formatter, messageSender, dispatchService, schedulerProperties);

        Instant past = Instant.now().minusSeconds(3600);
        Instant recent = Instant.now();

        LinkUpdateUseCase.LinkToCheck broken1 =
                new LinkUpdateUseCase.LinkToCheck(1L, "https://github.com/broken/1", past);
        LinkUpdateUseCase.LinkToCheck ok = new LinkUpdateUseCase.LinkToCheck(2L, "https://github.com/ok/2", past);
        LinkUpdateUseCase.LinkToCheck broken2 =
                new LinkUpdateUseCase.LinkToCheck(3L, "https://github.com/broken/3", past);

        when(useCase.findLinksToCheck(anyInt())).thenReturn(List.of(broken1, ok, broken2));

        when(checkerService.check(eq(broken1.url()), any())).thenThrow(new RuntimeException("timeout"));
        when(checkerService.check(eq(broken2.url()), any())).thenThrow(new RuntimeException("handshake"));

        LinkEvent event = new LinkEvent("GitHub", "Issue", "title", "user", recent, "preview");
        when(checkerService.check(eq(ok.url()), any())).thenReturn(List.of(event));
        when(useCase.findChatIdsByLinkId(ok.linkId())).thenReturn(List.of(200L));
        when(formatter.format(any())).thenReturn("formatted");

        assertThatCode(scheduler::checkUpdates).doesNotThrowAnyException();

        // 1) обновление по OK ссылке отправляется через dispatch service
        ArgumentCaptor<List<LinkUpdate>> dispatched = ArgumentCaptor.captor();
        verify(dispatchService, times(1)).sendAndMarkChecked(eq(ok.linkId()), dispatched.capture(), any());
        assertThat(dispatched.getValue().getFirst().url()).isEqualTo(ok.url());
        assertThat(dispatched.getValue().getFirst().tgChatIds()).containsExactly(200L);
        assertThat(dispatched.getValue().getFirst().description()).isEqualTo("formatted");

        // 2) отчёт (url=REPORT) отправляется отдельным message sender в reportChatId
        ArgumentCaptor<LinkUpdate> reportCaptor = ArgumentCaptor.forClass(LinkUpdate.class);
        verify(messageSender, times(1)).send(reportCaptor.capture());
        assertThat(List.of(reportCaptor.getValue())).anySatisfy(u -> {
            assertThat(u.url()).isEqualTo("REPORT");
            assertThat(u.tgChatIds()).containsExactly(123L);
            assertThat(u.description()).contains("- 1").doesNotContain(broken1.url());
            assertThat(u.description()).contains("- 3").doesNotContain(broken2.url());
        });

        // updateLastChecked по OK обновляется внутри dispatch service, в scheduler напрямую не вызывается
        verify(useCase, never()).updateLastChecked(eq(ok.linkId()), any());
        verify(useCase, never()).updateLastChecked(eq(broken1.linkId()), any());
        verify(useCase, never()).updateLastChecked(eq(broken2.linkId()), any());
    }
}
