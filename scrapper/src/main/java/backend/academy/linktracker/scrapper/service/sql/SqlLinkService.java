package backend.academy.linktracker.scrapper.service.sql;

import backend.academy.linktracker.scrapper.dto.AddLinkRequest;
import backend.academy.linktracker.scrapper.dto.LinkResponse;
import backend.academy.linktracker.scrapper.dto.ListLinksResponse;
import backend.academy.linktracker.scrapper.dto.RemoveLinkRequest;
import backend.academy.linktracker.scrapper.repository.sql.SqlLinkRepository;
import backend.academy.linktracker.scrapper.repository.sql.SqlSubscriptionRepository;
import backend.academy.linktracker.scrapper.repository.sql.SqlTagRepository;
import backend.academy.linktracker.scrapper.service.LinkService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "SQL", matchIfMissing = true)
public class SqlLinkService implements LinkService {

    private final SqlLinkRepository linkRepo;
    private final SqlSubscriptionRepository subRepo;
    private final SqlTagRepository tagRepo;

    public SqlLinkService(SqlLinkRepository linkRepo, SqlSubscriptionRepository subRepo, SqlTagRepository tagRepo) {
        this.linkRepo = linkRepo;
        this.subRepo = subRepo;
        this.tagRepo = tagRepo;
    }

    @Override
    public ListLinksResponse getLinks(long chatId) {
        var links = subRepo.findLinksByChatId(chatId).stream()
                .map(link -> {
                    List<String> tags = tagRepo.findTagsForSubscription(chatId, link.id());
                    return new LinkResponse(link.id(), link.url(), tags);
                })
                .toList();
        return new ListLinksResponse(links, links.size());
    }

    @Override
    @Transactional
    public LinkResponse addLink(long chatId, AddLinkRequest request) {
        long linkId = linkRepo.ensureLink(request.link());

        if (subRepo.exists(chatId, linkId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ссылка уже отслеживается");
        }

        subRepo.insert(chatId, linkId);

        if (request.tags() != null) {
            for (String tag : request.tags()) {
                long tagId = tagRepo.ensureTag(tag);
                tagRepo.addTagToSubscription(chatId, linkId, tagId);
            }
        }

        List<String> tags = tagRepo.findTagsForSubscription(chatId, linkId);
        return new LinkResponse(linkId, request.link(), tags);
    }

    @Override
    @Transactional
    public LinkResponse removeLink(long chatId, RemoveLinkRequest request) {
        int deleted = subRepo.deleteByChatIdAndUrl(chatId, request.link());
        if (deleted == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ссылка не найдена");
        }

        var link = linkRepo.findByUrl(request.link())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ссылка не найдена"));

        return new LinkResponse(link.id(), link.url(), List.of());
    }
}
