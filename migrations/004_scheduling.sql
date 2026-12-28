alter table links add column next_check_at timestamptz not null default now(),
                  add column check_failures integer not null default 0;
create index idx_links_due on links (next_check_at, id);
create index idx_outbox_sent_at on notification_outbox (sent_at) where status = 'SENT';
