package io.github.pavelvoid.linktracker.scrapper.service.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlLinkRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlSubscriptionRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlTagRepository;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class SqlLinkServiceTest {

    @Test
    void getLinks_fetchesTagsInOneBatchForOneHundredLinks() {
        SqlLinkRepository links = mock(SqlLinkRepository.class);
        SqlSubscriptionRepository subscriptions = mock(SqlSubscriptionRepository.class);
        SqlTagRepository tags = mock(SqlTagRepository.class);
        ScrapperMetrics metrics = mock(ScrapperMetrics.class);
        long chatId = 42L;
        var rows = LongStream.rangeClosed(1, 100)
                .mapToObj(id -> new SqlLinkRepository.LinkRow(id, "https://example.test/" + id, null))
                .toList();
        when(subscriptions.findLinksByChatId(chatId)).thenReturn(rows);
        when(tags.findTagsByChatId(chatId))
                .thenReturn(List.of(
                        new SqlTagRepository.LinkTagRow(1, "one"), new SqlTagRepository.LinkTagRow(100, "hundred")));

        var response = new SqlLinkService(links, subscriptions, tags, metrics).getLinks(chatId);

        assertThat(response.links()).hasSize(100);
        assertThat(response.links().getFirst().tags()).containsExactly("one");
        assertThat(response.links().getLast().tags()).containsExactly("hundred");
        verify(tags).findTagsByChatId(chatId);
        verify(tags, never())
                .findTagsForSubscription(
                        org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong());
    }
}
