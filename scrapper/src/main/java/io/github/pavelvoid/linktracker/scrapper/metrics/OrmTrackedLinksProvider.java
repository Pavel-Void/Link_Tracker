package io.github.pavelvoid.linktracker.scrapper.metrics;

import io.github.pavelvoid.linktracker.scrapper.repository.orm.LinkJpaRepository;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmTrackedLinksProvider implements TrackedLinksProvider {

    private final LinkJpaRepository linkRepository;

    public OrmTrackedLinksProvider(LinkJpaRepository linkRepository) {
        this.linkRepository = linkRepository;
    }

    @Override
    public List<String> findAllUrls() {
        return linkRepository.findAllUrls();
    }
}
