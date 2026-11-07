package io.github.pavelvoid.linktracker.scrapper.service.sql;

import io.github.pavelvoid.linktracker.scrapper.dto.AddLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkResponse;
import io.github.pavelvoid.linktracker.scrapper.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.scrapper.dto.RemoveLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.exception.LinkAlreadyTrackedException;
import io.github.pavelvoid.linktracker.scrapper.exception.LinkNotFoundException;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlLinkRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlSubscriptionRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlTagRepository;
import io.github.pavelvoid.linktracker.scrapper.service.LinkService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "SQL", matchIfMissing = true)
public class SqlLinkService implements LinkService {

    private final SqlLinkRepository linkRepo;
    private final SqlSubscriptionRepository subRepo;
    private final SqlTagRepository tagRepo;
    private final ScrapperMetrics metrics;

    public SqlLinkService(
            SqlLinkRepository linkRepo,
            SqlSubscriptionRepository subRepo,
            SqlTagRepository tagRepo,
            ScrapperMetrics metrics) {
        this.linkRepo = linkRepo;
        this.subRepo = subRepo;
        this.tagRepo = tagRepo;
        this.metrics = metrics;
    }

    @Override
    @Cacheable(value = "links", key = "#chatId")
    public ListLinksResponse getLinks(long chatId) {
        long start = System.currentTimeMillis();
        try {
            var links = subRepo.findLinksByChatId(chatId).stream()
                    .map(link -> {
                        long t = System.currentTimeMillis();
                        List<String> tags = tagRepo.findTagsForSubscription(chatId, link.id());
                        metrics.recordRequestDuration("database", "tags", System.currentTimeMillis() - t);
                        return new LinkResponse(link.id(), link.url(), tags);
                    })
                    .toList();
            return new ListLinksResponse(links, links.size());
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - start);
        }
    }

    @Override
    @Transactional
    @CacheEvict(value = "links", key = "#chatId")
    public LinkResponse addLink(long chatId, AddLinkRequest request) {
        long t1 = System.currentTimeMillis();
        long linkId;
        try {
            linkId = linkRepo.ensureLink(request.link());
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - t1);
        }

        long t2 = System.currentTimeMillis();
        try {
            if (subRepo.exists(chatId, linkId)) {
                throw new LinkAlreadyTrackedException("Ссылка уже отслеживается");
            }
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - t2);
        }

        long t3 = System.currentTimeMillis();
        try {
            subRepo.insert(chatId, linkId);
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - t3);
        }

        if (request.tags() != null) {
            for (String tag : request.tags()) {
                long t4 = System.currentTimeMillis();
                long tagId;
                try {
                    tagId = tagRepo.ensureTag(tag);
                } finally {
                    metrics.recordRequestDuration("database", "tags", System.currentTimeMillis() - t4);
                }

                long t5 = System.currentTimeMillis();
                try {
                    tagRepo.addTagToSubscription(chatId, linkId, tagId);
                } finally {
                    metrics.recordRequestDuration("database", "subscription_tags", System.currentTimeMillis() - t5);
                }
            }
        }

        long t6 = System.currentTimeMillis();
        try {
            List<String> tags = tagRepo.findTagsForSubscription(chatId, linkId);
            return new LinkResponse(linkId, request.link(), tags);
        } finally {
            metrics.recordRequestDuration("database", "tags", System.currentTimeMillis() - t6);
        }
    }

    @Override
    @Transactional
    @CacheEvict(value = "links", key = "#chatId")
    public LinkResponse removeLink(long chatId, RemoveLinkRequest request) {
        long t1 = System.currentTimeMillis();
        int deleted;
        try {
            deleted = subRepo.deleteByChatIdAndUrl(chatId, request.link());
        } finally {
            metrics.recordRequestDuration("database", "subscriptions", System.currentTimeMillis() - t1);
        }
        if (deleted == 0) {
            throw new LinkNotFoundException("Ссылка не найдена");
        }

        long t2 = System.currentTimeMillis();
        try {
            var link = linkRepo.findByUrl(request.link())
                    .orElseThrow(() -> new LinkNotFoundException("Ссылка не найдена"));
            return new LinkResponse(link.id(), link.url(), List.of());
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - t2);
        }
    }
}
