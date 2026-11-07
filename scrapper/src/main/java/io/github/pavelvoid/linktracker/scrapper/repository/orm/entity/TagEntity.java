package io.github.pavelvoid.linktracker.scrapper.repository.orm.entity;

import jakarta.persistence.*;
import lombok.Getter;

@Getter
@Entity
@Table(name = "tags")
public class TagEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    protected TagEntity() {}

    public TagEntity(String name) {
        this.name = name;
    }
}
