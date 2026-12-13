-- alert notifications waiting for delivery; written in the same transaction as the alert that triggers them
create table notification_outbox (
    id                bigserial     primary key,
    alert_id          bigint        not null,
    recipient_id      bigint        not null,
    recipient_address varchar(255)  not null,
    channel           varchar(50)   not null,
    summary           text          not null,
    status            varchar(50)   not null,
    attempts          int           not null default 0,
    next_attempt_at   timestamptz   not null,
    -- a claimed (PROCESSING) row whose lease has passed belongs to a crashed dispatcher and is claimed again
    locked_until      timestamptz,
    last_error        varchar(1000),
    sent_at           timestamptz,
    created_at        timestamptz   not null default now(),

    constraint fk_notification_outbox_alert foreign key (alert_id) references alert_instances (id),
    constraint fk_notification_outbox_recipient foreign key (recipient_id) references users (id),
    constraint ck_notification_outbox_channel check (channel in ('EMAIL', 'SMS', 'PUSH')),
    constraint ck_notification_outbox_status check (status in ('PENDING', 'PROCESSING', 'SENT', 'FAILED')),
    constraint ck_notification_outbox_attempts check (attempts >= 0)
);

create index idx_notification_outbox_status_next_attempt_at on notification_outbox (status, next_attempt_at);
create index idx_notification_outbox_alert_id on notification_outbox (alert_id);
create index idx_notification_outbox_recipient_id on notification_outbox (recipient_id);
