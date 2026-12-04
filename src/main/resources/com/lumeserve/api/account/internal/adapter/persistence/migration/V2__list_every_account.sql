create collation account.pt_primary (provider = icu, locale = 'pt-u-ks-level1', deterministic = false);

create index account_by_name on account.account (name collate account.pt_primary, id);

alter table account.account_product enable row level security;
drop policy if exists in_account on account.account_product;
create policy in_account on account.account_product
    using (
        case
            when current_setting('app.admin', true) = 'on' then true
            else account_id = (select platform.current_account())
        end
    )
    with check (account_id = (select platform.current_account()));
create policy in_account_update on account.account_product as restrictive for update
    using (account_id = (select platform.current_account()));
create policy in_account_delete on account.account_product as restrictive for delete
    using (account_id = (select platform.current_account()));
