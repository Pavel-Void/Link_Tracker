package backend.academy.linktracker.scrapper.service.orm;

import backend.academy.linktracker.scrapper.dto.AddLinkRequest;
import backend.academy.linktracker.scrapper.dto.LinkResponse;
import backend.academy.linktracker.scrapper.dto.ListLinksResponse;
import backend.academy.linktracker.scrapper.dto.RemoveLinkRequest;
import backend.academy.linktracker.scrapper.exception.ChatNotFoundException;
import backend.academy.linktracker.scrapper.exception.LinkAlreadyTrackedException;
import backend.academy.linktracker.scrapper.exception.LinkNotFoundException;
import backend.academy.linktracker.scrapper.repository.orm.*;
import backend.academy.linktracker.scrapper.repository.orm.entity.*;
import backend.academy.linktracker.scrapper.service.LinkService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmLinkService implements LinkService {

    private final ChatJpaRepository chatRepo;
    private final LinkJpaRepository linkRepo;
    private final SubscriptionJpaRepository subRepo;
    private final TagJpaRepository tagRepo;
    private final SubscriptionTagJpaRepository subTagRepo;

    @Override
    @Cacheable(value = "links", key = "#chatId")
    public ListLinksResponse getLinks(long chatId) {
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
    }

    @Override
    @Transactional
    @CacheEvict(value = "links", key = "#chatId")
    public LinkResponse addLink(long chatId, AddLinkRequest request) {
        ChatEntity chat = chatRepo.findById(chatId).orElseThrow(() -> new ChatNotFoundException("Чат не существует"));

        LinkEntity link =
                linkRepo.findByUrl(request.link()).orElseGet(() -> linkRepo.save(new LinkEntity(request.link())));

        SubscriptionId subId = new SubscriptionId(chatId, link.getId());
        if (subRepo.existsById(subId)) {
            throw new LinkAlreadyTrackedException("Ссылка уже отслеживается");
        }

        subRepo.save(new SubscriptionEntity(chat, link));

        if (request.tags() != null) {
            for (String tagName : request.tags()) {
                TagEntity tag = tagRepo.findByName(tagName).orElseGet(() -> tagRepo.save(new TagEntity(tagName)));
                subTagRepo.save(new SubscriptionTagEntity(chatId, link.getId(), tag.getId()));
            }
        }

        List<String> tags = subTagRepo.findTagNames(chatId, link.getId());
        return new LinkResponse(link.getId(), link.getUrl(), tags);
    }

    @Override
    @Transactional
    @CacheEvict(value = "links", key = "#chatId")
    public LinkResponse removeLink(long chatId, RemoveLinkRequest request) {
        LinkEntity link =
                linkRepo.findByUrl(request.link()).orElseThrow(() -> new LinkNotFoundException("Ссылка не найдена"));

        int deleted = subRepo.deleteByChatIdAndLinkId(chatId, link.getId());
        if (deleted == 0) {
            throw new LinkNotFoundException("Ссылка не найдена");
        }

        return new LinkResponse(link.getId(), link.getUrl(), List.of());
    }
}
