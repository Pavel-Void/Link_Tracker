package io.github.pavelvoid.linktracker.scrapper.service;

public interface ChatService {
    void register(long chatId);

    void delete(long chatId);

    boolean isRegistered(long chatId);
}
