package backend.academy.linktracker.scrapper.service.cache;

import backend.academy.linktracker.scrapper.dto.ListLinksResponse;

public interface LinksCacheService {
    ListLinksResponse getFromCache(long chatId);

    void putInCache(long chatId, ListLinksResponse response);

    void invalidateCache(long chatId);

    boolean isCacheEnabled();
}
