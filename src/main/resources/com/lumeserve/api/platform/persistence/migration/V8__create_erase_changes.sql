create index command_change_account_row on platform.command_change (account_id, table_name, row_id);

create function platform.erase_changes(table_name text, row_ids uuid[]) returns integer
    language plpgsql
    security definer
    set search_path = pg_catalog, platform, pg_temp
as $$
declare
    account uuid := platform.current_account();
    command_id text := pg_catalog.current_setting('app.command_id', true);
    parts text[];
    traced boolean;
    live boolean;
    erased integer;
begin
    if command_id is null or command_id = '' then
        raise exception 'change history was erased outside a command';
    end if;
    parts := pg_catalog.parse_ident(table_name);
    if pg_catalog.cardinality(parts) <> 2 then
        raise exception 'change history can''t be erased for %', table_name;
    end if;
    select exists (
        select
        from pg_catalog.pg_trigger g
            join pg_catalog.pg_class c on c.oid = g.tgrelid
            join pg_catalog.pg_namespace n on n.oid = c.relnamespace
        where n.nspname = parts[1]
            and c.relname = parts[2]
            and c.relkind in ('r', 'p')
            and c.relowner = (select r.oid from pg_catalog.pg_roles r where r.rolname = current_user)
            and g.tgname = 'record_change'
            and g.tgfoid = 'platform.record_change'::regproc
    ) into traced;
    if not traced then
        raise exception 'change history can''t be erased for %, which it isn''t kept for', table_name;
    end if;
    execute pg_catalog.format('select exists (select from %I.%I where id = any($1))', parts[1], parts[2])
        into live
        using row_ids;
    if live then
        raise exception 'change history of a row of % that still exists can''t be erased', table_name;
    end if;
    delete from platform.command_change c
    where c.account_id = account
        and c.table_name = parts[1] || '.' || parts[2]
        and c.row_id = any(row_ids);
    get diagnostics erased = row_count;
    return erased;
end;
$$;
