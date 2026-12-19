create table identity.oauth_authorization (
    id uuid primary key,
    client_id text not null check (char_length(client_id) <= 2000),
    client_name text not null check (char_length(client_name) between 1 and 100),
    document_redirect_uris text[] check (cardinality(document_redirect_uris) between 1 and 10),
    document_fetched_at timestamptz,
    redirect_uri text not null check (char_length(redirect_uri) <= 2000),
    code_challenge text not null check (char_length(code_challenge) = 43),
    state text check (char_length(state) <= 1000),
    created_at timestamptz not null,
    expires_at timestamptz not null,
    connection_id uuid,
    code_hash bytea unique,
    code_expires_at timestamptz,
    used_at timestamptz,
    denied_at timestamptz,
    version bigint not null,
    check ((document_redirect_uris is null) = (document_fetched_at is null)),
    check ((connection_id is null) = (code_hash is null) and (code_hash is null) = (code_expires_at is null))
);

create index oauth_authorization_dead
    on identity.oauth_authorization (least(used_at, denied_at, code_expires_at, expires_at));
create index oauth_authorization_connection on identity.oauth_authorization (connection_id);
