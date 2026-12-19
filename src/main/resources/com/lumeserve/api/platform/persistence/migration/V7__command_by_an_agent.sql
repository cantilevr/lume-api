alter table platform.command add column connection_id uuid;

alter table platform.command drop constraint command_actor_kind_check;

alter table platform.command add constraint command_actor_kind_check
    check (actor_kind in ('anonymous', 'person', 'agent', 'admin', 'system'));
