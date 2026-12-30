create table payment (
    mandate_id  uuid         not null references mandate (id),
    request_id  varchar(64)  not null,
    merchant_id varchar(64)  not null,
    amount      bigint       not null check (amount > 0),
    signature   varchar(200) not null,
    result      varchar(20)  not null,
    created_at  timestamptz  not null default now(),
    primary key (mandate_id, request_id)
);