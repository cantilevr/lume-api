create table identity.person (
    id uuid primary key,
    name text not null check (char_length(name) between 1 and 80),
    email text not null unique,
    language text not null check (language in ('pt', 'en')),
    created_at timestamptz not null,
    version bigint not null
);
