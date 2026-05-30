package backend.academy.linktracker.scrapper.metrics;

import backend.academy.linktracker.scrapper.repository.sql.SqlLinkRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "SQL", matchIfMissing = true)
public class SqlTrackedLinksProvider implements TrackedLinksProvider {

    private final SqlLinkRepository linkRepository;

    @Override
    public List<String> findAllUrls() {
        return linkRepository.findAllUrls();
    }
}
