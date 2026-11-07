package io.github.pavelvoid.linktracker.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate;
import io.github.pavelvoid.linktracker.ai.properties.AiAgentGroupingProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class GroupingServiceTest {

    @Test
    void tc21_groupingMultipleUpdates_shouldAggregateAndPickMaxPriority() {
        var props = new AiAgentGroupingProperties();
        props.setWindowMs(1);

        var clock = new MutableClock(Instant.EPOCH, ZoneId.of("UTC"));
        var service = new GroupingService(props, clock);

        var u1 = new ProcessedLinkUpdate(1L, "url", "first", List.of(10L, 20L), "LOW");
        var u2 = new ProcessedLinkUpdate(2L, "url", "second", List.of(10L, 20L), "HIGH");

        service.add(List.of(u1, u2));

        clock.setInstant(Instant.EPOCH.plusMillis(2));

        List<ProcessedLinkUpdate> ready = service.flushExpired();
        assertThat(ready).hasSize(1);
        assertThat(ready.getFirst().tgChatIds()).containsExactly(10L, 20L);
        assertThat(ready.getFirst().priority()).isEqualTo("HIGH");
        assertThat(ready.getFirst().description()).contains("1. first").contains("2. second");
    }

    @Test
    void tc22_singleUpdate_shouldPassWithoutGrouping() {
        var props = new AiAgentGroupingProperties();
        props.setWindowMs(1);

        var clock = new MutableClock(Instant.EPOCH, ZoneId.of("UTC"));
        var service = new GroupingService(props, clock);

        var u1 = new ProcessedLinkUpdate(1L, "url", "single", List.of(10L, 20L), "MEDIUM");

        service.add(List.of(u1));

        clock.setInstant(Instant.EPOCH.plusMillis(2));

        List<ProcessedLinkUpdate> ready = service.flushExpired();
        assertThat(ready).hasSize(1);
        assertThat(ready.getFirst().description()).isEqualTo("single");
        assertThat(ready.getFirst().priority()).isEqualTo("MEDIUM");
        assertThat(ready.getFirst().tgChatIds()).containsExactly(10L, 20L);
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        private MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void setInstant(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
