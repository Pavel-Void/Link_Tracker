package backend.academy.linktracker.scrapper.service.orm;

import backend.academy.linktracker.scrapper.repository.orm.ChatJpaRepository;
import backend.academy.linktracker.scrapper.repository.orm.entity.ChatEntity;
import backend.academy.linktracker.scrapper.service.ChatService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "ORM")
public class OrmChatService implements ChatService {

    private final ChatJpaRepository repo;

    public OrmChatService(ChatJpaRepository repo) {
        this.repo = repo;
    }

    @Override
    public void register(long chatId) {
        repo.save(new ChatEntity(chatId));
    }

    @Override
    public void delete(long chatId) {
        repo.deleteById(chatId);
    }

    @Override
    public boolean isRegistered(long chatId) {
        return repo.existsById(chatId);
    }
}
