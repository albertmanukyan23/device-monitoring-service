-- measurements reported by devices, one row per reading
create table metrics (
    id          bigserial    primary key,
    device_id   bigint       not null,
    name        varchar(255) not null,
    value       numeric      not null,
    measured_at timestamptz  not null,
    created_at  timestamptz  not null default now(),

    constraint fk_metrics_device foreign key (device_id) references devices (id)
);

create index idx_metrics_device_id_name_measured_at on metrics (device_id, name, measured_at);
