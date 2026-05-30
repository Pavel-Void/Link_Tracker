package backend.academy.linktracker.scrapper.metrics;

import backend.academy.linktracker.scrapper.repository.orm.LinkJpaRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmTrackedLinksProvider implements TrackedLinksProvider {

    private final LinkJpaRepository linkRepository;

    @Override
    public List<String> findAllUrls() {
        return linkRepository.findAllUrls();
    }
}
