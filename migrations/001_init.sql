create table if not exists chats
(
    id         bigint primary key,
    created_at timestamptz not null default now()
);

create table if not exists links
(
    id              bigserial primary key,
    url             text        not null unique,
    created_at      timestamptz not null default now(),
    last_checked_at timestamptz,
    last_updated_at timestamptz
);

create table if not exists subscriptions
(
    chat_id    bigint      not null references chats (id) on delete cascade,
    link_id    bigint      not null references links (id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (chat_id, link_id)
);

create table if not exists tags
(
    id   bigserial primary key,
    name text not null unique
);

create table if not exists subscription_tags
(
    chat_id bigint not null,
    link_id bigint not null,
    tag_id  bigint not null references tags (id) on delete cascade,
    primary key (chat_id, link_id, tag_id),
    constraint fk_subscription_tags_subscription
        foreign key (chat_id, link_id)
            references subscriptions (chat_id, link_id)
            on delete cascade
);
