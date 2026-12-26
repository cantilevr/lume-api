create collation account.primary (provider = icu, locale = 'und-u-ks-level1', deterministic = false);

drop index account.account_by_name;
create index account_by_name on account.account (name collate account.primary, id);

drop collation account.pt_primary;
