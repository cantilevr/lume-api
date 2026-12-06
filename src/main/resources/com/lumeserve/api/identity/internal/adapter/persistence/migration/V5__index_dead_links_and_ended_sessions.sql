create index magic_link_dead on identity.magic_link (least(used_at, cancelled_at, expires_at));

create index magic_link_never_issued on identity.magic_link (created_at) where issued_at is null;

create index session_ended on identity.session (ended_at) where ended_at is not null;

create index session_last_used on identity.session (last_used_at);
