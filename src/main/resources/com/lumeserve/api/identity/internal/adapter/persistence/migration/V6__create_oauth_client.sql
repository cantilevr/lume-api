create table identity.oauth_client (
    id uuid primary key,
    client_id text not null unique check (char_length(client_id) <= 2000),
    kind text not null check (kind in ('metadata-document', 'registered')),
    name text not null check (char_length(name) between 1 and 100),
    redirect_uris text[] not null check (cardinality(redirect_uris) between 1 and 10),
    fetched_at timestamptz,
    created_at timestamptz not null,
    last_used_at timestamptz not null,
    version bigint not null,
    check ((kind = 'metadata-document') = (fetched_at is not null))
);

create index oauth_client_last_used on identity.oauth_client (last_used_at);
