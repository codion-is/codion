create table type_value (
	id integer primary key autoincrement,
	long_value bigint,
	integer_value integer,
	short_value smallint,
	double_value double precision,
	decimal_value decimal(20, 4),
	string_value varchar(50),
	character_value char(1),
	enum_value varchar(10),
	boolean_value boolean,
	date_value date,
	time_value time,
	date_time_value timestamp,
	offset_date_time_value timestamp with time zone,
	instant_value timestamp with time zone,
	bytes_value blob,
	text_value text
);
create table big_integer_value (
	id integer primary key autoincrement,
	big_integer_value decimal(30, 0)
);
create table uuid_value (
	id integer primary key autoincrement,
	uuid_value uuid
);
create table identity_key (
	id integer primary key autoincrement,
	name varchar(50)
);
create table sequence_key (
	id bigint primary key,
	name varchar(50)
);
create table automatic_key (
	id integer primary key autoincrement,
	name varchar(50)
);
create table default_key (
	id bigint default (abs(random())) primary key,
	name varchar(50)
);
create table default_value (
	id integer primary key autoincrement,
	name varchar(50),
	status varchar(10) default 'NEW',
	created timestamp default current_timestamp not null
);
create table generated_key (
	id integer primary key autoincrement
);
create table composite_key (
	first_id integer not null,
	second_id varchar(10) not null,
	name varchar(50),
	primary key (first_id, second_id)
);
create table "Quoted Key" (
	"Id" integer primary key autoincrement,
	"order" varchar(50)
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
	id integer primary key autoincrement,
	parent_id integer not null,
	constraint child_fk foreign key (parent_id) references parent (id)
);
