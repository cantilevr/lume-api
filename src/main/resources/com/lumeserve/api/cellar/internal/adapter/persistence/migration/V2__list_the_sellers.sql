-- List the sellers reads which accounts have a published wine across every account: an
-- @EveryAccount transaction, which sets app.admin, sees every account's published wines, and no
-- draft. Writes stay held to the account (see patterns/tenancy.md).
alter table cellar.wine enable row level security;
drop policy if exists in_account on cellar.wine;
create policy in_account on cellar.wine
    using (
        case
            when current_setting('app.admin', true) = 'on' then status = 'PUBLISHED'
            else account_id = (select platform.current_account())
        end
    )
    with check (account_id = (select platform.current_account()));
create policy in_account_update on cellar.wine as restrictive for update
    using (account_id = (select platform.current_account()));
create policy in_account_delete on cellar.wine as restrictive for delete
    using (account_id = (select platform.current_account()));
