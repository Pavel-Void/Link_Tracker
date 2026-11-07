package io.github.pavelvoid.linktracker.scrapper.repository.orm.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

@Getter
@Entity
@Table(name = "chats")
public class ChatEntity {
    @Id
    private Long id;

    protected ChatEntity() {}

    public ChatEntity(Long id) {
        this.id = id;
    }
}
