alter table account.account
    add column languages text[] not null default '{pt}'
        constraint account_languages_check check (
            array_ndims(languages) = 1
            and array_lower(languages, 1) = 1
            and cardinality(languages) between 1 and 2
            and languages <@ array['pt', 'en']
            and (cardinality(languages) = 1 or languages[1] <> languages[2])
        );
