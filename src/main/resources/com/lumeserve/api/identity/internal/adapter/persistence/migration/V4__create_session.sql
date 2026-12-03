create table identity.session (
    id uuid primary key,
    person_id uuid not null references identity.person (id),
    token_hash bytea not null unique,
    user_agent text not null check (char_length(user_agent) <= 512),
    created_at timestamptz not null,
    last_used_at timestamptz not null,
    ended_at timestamptz,
    version bigint not null
);
