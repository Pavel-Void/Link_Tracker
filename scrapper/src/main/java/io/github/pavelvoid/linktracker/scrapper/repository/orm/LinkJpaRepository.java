package io.github.pavelvoid.linktracker.scrapper.repository.orm;

import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.LinkEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LinkJpaRepository extends JpaRepository<LinkEntity, Long> {
    Optional<LinkEntity> findByUrl(String url);

    Page<LinkEntity> findAllByOrderByLastCheckedAtAscIdAsc(Pageable pageable);

    @Query("select l.url from LinkEntity l")
    List<String> findAllUrls();
}
