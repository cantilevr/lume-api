create collation cellar.pt_primary (provider = icu, locale = 'pt-u-ks-level1', deterministic = false);

create table cellar.wine (
    account_id uuid not null,
    id uuid not null,
    producer text,
    region text,
    vintage smallint check (vintage >= 1800),
    alcohol smallint check (alcohol between 0 and 250),
    sheet_key text,
    status text not null check (status in ('DRAFT', 'PUBLISHED')),
    created_at timestamptz not null,
    version bigint not null,
    primary key (account_id, id)
);

create index wine_list_order on cellar.wine (
    account_id,
    producer collate cellar.pt_primary nulls last,
    region collate cellar.pt_primary nulls last,
    vintage nulls last,
    id
);

create table cellar.wine_grape (
    account_id uuid not null,
    id uuid not null default uuidv7(),
    wine_id uuid not null,
    position smallint not null check (position >= 0),
    grape text not null check (char_length(grape) between 1 and 120),
    primary key (account_id, id),
    foreign key (account_id, wine_id) references cellar.wine (account_id, id) on delete cascade,
    constraint wine_grape_position_key unique (account_id, wine_id, position)
);

create unique index wine_grape_grape_key
    on cellar.wine_grape (account_id, wine_id, grape collate cellar.pt_primary);
