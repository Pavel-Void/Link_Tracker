package backend.academy.linktracker.scrapper.sender;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;

public interface MessageSender {
    void send(LinkUpdate update);
}
