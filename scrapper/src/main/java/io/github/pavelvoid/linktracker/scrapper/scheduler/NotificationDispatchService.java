package io.github.pavelvoid.linktracker.scrapper.scheduler;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.sender.KafkaMessageSender;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationDispatchService {

    private final KafkaMessageSender messageSender;
    private final LinkUpdateUseCase useCase;

    @Transactional
    public void sendAndMarkChecked(long linkId, List<LinkUpdate> updates, Instant checkedAt) {
        updates.forEach(messageSender::send);
        useCase.updateLastChecked(linkId, checkedAt);
    }
}
