create table listing.text (
    account_id uuid not null,
    id uuid not null,
    primary key (account_id, id)
);

create table listing.translation (
    account_id uuid not null,
    id uuid not null default uuidv7(),
    text_id uuid not null,
    language text not null check (language in ('pt', 'en')),
    value text not null,
    primary key (account_id, id),
    foreign key (account_id, text_id) references listing.text (account_id, id) on delete cascade,
    unique (account_id, text_id, language)
);

create table listing.listing (
    account_id uuid not null,
    id uuid not null,
    name_text_id uuid,
    description_text_id uuid,
    photo_key text,
    created_at timestamptz not null,
    version bigint not null,
    primary key (account_id, id),
    foreign key (account_id, name_text_id) references listing.text (account_id, id),
    foreign key (account_id, description_text_id) references listing.text (account_id, id)
);

create table listing.offer (
    account_id uuid not null,
    id uuid not null,
    listing_id uuid not null,
    position smallint not null check (position >= 0),
    label_text_id uuid,
    quantity_amount integer check (quantity_amount > 0),
    quantity_unit text check (quantity_unit in ('ML', 'G')),
    units integer not null check (units >= 1),
    price_cents bigint not null check (price_cents > 0),
    price_currency char(3) not null check (price_currency in ('EUR')),
    primary key (account_id, id),
    foreign key (account_id, listing_id) references listing.listing (account_id, id) on delete cascade,
    foreign key (account_id, label_text_id) references listing.text (account_id, id),
    constraint offer_position_key unique (account_id, listing_id, position)
        deferrable initially deferred,
    constraint offer_quantity_check check ((quantity_amount is null) = (quantity_unit is null))
);

create index listing_name_text on listing.listing (account_id, name_text_id);
create index listing_description_text on listing.listing (account_id, description_text_id);
create index offer_label_text on listing.offer (account_id, label_text_id);
