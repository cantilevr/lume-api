create table test_module.test_thing (
    account_id uuid not null,
    id uuid not null,
    name text not null,
    primary key (account_id, id)
);
