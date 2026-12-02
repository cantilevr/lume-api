create or replace function platform.record_change() returns trigger
    language plpgsql
as $$
declare
    command_id text := current_setting('app.command_id', true);
    before jsonb;
    after jsonb;
    changed jsonb;
begin
    if session_user <> 'lume_app' then
        return null;
    end if;
    if command_id is null or command_id = '' then
        raise exception 'a table that belongs to an account was written outside a command';
    end if;
    if tg_op <> 'INSERT' then
        before := to_jsonb(old);
    end if;
    if tg_op <> 'DELETE' then
        after := to_jsonb(new);
    end if;
    changed := coalesce(after, before);
    insert into platform.command_change (account_id, command_id, table_name, row_id, before, after)
    values (
        case
            when changed ? 'account_id' then (changed ->> 'account_id')::uuid
            else platform.current_account()
        end,
        command_id::uuid,
        tg_table_schema || '.' || tg_table_name,
        (changed ->> 'id')::uuid,
        before,
        after
    );
    return null;
end;
$$;
