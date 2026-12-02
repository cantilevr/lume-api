create table account.account (
    id uuid primary key,
    name text not null check (char_length(name) between 1 and 80),
    logo_key text,
    whatsapp text,
    opened_at timestamptz not null,
    version bigint not null
);

alter table account.account enable row level security;

create policy in_account_or_admin on account.account for select using (
    case
        when current_setting('app.admin', true) = 'on' then true
        else id = (select platform.current_account())
    end
);
create policy in_account_insert on account.account for insert
    with check (id = (select platform.current_account()));
create policy in_account_update on account.account for update
    using (id = (select platform.current_account()))
    with check (id = (select platform.current_account()));
create policy in_account_delete on account.account for delete
    using (id = (select platform.current_account()));

create trigger record_change after insert or update or delete on account.account
    for each row execute function platform.record_change();

create table account.account_product (
    account_id uuid not null references account.account (id),
    id uuid not null default uuidv7(),
    product text not null check (product in (
        'team', 'menu', 'cellar', 'floor', 'reservations', 'orders', 'kitchen', 'payments',
        'invoicing', 'stock', 'crm', 'delivery', 'analytics', 'restaurant-apps'
    )),
    turned_on_at timestamptz not null,
    primary key (account_id, id),
    unique (account_id, product)
);
