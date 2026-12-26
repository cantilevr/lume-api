create collation cellar.primary (provider = icu, locale = 'und-u-ks-level1', deterministic = false);

drop index cellar.wine_list_order;
create index wine_list_order on cellar.wine (
    account_id,
    producer collate cellar.primary nulls last,
    region collate cellar.primary nulls last,
    vintage nulls last,
    id
);

drop index cellar.wine_same;
create index wine_same on cellar.wine (account_id, producer collate cellar.primary, vintage);

drop index cellar.wine_grape_grape_key;
create unique index wine_grape_grape_key
    on cellar.wine_grape (account_id, wine_id, grape collate cellar.primary);

drop collation cellar.pt_primary;
