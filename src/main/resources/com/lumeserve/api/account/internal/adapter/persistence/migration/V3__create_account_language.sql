create table account.account_language (
    account_id uuid not null references account.account (id),
    id uuid not null default uuidv7(),
    language text not null check (language in ('pt', 'en')),
    position smallint not null check (position in (1, 2)),
    primary key (account_id, id),
    unique (account_id, language),
    unique (account_id, position)
);

insert into account.account_language (account_id, language, position)
select id, 'pt', 1 from account.account;

alter table account.account_language enable row level security;
create policy in_account on account.account_language
    using (
        case
            when current_setting('app.admin', true) = 'on' then true
            else account_id = (select platform.current_account())
        end
    )
    with check (account_id = (select platform.current_account()));
create policy in_account_update on account.account_language as restrictive for update
    using (account_id = (select platform.current_account()));
create policy in_account_delete on account.account_language as restrictive for delete
    using (account_id = (select platform.current_account()));
