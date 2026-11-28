create function platform.current_account() returns uuid
    language plpgsql
    stable
as $$
declare
    setting text := current_setting('app.account_id', true);
begin
    if setting = 'outside' then
        raise exception 'a table that belongs to an account was read outside any account';
    end if;
    if setting is null or setting = '' then
        raise exception 'a table that belongs to an account was read before any account was set';
    end if;
    return setting::uuid;
end;
$$;
