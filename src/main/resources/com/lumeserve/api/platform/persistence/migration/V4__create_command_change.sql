alter table platform.command add unique (account_id, id);

create table platform.command_change (
    id uuid primary key default uuidv7(),
    account_id uuid not null,
    command_id uuid not null,
    table_name text not null,
    row_id uuid not null,
    before jsonb,
    after jsonb,
    foreign key (account_id, command_id) references platform.command (account_id, id) on delete cascade
);

create index command_change_account_command on platform.command_change (account_id, command_id);

create function platform.record_change() returns trigger
    language plpgsql
as $$
declare
    command_id text := current_setting('app.command_id', true);
    before jsonb;
    after jsonb;
    changed jsonb;
begin
    if current_user <> 'lume_app' then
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
        (changed ->> 'account_id')::uuid,
        command_id::uuid,
        tg_table_schema || '.' || tg_table_name,
        (changed ->> 'id')::uuid,
        before,
        after
    );
    return null;
end;
$$;
