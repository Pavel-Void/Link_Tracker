package io.github.pavelvoid.linktracker.scrapper.service.cache;

import io.github.pavelvoid.linktracker.scrapper.dto.ListLinksResponse;

public interface LinksCacheService {
    ListLinksResponse getFromCache(long chatId);

    void putInCache(long chatId, ListLinksResponse response);

    void invalidateCache(long chatId);

    boolean isCacheEnabled();
}
