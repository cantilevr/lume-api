grant usage on schema ${flyway:defaultSchema} to lume_app;
grant select, insert, update, delete on all tables in schema ${flyway:defaultSchema} to lume_app;
grant usage on all sequences in schema ${flyway:defaultSchema} to lume_app;
grant execute on all functions in schema ${flyway:defaultSchema} to lume_app;
revoke all on ${flyway:defaultSchema}.flyway_schema_history from lume_app;

do $$
declare
    t record;
begin
    for t in
        select c.relname
        from pg_class c
            join pg_namespace n on n.oid = c.relnamespace
            join pg_attribute a on a.attrelid = c.oid and a.attname = 'account_id' and not a.attisdropped
        where n.nspname = '${flyway:defaultSchema}'
            and c.relkind in ('r', 'p')
            and (n.nspname, c.relname) <> ('platform', 'command_claim')
            and not exists (select from pg_policy p where p.polrelid = c.oid and p.polname = 'in_account')
    loop
        execute format('alter table %I.%I enable row level security', '${flyway:defaultSchema}', t.relname);
        execute format(
            'create policy in_account on %I.%I'
                ' using (account_id = (select platform.current_account()))'
                ' with check (account_id = (select platform.current_account()))',
            '${flyway:defaultSchema}', t.relname
        );
    end loop;
end;
$$;
