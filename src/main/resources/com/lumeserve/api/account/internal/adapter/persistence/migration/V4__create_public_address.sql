create table account.public_address (
    account_id uuid not null unique references account.account (id),
    id uuid not null default uuidv7(),
    address text not null,
    claimed_at timestamptz not null,
    primary key (account_id, id),
    constraint public_address_address_key unique (address)
);

create policy across_accounts on account.public_address for select using (true);
