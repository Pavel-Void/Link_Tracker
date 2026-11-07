package io.github.pavelvoid.linktracker.scrapper.repository.orm.entity;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import lombok.Getter;

@Getter
@Embeddable
public class SubscriptionTagId implements Serializable {
    private Long chatId;
    private Long linkId;
    private Long tagId;

    protected SubscriptionTagId() {}

    public SubscriptionTagId(Long chatId, Long linkId, Long tagId) {
        this.chatId = chatId;
        this.linkId = linkId;
        this.tagId = tagId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SubscriptionTagId that)) return false;
        return Objects.equals(chatId, that.chatId)
                && Objects.equals(linkId, that.linkId)
                && Objects.equals(tagId, that.tagId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(chatId, linkId, tagId);
    }
}
