create table mandate (
    id           uuid primary key,
    token_id     uuid not null references token (id),
    merchant_id  varchar(64) not null,
    total_budget bigint not null check (total_budget > 0),
    spent        bigint not null default 0 check (spent >= 0 and spent <= total_budget),
    expires_at   timestamptz not null,
    public_key   varchar(200) not null,
    revoked_at   timestamptz,
    created_at   timestamptz not null default now()
);