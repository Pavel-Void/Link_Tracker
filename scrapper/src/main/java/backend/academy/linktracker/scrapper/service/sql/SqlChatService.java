package backend.academy.linktracker.scrapper.service.sql;

import backend.academy.linktracker.scrapper.repository.sql.SqlChatRepository;
import backend.academy.linktracker.scrapper.service.ChatService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "app.database", name = "access-type", havingValue = "SQL", matchIfMissing = true)
public class SqlChatService implements ChatService {

    private final SqlChatRepository repo;

    public SqlChatService(SqlChatRepository repo) {
        this.repo = repo;
    }

    @Override
    public void register(long chatId) {
        repo.insert(chatId);
    }

    @Override
    public void delete(long chatId) {
        repo.delete(chatId);
    }

    @Override
    public boolean isRegistered(long chatId) {
        return repo.exists(chatId);
    }
}
