package io.github.pavelvoid.linktracker.scrapper.service.orm;

import io.github.pavelvoid.linktracker.scrapper.dto.AddLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkResponse;
import io.github.pavelvoid.linktracker.scrapper.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.scrapper.dto.RemoveLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.exception.ChatNotFoundException;
import io.github.pavelvoid.linktracker.scrapper.exception.LinkAlreadyTrackedException;
import io.github.pavelvoid.linktracker.scrapper.exception.LinkNotFoundException;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.ChatJpaRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.LinkJpaRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.SubscriptionJpaRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.SubscriptionTagJpaRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.TagJpaRepository;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.ChatEntity;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.LinkEntity;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.SubscriptionEntity;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.SubscriptionId;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.SubscriptionTagEntity;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.TagEntity;
import io.github.pavelvoid.linktracker.scrapper.repository.sql.SqlLinkRepository;
import io.github.pavelvoid.linktracker.scrapper.service.LinkService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmLinkService implements LinkService {

    private final ChatJpaRepository chatRepo;
    private final LinkJpaRepository linkRepo;
    private final SqlLinkRepository pollingRepo;
    private final SubscriptionJpaRepository subRepo;
    private final TagJpaRepository tagRepo;
    private final SubscriptionTagJpaRepository subTagRepo;
    private final ScrapperMetrics metrics;

    public OrmLinkService(
            ChatJpaRepository chatRepo,
            LinkJpaRepository linkRepo,
            SqlLinkRepository pollingRepo,
            SubscriptionJpaRepository subRepo,
            TagJpaRepository tagRepo,
            SubscriptionTagJpaRepository subTagRepo,
            ScrapperMetrics metrics) {
        this.chatRepo = chatRepo;
        this.linkRepo = linkRepo;
        this.pollingRepo = pollingRepo;
        this.subRepo = subRepo;
        this.tagRepo = tagRepo;
        this.subTagRepo = subTagRepo;
        this.metrics = metrics;
    }

    @Override
    public ListLinksResponse getLinks(long chatId) {
        long start = System.currentTimeMillis();
        try {
            var subs = subRepo.findAllByChatId(chatId);

            Map<Long, List<String>> tagsByLinkId = new HashMap<>();
            for (Object[] row : subTagRepo.findTagNamesByChatId(chatId)) {
                Long linkId = (Long) row[0];
                String tag = (String) row[1];
                tagsByLinkId.computeIfAbsent(linkId, _ -> new ArrayList<>()).add(tag);
            }

            var links = subs.stream()
                    .map(s -> {
                        var link = s.getLink();
                        var tags = tagsByLinkId.getOrDefault(link.getId(), List.of());
                        return new LinkResponse(link.getId(), link.getUrl(), tags);
                    })
                    .toList();
            return new ListLinksResponse(links, links.size());
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }

    @Override
    @Transactional
    public LinkResponse addLink(long chatId, AddLinkRequest request) {
        long start = System.currentTimeMillis();
        try {
            ChatEntity chat =
                    chatRepo.findById(chatId).orElseThrow(() -> new ChatNotFoundException("Чат не существует"));

            LinkEntity link =
                    linkRepo.findByUrl(request.link()).orElseGet(() -> linkRepo.save(new LinkEntity(request.link())));

            SubscriptionId subId = new SubscriptionId(chatId, link.getId());
            if (subRepo.existsById(subId)) {
                throw new LinkAlreadyTrackedException("Ссылка уже отслеживается");
            }

            pollingRepo.resetBackoffIfUnsubscribed(link.getId());
            subRepo.save(new SubscriptionEntity(chat, link));

            if (request.tags() != null) {
                for (String tagName : request.tags()) {
                    TagEntity tag = tagRepo.findByName(tagName).orElseGet(() -> tagRepo.save(new TagEntity(tagName)));
                    subTagRepo.save(new SubscriptionTagEntity(chatId, link.getId(), tag.getId()));
                }
            }

            List<String> tags = subTagRepo.findTagNames(chatId, link.getId());
            return new LinkResponse(link.getId(), link.getUrl(), tags);
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }

    @Override
    @Transactional
    public LinkResponse removeLink(long chatId, RemoveLinkRequest request) {
        long start = System.currentTimeMillis();
        try {
            LinkEntity link = linkRepo.findByUrl(request.link())
                    .orElseThrow(() -> new LinkNotFoundException("Ссылка не найдена"));

            int deleted = subRepo.deleteByChatIdAndLinkId(chatId, link.getId());
            if (deleted == 0) {
                throw new LinkNotFoundException("Ссылка не найдена");
            }

            return new LinkResponse(link.getId(), link.getUrl(), List.of());
        } finally {
            metrics.recordRequestDuration("database", "links", System.currentTimeMillis() - start);
        }
    }
}
