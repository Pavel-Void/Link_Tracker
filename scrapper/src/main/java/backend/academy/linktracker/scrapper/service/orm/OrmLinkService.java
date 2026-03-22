package backend.academy.linktracker.scrapper.service.orm;

import backend.academy.linktracker.scrapper.dto.AddLinkRequest;
import backend.academy.linktracker.scrapper.dto.LinkResponse;
import backend.academy.linktracker.scrapper.dto.ListLinksResponse;
import backend.academy.linktracker.scrapper.dto.RemoveLinkRequest;
import backend.academy.linktracker.scrapper.repository.orm.*;
import backend.academy.linktracker.scrapper.repository.orm.entity.*;
import backend.academy.linktracker.scrapper.service.LinkService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmLinkService implements LinkService {

    private final ChatJpaRepository chatRepo;
    private final LinkJpaRepository linkRepo;
    private final SubscriptionJpaRepository subRepo;
    private final TagJpaRepository tagRepo;
    private final SubscriptionTagJpaRepository subTagRepo;

    public OrmLinkService(
            ChatJpaRepository chatRepo,
            LinkJpaRepository linkRepo,
            SubscriptionJpaRepository subRepo,
            TagJpaRepository tagRepo,
            SubscriptionTagJpaRepository subTagRepo) {
        this.chatRepo = chatRepo;
        this.linkRepo = linkRepo;
        this.subRepo = subRepo;
        this.tagRepo = tagRepo;
        this.subTagRepo = subTagRepo;
    }

    @Override
    public ListLinksResponse getLinks(long chatId) {
        var subs = subRepo.findAllByChatId(chatId);
        var links = subs.stream()
                .map(s -> {
                    var link = s.getLink();
                    List<String> tags = subTagRepo.findTagNames(chatId, link.getId());
                    return new LinkResponse(link.getId(), link.getUrl(), tags);
                })
                .toList();
        return new ListLinksResponse(links, links.size());
    }

    @Override
    @Transactional
    public LinkResponse addLink(long chatId, AddLinkRequest request) {
        ChatEntity chat = chatRepo.findById(chatId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Чат не существует"));

        LinkEntity link =
                linkRepo.findByUrl(request.link()).orElseGet(() -> linkRepo.save(new LinkEntity(request.link())));

        SubscriptionId subId = new SubscriptionId(chatId, link.getId());
        if (subRepo.existsById(subId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ссылка уже отслеживается");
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
    public LinkResponse removeLink(long chatId, RemoveLinkRequest request) {
        LinkEntity link = linkRepo.findByUrl(request.link())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ссылка не найдена"));

        SubscriptionId id = new SubscriptionId(chatId, link.getId());
        if (!subRepo.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ссылка не найдена");
        }

        subRepo.deleteById(id);
        return new LinkResponse(link.getId(), link.getUrl(), List.of());
    }
}
