package backend.academy.linktracker.scrapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.properties.SchedulerProperties;
import backend.academy.linktracker.scrapper.scheduler.LinkCheckerService;
import backend.academy.linktracker.scrapper.scheduler.LinkEvent;
import backend.academy.linktracker.scrapper.scheduler.LinkEventFormatter;
import backend.academy.linktracker.scrapper.scheduler.LinkUpdateScheduler;
import backend.academy.linktracker.scrapper.scheduler.LinkUpdateUseCase;
import backend.academy.linktracker.scrapper.sender.MessageSender;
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
        LinkUpdateScheduler scheduler =
                new LinkUpdateScheduler(useCase, checkerService, formatter, messageSender, schedulerProperties);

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
        // lastChecked должен обновиться для каждой ссылки
        verify(useCase, times(links.size())).updateLastChecked(anyLong(), any());
        verify(messageSender, never()).send(any());
    }

    @Test
    @DisplayName("Пакетная обработка: часть ссылок падает, остальные обрабатываются + формируется отчёт")
    void checkUpdates_someLinksFail_errorsIsolated_reportIsSent() {
        LinkUpdateScheduler scheduler =
                new LinkUpdateScheduler(useCase, checkerService, formatter, messageSender, schedulerProperties);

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

        // 1) отправили обновление по OK ссылке
        ArgumentCaptor<LinkUpdate> updates = ArgumentCaptor.forClass(LinkUpdate.class);
        verify(messageSender, atLeast(2)).send(updates.capture());

        List<LinkUpdate> sent = updates.getAllValues();
        assertThat(sent).anySatisfy(u -> {
            assertThat(u.url()).isEqualTo(ok.url());
            assertThat(u.tgChatIds()).containsExactly(200L);
            assertThat(u.description()).isEqualTo("formatted");
        });

        // 2) отправили отчёт (url=REPORT) в reportChatId, и он содержит обе broken-ссылки
        assertThat(sent).anySatisfy(u -> {
            assertThat(u.url()).isEqualTo("REPORT");
            assertThat(u.tgChatIds()).containsExactly(123L);
            assertThat(u.description()).contains(broken1.url());
            assertThat(u.description()).contains(broken2.url());
        });

        // updateLastChecked вызывается только для OK (т.к. broken перехвачены исключением)
        verify(useCase, times(1)).updateLastChecked(eq(ok.linkId()), any());
        verify(useCase, never()).updateLastChecked(eq(broken1.linkId()), any());
        verify(useCase, never()).updateLastChecked(eq(broken2.linkId()), any());
    }
}
