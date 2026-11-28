create role lume_owner login password 'lume_owner';
create role lume_app login password 'lume_app';
grant create on database lume to lume_owner;
