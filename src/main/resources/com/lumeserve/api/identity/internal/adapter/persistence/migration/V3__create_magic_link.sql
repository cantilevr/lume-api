create table identity.magic_link (
    id uuid primary key,
    person_id uuid not null references identity.person (id),
    purpose text not null check (purpose in ('sign-in', 'invite')),
    created_at timestamptz not null,
    token_hash bytea unique,
    issued_at timestamptz,
    expires_at timestamptz,
    used_at timestamptz,
    cancelled_at timestamptz,
    version bigint not null,
    check ((token_hash is null) = (issued_at is null) and (issued_at is null) = (expires_at is null))
);

create index magic_link_person on identity.magic_link (person_id);
