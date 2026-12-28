create table type_value (
	id integer auto_increment primary key,
	long_value bigint,
	integer_value integer,
	short_value smallint,
	double_value double,
	decimal_value decimal(20, 4),
	string_value varchar(50),
	character_value char(1),
	enum_value varchar(10),
	boolean_value boolean,
	date_value date,
	time_value time(6),
	date_time_value datetime(6),
	offset_date_time_value timestamp(6) null,
	instant_value timestamp(6) null,
	bytes_value longblob,
	text_value longtext
);
create table big_integer_value (
	id integer auto_increment primary key,
	big_integer_value decimal(30, 0)
);
create table uuid_value (
	id integer auto_increment primary key,
	uuid_value uuid
);
create table identity_key (
	id integer auto_increment primary key,
	name varchar(50)
);
create sequence sequence_key_seq;
create table sequence_key (
	id bigint primary key,
	name varchar(50)
);
create table automatic_key (
	id bigint auto_increment primary key,
	name varchar(50)
);
create sequence default_key_seq;
create table default_key (
	id bigint default next value for default_key_seq primary key,
	name varchar(50)
);
create table default_value (
	id integer auto_increment primary key,
	name varchar(50),
	status varchar(10) default 'NEW',
	created datetime default current_timestamp not null
);
create table generated_key (
	id integer auto_increment primary key
);
create table composite_key (
	first_id integer not null,
	second_id varchar(10) not null,
	name varchar(50),
	primary key (first_id, second_id)
);
create table `Quoted Key` (
	`Id` integer auto_increment primary key,
	`order` varchar(50)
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
	name varchar(10) not null,
	code varchar(10) not null,
	amount integer,
	percentage decimal(5, 2),
	constraint parent_uk unique (code),
	constraint parent_ck check (amount > 0)
);
create table double_child (
	id integer primary key,
	one_first_id integer,
	one_second_id varchar(10),
	another_first_id integer,
	another_second_id varchar(10),
	constraint double_child_one_fk foreign key (one_first_id, one_second_id) references composite_key (first_id, second_id),
	constraint double_child_another_fk foreign key (another_first_id, another_second_id) references composite_key (first_id, second_id)
);
create table composite_child (
	id integer primary key,
	first_id integer,
	second_id varchar(10),
	constraint composite_child_fk foreign key (first_id, second_id) references composite_key (first_id, second_id)
);
create table child (
	id integer auto_increment primary key,
	parent_id integer not null,
	constraint child_fk foreign key (parent_id) references parent (id)
);
create user reader identified by 'Codion_12345';
grant select on test.parent to reader;
create user locked identified by 'Codion_12345' account lock;
grant select on test.parent to locked;
create user expired identified by 'Codion_12345' password expire;
grant select on test.parent to expired;
