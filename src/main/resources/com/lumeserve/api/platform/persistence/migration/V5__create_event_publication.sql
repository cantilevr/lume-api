create table platform.event_publication (
    id uuid primary key,
    listener_id text not null,
    event_type text not null,
    serialized_event text not null,
    publication_date timestamptz not null,
    completion_date timestamptz,
    status text,
    completion_attempts int,
    last_resubmission_date timestamptz
);

create index event_publication_serialized_event_hash on platform.event_publication using hash (serialized_event);
create index event_publication_completion_date on platform.event_publication (completion_date);
create index event_publication_listener_event
    on platform.event_publication (listener_id, ((serialized_event::jsonb #>> '{header,eventId}')));
