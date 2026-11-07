package io.github.pavelvoid.linktracker.scrapper.repository.orm.entity;

import jakarta.persistence.*;
import lombok.Getter;

@Getter
@Entity
@Table(name = "subscription_tags")
public class SubscriptionTagEntity {

    @EmbeddedId
    private SubscriptionTagId id;

    protected SubscriptionTagEntity() {}

    public SubscriptionTagEntity(Long chatId, Long linkId, Long tagId) {
        this.id = new SubscriptionTagId(chatId, linkId, tagId);
    }
}
