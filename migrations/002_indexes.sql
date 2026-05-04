create index if not exists idx_subscriptions_chat_id on subscriptions(chat_id);
create index if not exists idx_subscriptions_link_id on subscriptions(link_id);

create index if not exists idx_links_last_checked_at on links(last_checked_at);
create index if not exists idx_links_last_updated_at on links(last_updated_at);

create index if not exists idx_subscription_tags_tag_id on subscription_tags(tag_id);
