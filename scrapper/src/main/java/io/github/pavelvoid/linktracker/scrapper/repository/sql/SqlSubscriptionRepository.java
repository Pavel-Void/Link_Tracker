package io.github.pavelvoid.linktracker.scrapper.repository.sql;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkResponse;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SqlSubscriptionRepository {

    private final JdbcClient jdbc;

    public SqlSubscriptionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean exists(long chatId, long linkId) {
        Integer one = jdbc.sql("select 1 from subscriptions where chat_id=:c and link_id=:l")
                .param("c", chatId)
                .param("l", linkId)
                .query(Integer.class)
                .optional()
                .orElse(null);
        return one != null;
    }

    public void insert(long chatId, long linkId) {
        jdbc.sql("insert into subscriptions(chat_id, link_id) values (:c, :l)")
                .param("c", chatId)
                .param("l", linkId)
                .update();
    }

    public int deleteByChatIdAndUrl(long chatId, String url) {
        return jdbc.sql("""
            delete from subscriptions s
            using links l
            where s.link_id = l.id
              and s.chat_id = :c
              and l.url = :url
            """).param("c", chatId).param("url", url).update();
    }

    public List<Long> findChatIdsByLinkId(long linkId) {
        return jdbc.sql("select chat_id from subscriptions where link_id = :id")
                .param("id", linkId)
                .query(Long.class)
                .list();
    }

    public List<LinkResponse> findPage(long chatId, long after, int limit, String tag) {
        return jdbc.sql("""
                select l.id, l.url, array(
                    select t.name from subscription_tags st join tags t on t.id = st.tag_id
                    where st.chat_id = s.chat_id and st.link_id = s.link_id order by t.name
                ) as tags
                from subscriptions s join links l on l.id = s.link_id
                where s.chat_id = :chatId and s.link_id > :after
                    and (:tag = '' or exists (
                        select 1 from subscription_tags st join tags t on t.id = st.tag_id
                        where st.chat_id = s.chat_id and st.link_id = s.link_id and t.name = :tag
                    ))
                order by s.link_id limit :limit
                """)
                .param("chatId", chatId)
                .param("after", after)
                .param("limit", limit)
                .param("tag", tag)
                .query((rs, row) -> new LinkResponse(rs.getLong("id"), rs.getString("url"), List.of((String[])
                        rs.getArray("tags").getArray())))
                .list();
    }

    public List<SqlLinkRepository.LinkRow> findLinksByChatId(long chatId) {
        return jdbc.sql("""
            select l.id, l.url, l.last_checked_at
            from subscriptions s
            join links l on l.id = s.link_id
            where s.chat_id = :c
            order by l.id
            """)
                .param("c", chatId)
                .query((rs, rn) -> new SqlLinkRepository.LinkRow(
                        rs.getLong("id"),
                        rs.getString("url"),
                        Optional.ofNullable(rs.getObject("last_checked_at", OffsetDateTime.class))
                                .map(OffsetDateTime::toInstant)
                                .orElse(null)))
                .list();
    }
}
