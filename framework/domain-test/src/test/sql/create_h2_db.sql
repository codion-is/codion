create schema domain_test;

create table domain_test.reading (
  id integer not null,
  taken timestamp with time zone,
  constraint reading_pk primary key (id)
);

create table domain_test.local_reading (
  id integer not null,
  taken timestamp,
  constraint local_reading_pk primary key (id)
);

create user scott password 'tiger';
alter user scott admin true;
