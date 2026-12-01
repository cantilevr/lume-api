create table platform.command (
    id uuid primary key,
    account_id uuid not null,
    name text not null,
    actor_kind text not null,
    person_id uuid,
    occurred_at timestamptz not null,
    received_at timestamptz not null,
    caused_by uuid
);

create index command_account_occurred on platform.command (account_id, occurred_at);

create table platform.command_claim (
    id uuid primary key,
    account_id uuid not null,
    request_hash bytea not null,
    run uuid not null,
    state text not null check (state in ('running', 'written', 'done')),
    claimed_at timestamptz not null,
    result jsonb
);

create index command_claim_state_claimed on platform.command_claim (state, claimed_at);
