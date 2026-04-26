create table if not exists notification_outbox
(
    id            bigserial primary key,
    topic         text        not null,
    message_key   text        not null,
    payload       text        not null,
    status        text        not null default 'PENDING',
    attempts      integer     not null default 0,
    next_attempt_at timestamptz not null default now(),
    last_error    text,
    created_at    timestamptz not null default now(),
    updated_at    timestamptz not null default now(),
    sent_at       timestamptz,
    constraint chk_notification_outbox_status
        check (status in ('PENDING', 'IN_PROGRESS', 'SENT', 'DEAD'))
);

create index if not exists idx_outbox_status_next_attempt
    on notification_outbox (status, next_attempt_at);

create index if not exists idx_outbox_created_at
    on notification_outbox (created_at);

