create schema domain_test;

create table domain_test.reading (
  id integer not null,
  taken timestamp with time zone,
  constraint reading_pk primary key (id)
);

create user scott password 'tiger';
alter user scott admin true;
