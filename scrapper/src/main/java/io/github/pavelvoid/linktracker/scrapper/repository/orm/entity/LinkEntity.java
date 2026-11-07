package io.github.pavelvoid.linktracker.scrapper.repository.orm.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "links")
public class LinkEntity {

    @Getter
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Getter
    @Column(nullable = false, unique = true)
    private String url;

    @Setter
    @Getter
    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    @Column(name = "last_updated_at")
    private Instant lastUpdatedAt;

    protected LinkEntity() {}

    public LinkEntity(String url) {
        this.url = url;
    }
}
