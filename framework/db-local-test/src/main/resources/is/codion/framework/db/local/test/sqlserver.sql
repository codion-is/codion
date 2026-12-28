create table type_value (
	id integer identity primary key,
	long_value bigint,
	integer_value integer,
	short_value smallint,
	double_value float,
	decimal_value decimal(20, 4),
	string_value nvarchar(50),
	character_value nchar(1),
	enum_value nvarchar(10),
	boolean_value bit,
	date_value date,
	time_value time(6),
	date_time_value datetime2(6),
	offset_date_time_value datetimeoffset(6),
	instant_value datetimeoffset(6),
	bytes_value varbinary(max),
	text_value nvarchar(max)
);
create table big_integer_value (
	id integer identity primary key,
	big_integer_value decimal(30, 0)
);
create table uuid_value (
	id integer identity primary key,
	uuid_value uniqueidentifier
);
create table identity_key (
	id integer identity primary key,
	name nvarchar(50)
);
create sequence sequence_key_seq as bigint start with 1;
create table sequence_key (
	id bigint primary key,
	name nvarchar(50)
);
create table automatic_key (
	id bigint identity primary key,
	name nvarchar(50)
);
create sequence default_key_seq as bigint start with 1;
create table default_key (
	id bigint default (next value for default_key_seq) primary key,
	name nvarchar(50)
);
create table default_value (
	id integer identity primary key,
	name nvarchar(50),
	status nvarchar(10) default 'NEW',
	created datetime2 default current_timestamp not null
);
create table generated_key (
	id integer identity primary key
);
create table composite_key (
	first_id integer not null,
	second_id nvarchar(10) not null,
	name nvarchar(50),
	primary key (first_id, second_id)
);
create table "Quoted Key" (
	"Id" integer identity primary key,
	"order" nvarchar(50)
);
create table MixedCase (
	id integer not null primary key
);
create table wild_card (
	id integer not null primary key
);
create table wildxcard (
	other_id integer not null primary key
);
create table parent (
	id integer primary key,
	name nvarchar(10) not null,
	code nvarchar(10) not null,
	amount integer,
	percentage decimal(5, 2),
	constraint parent_uk unique (code),
	constraint parent_ck check (amount > 0)
);
create table double_child (
	id integer primary key,
	one_first_id integer,
	one_second_id nvarchar(10),
	another_first_id integer,
	another_second_id nvarchar(10),
	constraint double_child_one_fk foreign key (one_first_id, one_second_id) references composite_key (first_id, second_id),
	constraint double_child_another_fk foreign key (another_first_id, another_second_id) references composite_key (first_id, second_id)
);
create table composite_child (
	id integer primary key,
	first_id integer,
	second_id nvarchar(10),
	constraint composite_child_fk foreign key (first_id, second_id) references composite_key (first_id, second_id)
);
create table child (
	id integer identity primary key,
	parent_id integer not null,
	constraint child_fk foreign key (parent_id) references parent (id)
);
create login reader with password = 'Codion_12345', check_policy = off;
create user reader for login reader;
grant select on parent to reader;
create login locked with password = 'Codion_12345', check_policy = off;
alter login locked disable;
create login expired with password = 'Codion_12345' must_change, check_expiration = on;
