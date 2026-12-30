alter table token alter column fingerprint type varchar(80);
alter table idempotency alter column request_hash type varchar(80);

create table payment_attempt (
    id          bigint generated always as identity primary key,
    mandate_id  uuid        not null,
    actor       varchar(64) not null,
    request_id  varchar(64) not null,
    merchant_id varchar(64) not null,
    amount      bigint      not null,
    outcome     varchar(40) not null,
    created_at  timestamptz not null default now()
);

create trigger payment_attempt_append_only
    before update or delete on payment_attempt
    for each row execute function block_audit_change();