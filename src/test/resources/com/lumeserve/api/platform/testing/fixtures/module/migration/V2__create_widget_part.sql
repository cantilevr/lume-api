create table test_module.widget_part (
    account_id uuid not null,
    id uuid not null,
    widget_id uuid not null,
    primary key (account_id, id),
    foreign key (account_id, widget_id) references test_module.widget (account_id, id) on delete cascade
);
