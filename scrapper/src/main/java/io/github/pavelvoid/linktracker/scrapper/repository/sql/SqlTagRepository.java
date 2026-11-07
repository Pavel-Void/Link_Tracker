package io.github.pavelvoid.linktracker.scrapper.repository.sql;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class SqlTagRepository {

    public record LinkTagRow(long linkId, String tagName) {}

    private final JdbcClient jdbc;

    public SqlTagRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long ensureTag(String name) {
        jdbc.sql("insert into tags(name) values (:n) on conflict (name) do nothing")
                .param("n", name)
                .update();

        return jdbc.sql("select id from tags where name = :n")
                .param("n", name)
                .query(Long.class)
                .single();
    }

    public void addTagToSubscription(long chatId, long linkId, long tagId) {
        jdbc.sql("""
            insert into subscription_tags(chat_id, link_id, tag_id)
            values (:c, :l, :t)
            on conflict do nothing
            """).param("c", chatId).param("l", linkId).param("t", tagId).update();
    }

    public List<String> findTagsForSubscription(long chatId, long linkId) {
        return jdbc.sql("""
            select t.name
            from subscription_tags st
            join tags t on t.id = st.tag_id
            where st.chat_id = :c and st.link_id = :l
            order by t.name
            """)
                .param("c", chatId)
                .param("l", linkId)
                .query(String.class)
                .list();
    }

    public List<LinkTagRow> findTagsByChatId(long chatId) {
        return jdbc.sql("""
            select st.link_id, t.name
            from subscription_tags st
            join tags t on t.id = st.tag_id
            where st.chat_id = :c
            order by st.link_id, t.name
            """)
                .param("c", chatId)
                .query((rs, rn) -> new LinkTagRow(rs.getLong("link_id"), rs.getString("name")))
                .list();
    }
}
