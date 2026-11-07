package io.github.pavelvoid.linktracker.scrapper.repository.orm;

import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.SubscriptionTagEntity;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.SubscriptionTagId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SubscriptionTagJpaRepository extends JpaRepository<SubscriptionTagEntity, SubscriptionTagId> {

    @Query("""
       select t.name
       from SubscriptionTagEntity st
       join TagEntity t on t.id = st.id.tagId
       where st.id.chatId = :chatId and st.id.linkId = :linkId
       order by t.name
       """)
    List<String> findTagNames(long chatId, long linkId);

    @Query("""
       select st.id.linkId, t.name
       from SubscriptionTagEntity st
       join TagEntity t on t.id = st.id.tagId
       where st.id.chatId = :chatId
       order by st.id.linkId, t.name
       """)
    List<Object[]> findTagNamesByChatId(long chatId);
}
