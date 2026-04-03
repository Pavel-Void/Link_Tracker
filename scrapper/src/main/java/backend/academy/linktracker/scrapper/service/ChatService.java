package backend.academy.linktracker.scrapper.service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class ChatService {

    private final Set<Long> registeredChats = ConcurrentHashMap.newKeySet();

    public void register(long chatId) {
        registeredChats.add(chatId);
    }

    public void delete(long chatId) {
        registeredChats.remove(chatId);
    }

    public boolean isRegistered(long chatId) {
        return registeredChats.contains(chatId);
    }
}
