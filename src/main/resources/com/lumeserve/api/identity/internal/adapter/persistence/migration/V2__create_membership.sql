create table identity.membership (
    account_id uuid not null,
    id uuid not null,
    person_id uuid not null references identity.person (id),
    role text not null check (role in ('OWNER')),
    created_at timestamptz not null,
    version bigint not null,
    primary key (account_id, id),
    unique (account_id, person_id)
);

create index membership_person on identity.membership (person_id);

create policy across_accounts on identity.membership for select using (true);
