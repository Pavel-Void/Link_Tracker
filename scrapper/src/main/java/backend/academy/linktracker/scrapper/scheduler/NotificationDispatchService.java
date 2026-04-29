package backend.academy.linktracker.scrapper.scheduler;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.sender.MessageSender;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationDispatchService {

    private final MessageSender messageSender;
    private final LinkUpdateUseCase useCase;

    @Transactional
    public void sendAndMarkChecked(long linkId, LinkUpdate update, Instant checkedAt) {
        messageSender.send(update);
        useCase.updateLastChecked(linkId, checkedAt);
    }
}
