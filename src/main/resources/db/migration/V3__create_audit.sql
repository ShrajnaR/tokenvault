create table token_audit (
    id          bigint generated always as identity primary key,
    token_id    uuid not null references token (id),
    actor       varchar(64) not null,
    from_status varchar(10),
    to_status   varchar(10) not null,
    changed_at  timestamptz not null default now()
);

create function block_audit_change() returns trigger language plpgsql as $$
begin
    raise exception 'audit rows cannot be changed or deleted';
end $$;

create trigger token_audit_append_only
    before update or delete on token_audit
    for each row execute function block_audit_change();