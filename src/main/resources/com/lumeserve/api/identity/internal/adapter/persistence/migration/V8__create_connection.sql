create table identity.connection (
    account_id uuid not null,
    id uuid not null,
    person_id uuid not null references identity.person (id),
    client_id uuid not null references identity.oauth_client (id),
    redirect_uri text not null check (char_length(redirect_uri) <= 2000),
    created_at timestamptz not null,
    ended_at timestamptz,
    end_reason text
        check (end_reason in ('disconnected', 'revoked', 'refresh-reused', 'membership-gone')),
    version bigint not null,
    primary key (account_id, id),
    check ((ended_at is null) = (end_reason is null))
);

create unique index connection_id_key on identity.connection (id);
create index connection_created on identity.connection (account_id, created_at);

create policy across_accounts on identity.connection for select using (true);
