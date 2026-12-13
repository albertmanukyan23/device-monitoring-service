-- operators who manage devices and alert rules through the API
create table users (
    id            bigserial    primary key,
    name          varchar(255) not null,
    surname       varchar(255) not null,
    email         varchar(255) not null,
    password_hash varchar(255) not null,
    created_at    timestamptz  not null default now(),

    constraint uq_users_email unique (email),
    constraint ck_users_email_lower check (email = lower(email))
);
