package io.github.pavelvoid.linktracker.scrapper.repository.orm;

import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.ChatEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatJpaRepository extends JpaRepository<ChatEntity, Long> {}
