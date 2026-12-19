create table identity.oauth_token (
    id uuid primary key,
    connection_id uuid not null,
    kind text not null check (kind in ('access', 'refresh')),
    token_hash bytea not null unique,
    created_at timestamptz not null,
    expires_at timestamptz not null,
    last_used_at timestamptz check (last_used_at is null or kind = 'access'),
    rotated_at timestamptz check (rotated_at is null or kind = 'refresh'),
    version bigint not null
);

create index oauth_token_connection on identity.oauth_token (connection_id);
create index oauth_token_expiry on identity.oauth_token (kind, expires_at);
