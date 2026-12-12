-- operator-defined thresholds that open an alert when a device metric violates them
create table alert_rules (
    id                bigserial    primary key,
    device_id         bigint       not null,
    metric_name       varchar(255) not null,
    operator          varchar(15)  not null,
    threshold         numeric      not null,
    severity          varchar(15)  not null,
    enabled           boolean      not null default true,
    -- measured_at of the newest metric evaluated against the rule; older readings arriving late are not evaluated
    last_evaluated_at timestamptz,
    created_at        timestamptz  not null default now(),
    constraint fk_alert_rules_device foreign key (device_id) references devices (id),
    constraint ck_alert_rules_operator check (operator in ('GREATER_THAN', 'LESS_THAN', 'EQUALS')),
    constraint ck_alert_rules_severity check (severity in ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    -- several rules may watch one metric (tiered thresholds), but an identical condition would open duplicate alerts;
    -- the index also serves rule lookup by (device_id, metric_name) during evaluation
    constraint uq_alert_rules_condition unique (device_id, metric_name, operator, threshold)
);
