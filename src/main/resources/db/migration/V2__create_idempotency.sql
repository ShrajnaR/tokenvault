create table idempotency (
    requestor_id varchar(64) not null,
    idem_key     varchar(64) not null,
    request_hash varchar(64) not null,
    token_id     uuid not null
                 references token (id) deferrable initially deferred,
    primary key (requestor_id, idem_key)
);