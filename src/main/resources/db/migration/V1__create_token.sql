create table token (
    id           uuid primary key,
    token_value  varchar(16) not null unique,
    fingerprint  varchar(64) not null,
    last4        char(4)     not null,
    requestor_id varchar(64) not null,
    status       varchar(10) not null
                 check (status in ('ACTIVE', 'SUSPENDED', 'DELETED')),
    created_at   timestamptz not null default now()
);

create index token_requestor_idx on token (requestor_id);