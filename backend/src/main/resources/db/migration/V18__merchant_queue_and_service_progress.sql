ALTER TABLE campus_profile ADD COLUMN service_type varchar(30) NOT NULL DEFAULT '';
ALTER TABLE shop ADD COLUMN queue_enabled boolean NOT NULL DEFAULT false;
ALTER TABLE shop ADD COLUMN queue_mode varchar(12) NOT NULL DEFAULT 'EMPLOYEE' CHECK(queue_mode IN ('EMPLOYEE','SHOP'));
ALTER TABLE booking ADD COLUMN service_state varchar(12) NOT NULL DEFAULT 'LEGACY' CHECK(service_state IN ('LEGACY','WAITING','CALLED','IN_SERVICE','COMPLETED','NO_SHOW'));
ALTER TABLE booking ALTER COLUMN service_state SET DEFAULT 'WAITING';
ALTER TABLE booking ADD COLUMN source varchar(12) NOT NULL DEFAULT 'APPOINTMENT' CHECK(source IN ('APPOINTMENT','QUEUE'));
ALTER TABLE booking ADD COLUMN actual_started_at timestamptz;
ALTER TABLE booking ADD COLUMN actual_ended_at timestamptz;
ALTER TABLE booking ADD COLUMN expected_end_at timestamptz;
ALTER TABLE booking ADD COLUMN execution_version integer NOT NULL DEFAULT 1;
ALTER TABLE booking DROP CONSTRAINT booking_no_overlap;
ALTER TABLE booking ADD CONSTRAINT booking_no_overlap EXCLUDE USING gist (
 employee_id WITH =, tstzrange(starts_at,ends_at,'[)') WITH &&
) WHERE (status='CONFIRMED' AND service_state NOT IN ('COMPLETED','NO_SHOW'));
CREATE UNIQUE INDEX employee_one_running_service ON booking(employee_id) WHERE(status='CONFIRMED' AND service_state='IN_SERVICE');
CREATE TABLE queue_ticket (
 id uuid PRIMARY KEY,
 shop_id bigint NOT NULL REFERENCES shop(id),
 reader_id bigint REFERENCES reader_account(id),
 service_id bigint NOT NULL,
 service_name varchar(80) NOT NULL,
 duration_minutes integer NOT NULL CHECK(duration_minutes BETWEEN 1 AND 480),
 employee_id bigint,
 customer_name varchar(60) NOT NULL,
 contact varchar(80) NOT NULL,
 queued_on date NOT NULL,
 number integer NOT NULL,
 state varchar(12) NOT NULL DEFAULT 'WAITING' CHECK(state IN ('WAITING','CALLED','IN_SERVICE','COMPLETED','CANCELLED','NO_SHOW','EXPIRED')),
 booking_id uuid UNIQUE REFERENCES booking(id),
 called_until timestamptz,
 view_token varchar(64) NOT NULL UNIQUE,
 request_key uuid NOT NULL,
 request_signature varchar(1000) NOT NULL,
 created_at timestamptz NOT NULL,
 FOREIGN KEY(shop_id,service_id) REFERENCES service(shop_id,id),
 FOREIGN KEY(shop_id,employee_id) REFERENCES employee(shop_id,id),
 UNIQUE(shop_id,queued_on,number),UNIQUE(shop_id,request_key)
);
CREATE UNIQUE INDEX reader_one_queue_per_shop ON queue_ticket(shop_id,reader_id) WHERE(reader_id IS NOT NULL AND state IN ('WAITING','CALLED','IN_SERVICE'));
CREATE INDEX queue_shop_day ON queue_ticket(shop_id,queued_on,number);
CREATE TABLE merchant_service_action (
 shop_id bigint NOT NULL REFERENCES shop(id),request_key uuid NOT NULL,booking_id uuid NOT NULL REFERENCES booking(id),
 signature varchar(300) NOT NULL,actor varchar(80) NOT NULL,created_at timestamptz NOT NULL,
 PRIMARY KEY(shop_id,request_key)
);
CREATE TABLE merchant_service_notice (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 reader_id bigint NOT NULL REFERENCES reader_account(id),booking_id uuid NOT NULL REFERENCES booking(id),
 event_key uuid NOT NULL,body varchar(500) NOT NULL,seen boolean NOT NULL DEFAULT false,created_at timestamptz NOT NULL,
 UNIQUE(reader_id,booking_id,event_key)
);
