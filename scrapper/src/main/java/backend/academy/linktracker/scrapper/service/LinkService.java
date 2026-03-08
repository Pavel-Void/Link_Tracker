package backend.academy.linktracker.scrapper.service;

import backend.academy.linktracker.scrapper.dto.AddLinkRequest;
import backend.academy.linktracker.scrapper.dto.LinkResponse;
import backend.academy.linktracker.scrapper.dto.ListLinksResponse;
import backend.academy.linktracker.scrapper.dto.RemoveLinkRequest;
import backend.academy.linktracker.scrapper.model.TrackedLink;
import backend.academy.linktracker.scrapper.repository.LinkRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
@RequiredArgsConstructor
public class LinkService {

    private final LinkRepository linkRepository;

    public ListLinksResponse getLinks(long chatId) {
        List<LinkResponse> links = linkRepository.findByChatId(chatId).stream()
                .map(l -> new LinkResponse(l.id(), l.url(), l.tags()))
                .toList();
        return new ListLinksResponse(links, links.size());
    }

    public LinkResponse addLink(long chatId, AddLinkRequest request) {
        linkRepository.findByChatIdAndUrl(chatId, request.link()).ifPresent(existing -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ссылка уже отслеживается");
        });
        TrackedLink saved = linkRepository.save(chatId, request.link(), request.tags());
        return new LinkResponse(saved.id(), saved.url(), saved.tags());
    }

    public LinkResponse removeLink(long chatId, RemoveLinkRequest request) {
        return linkRepository
                .deleteByChatIdAndUrl(chatId, request.link())
                .map(l -> new LinkResponse(l.id(), l.url(), l.tags()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ссылка не найдена"));
    }
}
