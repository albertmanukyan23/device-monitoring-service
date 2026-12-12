-- registered physical devices that send metrics
create table devices (
    id           bigserial    primary key,
    name         varchar(255) not null,
    type         varchar(50)  not null,
    location     text         not null,
    attributes   jsonb        not null default '{}',
    status       varchar(15)  not null,
    -- only the SHA-256 of the device key is stored; the plain key is shown once at registration
    api_key_hash varchar(64)  not null,
    -- the operator who registered the device; receives its alert notifications
    manager_id   bigint       not null,
    created_at   timestamptz  not null default now(),
    constraint fk_devices_manager foreign key (manager_id) references users (id),
    constraint ck_devices_type check (type in ('SENSOR', 'GATEWAY', 'CONTROLLER')),
    constraint ck_devices_status check (status in ('ACTIVE', 'INACTIVE')),
    constraint uq_devices_api_key_hash unique (api_key_hash)
);

create index idx_devices_manager_id on devices (manager_id);
