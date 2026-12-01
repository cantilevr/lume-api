create table platform.command (
    id uuid primary key,
    account_id uuid not null,
    name text not null,
    actor_kind text not null check (actor_kind in ('anonymous', 'person', 'admin', 'system')),
    person_id uuid,
    occurred_at timestamptz not null,
    received_at timestamptz not null,
    caused_by uuid,
    request_hash bytea,
    run uuid,
    state text not null check (state in ('running', 'written', 'done')),
    claimed_at timestamptz,
    result jsonb,
    check ((request_hash is null) = (run is null) and (run is null) = (claimed_at is null))
);

create index command_account_received on platform.command (account_id, received_at);
