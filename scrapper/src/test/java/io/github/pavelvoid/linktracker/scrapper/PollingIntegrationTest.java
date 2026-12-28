package io.github.pavelvoid.linktracker.scrapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import io.github.pavelvoid.linktracker.scrapper.client.GithubClient;
import io.github.pavelvoid.linktracker.scrapper.client.GithubClient.GithubIssueResponse;
import io.github.pavelvoid.linktracker.scrapper.client.GithubClient.GithubUser;
import io.github.pavelvoid.linktracker.scrapper.dto.AddLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.dto.RemoveLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.outbox.OutboxEventRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlLinkRepository;
import io.github.pavelvoid.linktracker.scrapper.scheduler.LinkUpdateScheduler;
import io.github.pavelvoid.linktracker.scrapper.scheduler.NotificationDispatchService;
import io.github.pavelvoid.linktracker.scrapper.service.LinkService;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.HttpClientErrorException;
import org.wiremock.spring.EnableWireMock;

@EnableWireMock
@TestPropertySource(properties = {"app.notifications.transport=kafka", "app.kafka.outbox.poll-interval-ms=999999999"})
class PollingIntegrationTest extends IntegrationTestBase {
    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private SqlLinkRepository links;

    @Autowired
    private NotificationDispatchService dispatch;

    @Autowired
    private OutboxEventRepository outbox;

    @Autowired
    private LinkService linkService;

    @Autowired
    private LinkUpdateScheduler scheduler;

    @MockitoBean
    private GithubClient githubClient;

    @Test
    void leasesOnlySubscribedLinksAndDefersFailuresWithoutMovingCursor() {
        links.ensureLink("https://github.com/user/unsubscribed");
        long id = links.ensureLink("https://github.com/user/active");
        jdbc.sql("insert into chats(id) values (1)").update();
        jdbc.sql("insert into subscriptions(chat_id,link_id) values (1,:id)")
                .param("id", id)
                .update();
        assertThat(links.findForCheck(1))
                .extracting(SqlLinkRepository.LinkRow::id)
                .containsExactly(id);
        assertThat(links.findForCheck(1)).isEmpty();
        links.postpone(id);
        assertThat(links.findForCheck(1)).isEmpty();
        assertThat(links.findByUrl("https://github.com/user/active")
                        .orElseThrow()
                        .lastCheckedAt())
                .isNull();
        assertThat(links.countActiveBySource()).containsEntry("github.com", 1L);
    }

    @Test
    void resubscribingAfterFailureFindsNewGithubIssueAndQueuesNotification() {
        String url = "https://github.com/user/reopened";
        var request = new AddLinkRequest(url, List.of());
        jdbc.sql("insert into chats(id) values (1)").update();
        long id = linkService.addLink(1, request).id();
        Instant checkedAt = Instant.now().minusSeconds(10).truncatedTo(ChronoUnit.SECONDS);
        links.updateLastChecked(id, checkedAt);
        jdbc.sql("update links set next_check_at = now() where id = :id")
                .param("id", id)
                .update();
        when(githubClient.getIssues(eq("user"), eq("reopened"), eq("all"), anyString(), eq(1), eq(100)))
                .thenThrow(new HttpClientErrorException(HttpStatus.NOT_FOUND));
        scheduler.checkUpdates();
        assertThat(links.findForCheck(1)).isEmpty();
        assertThat(outbox.claimPendingBatch(1)).isEmpty();

        linkService.removeLink(1, new RemoveLinkRequest(url));
        assertThat(linkService.addLink(1, request).id()).isEqualTo(id);
        assertThat(links.findByUrl(url).orElseThrow().lastCheckedAt()).isEqualTo(checkedAt);
        var issue =
                new GithubIssueResponse(42L, "New issue", "description", Instant.now(), new GithubUser("author"), null);
        doReturn(ResponseEntity.ok(List.of(issue)))
                .when(githubClient)
                .getIssues(eq("user"), eq("reopened"), eq("all"), anyString(), eq(1), eq(100));
        when(githubClient.getPulls("user", "reopened", "all", "created", "desc", 1, 100))
                .thenReturn(ResponseEntity.ok(List.of()));

        scheduler.checkUpdates();

        assertThat(outbox.claimPendingBatch(1)).singleElement().satisfies(event -> assertThat(event.payload())
                .contains("github:issue:42"));
    }

    @Test
    void failureOnSecondInsertRollsBackWholeBatch() {
        String url = "https://github.com/user/repo";
        long id = links.ensureLink(url);
        var first = new LinkUpdate(id, url, "first", "a", List.of(1L), "github:issue:1");
        var second = new LinkUpdate(id, url, "second", "b", List.of(1L), "github:issue:2");
        jdbc.sql(
                        "alter table notification_outbox add constraint reject_second check (payload not like '%github:issue:2%')")
                .update();
        try {
            Instant now = Instant.now();
            assertThatThrownBy(() -> dispatch.sendAndMarkChecked(id, List.of(first, second), now))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThat(jdbc.sql("select count(*) from notification_outbox")
                            .query(Long.class)
                            .single())
                    .isZero();
            assertThat(links.findByUrl(url).orElseThrow().lastCheckedAt()).isNull();
        } finally {
            jdbc.sql("alter table notification_outbox drop constraint reject_second")
                    .update();
        }
        dispatch.sendAndMarkChecked(id, List.of(first, second), Instant.now());
        assertThat(links.findByUrl(url).orElseThrow().lastCheckedAt()).isNotNull();
        assertThat(outbox.claimPendingBatch(10)).hasSize(2);
    }

    @Test
    void expiredOutboxClaimCannotChangeReclaimedEvent() {
        outbox.enqueue("topic", "key", "{}");
        var old = outbox.claimPendingBatch(1).getFirst();
        jdbc.sql("update notification_outbox set updated_at = now() - interval '1 hour' where id = :id")
                .param("id", old.id())
                .update();
        outbox.requeueStuckInProgress(Duration.ofMinutes(5));
        var current = outbox.claimPendingBatch(1).getFirst();
        assertThat(current.id()).isEqualTo(old.id());
        assertThat(outbox.markSent(old.id(), old.leaseAt())).isZero();
        assertThat(outbox.markDead(old.id(), old.leaseAt(), 5, "old")).isZero();
        assertThat(outbox.markRetry(old.id(), old.leaseAt(), 1, Instant.now(), "old"))
                .isZero();
        assertThat(outbox.markSent(current.id(), current.leaseAt())).isOne();
    }

    @Test
    void cleanupOnlyDeletesExpiredSuccesses() {
        jdbc.sql("""
                insert into notification_outbox(topic,message_key,payload,status,sent_at)
                values ('t','k','{}','SENT',now()-interval '10 days'),
                       ('t','k','{}','SENT',now()),
                       ('t','k','{}','DEAD',null)
                """).update();
        assertThat(outbox.deleteExpiredSent(7)).isOne();
        assertThat(jdbc.sql("select status from notification_outbox")
                        .query(String.class)
                        .list())
                .containsExactlyInAnyOrder("SENT", "DEAD");
    }
}
