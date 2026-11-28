create table test_module.widget (
    account_id uuid not null,
    id uuid not null,
    name text not null,
    primary key (account_id, id)
);
