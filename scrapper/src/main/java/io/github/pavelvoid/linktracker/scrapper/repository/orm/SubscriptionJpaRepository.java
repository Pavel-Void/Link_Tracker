package io.github.pavelvoid.linktracker.scrapper.repository.orm;

import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.SubscriptionEntity;
import io.github.pavelvoid.linktracker.scrapper.repository.orm.entity.SubscriptionId;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SubscriptionJpaRepository extends JpaRepository<SubscriptionEntity, SubscriptionId> {

    @Query("select s from SubscriptionEntity s join fetch s.link where s.chat.id = :chatId")
    List<SubscriptionEntity> findAllByChatId(long chatId);

    @Query("select s.chat.id from SubscriptionEntity s where s.link.id = :linkId")
    List<Long> findChatIdsByLinkId(long linkId);

    @Modifying
    @Query("delete from SubscriptionEntity s where s.chat.id = :chatId and s.link.id = :linkId")
    int deleteByChatIdAndLinkId(long chatId, long linkId);
}
