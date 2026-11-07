package io.github.pavelvoid.linktracker.scrapper.repository.orm.entity;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import lombok.Getter;

@Getter
@Embeddable
public class SubscriptionId implements Serializable {
    private Long chatId;
    private Long linkId;

    protected SubscriptionId() {}

    public SubscriptionId(Long chatId, Long linkId) {
        this.chatId = chatId;
        this.linkId = linkId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SubscriptionId that)) return false;
        return Objects.equals(chatId, that.chatId) && Objects.equals(linkId, that.linkId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(chatId, linkId);
    }
}
