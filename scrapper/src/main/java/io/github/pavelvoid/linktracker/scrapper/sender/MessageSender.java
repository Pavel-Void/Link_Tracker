package io.github.pavelvoid.linktracker.scrapper.sender;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;

public interface MessageSender {
    void send(LinkUpdate update);
}
