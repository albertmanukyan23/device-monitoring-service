-- alerts opened and closed by rule evaluation, kept as history after closing
create table alert_instances (
    id            bigserial    primary key,
    device_id     bigint       not null,
    rule_id       bigint,
    metric_name   varchar(255) not null,
    trigger_value numeric      not null,
    severity      varchar(50)  not null,
    status        varchar(50)  not null,
    opened_at     timestamptz  not null,
    closed_at     timestamptz,
    created_at    timestamptz  not null default now(),
    constraint fk_alert_instances_device foreign key (device_id) references devices (id),

    constraint fk_alert_instances_rule foreign key (rule_id) references alert_rules (id) on delete set null,
    constraint ck_alert_instances_severity check (severity in ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    constraint ck_alert_instances_status check (status in ('OPEN', 'CLOSED')),
    constraint ck_alert_instances_closed_at check ((status = 'OPEN') = (closed_at is null)),
    constraint ck_alert_instances_closed_after_opened check (closed_at >= opened_at)
);

-- enforces one open alert per rule even under concurrent metric ingestion
create unique index uq_alert_instances_rule_id_open on alert_instances (rule_id) where status = 'OPEN';
create index idx_alert_instances_rule_id on alert_instances (rule_id);
create index idx_alert_instances_device_id_status on alert_instances (device_id, status);
