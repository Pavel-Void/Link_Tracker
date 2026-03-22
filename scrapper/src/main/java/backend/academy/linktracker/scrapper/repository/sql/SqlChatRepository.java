package backend.academy.linktracker.scrapper.repository.sql;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SqlChatRepository {
    private final JdbcClient jdbc;

    public SqlChatRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean exists(long chatId) {
        Integer one = jdbc.sql("select 1 from chats where id = :id")
            .param("id", chatId)
            .query(Integer.class)
            .optional()
            .orElse(null);
        return one != null;
    }

    public void insert(long chatId) throws DuplicateKeyException {
        jdbc.sql("insert into chats(id) values (:id)")
            .param("id", chatId)
            .update();
    }

    public int delete(long chatId) {
        return jdbc.sql("delete from chats where id = :id")
            .param("id", chatId)
            .update();
    }
}
