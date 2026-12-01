CREATE TABLE study_profile (
 reader_id bigint PRIMARY KEY REFERENCES reader_account(id),
 public_id uuid NOT NULL UNIQUE,
 goals varchar(500) NOT NULL DEFAULT '',
 venue_slugs varchar(1000) NOT NULL DEFAULT '',
 discoverable boolean NOT NULL DEFAULT false,
 week_start date,
 day_start integer NOT NULL DEFAULT 480 CHECK(day_start BETWEEN 0 AND 1439),
 day_end integer NOT NULL DEFAULT 1320 CHECK(day_end BETWEEN 1 AND 1440 AND day_end > day_start)
);
CREATE TABLE study_busy (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 reader_id bigint NOT NULL REFERENCES study_profile(reader_id),
 weekday integer NOT NULL CHECK(weekday BETWEEN 1 AND 7),
 start_minute integer NOT NULL CHECK(start_minute BETWEEN 0 AND 1439),
 end_minute integer NOT NULL CHECK(end_minute > start_minute AND end_minute <= 1440),
 kind varchar(10) NOT NULL CHECK(kind IN ('COURSE','PERSONAL')),
 label varchar(80) NOT NULL DEFAULT ''
);
CREATE INDEX study_busy_reader ON study_busy(reader_id);
ALTER TABLE reader_chat ADD COLUMN context varchar(10) NOT NULL DEFAULT 'VENUE';
ALTER TABLE reader_chat ALTER COLUMN sender_reservation DROP NOT NULL;
ALTER TABLE reader_chat ALTER COLUMN recipient_reservation DROP NOT NULL;
ALTER TABLE reader_chat ALTER COLUMN expires_at DROP NOT NULL;
ALTER TABLE reader_chat ADD CONSTRAINT chat_context CHECK (
 (context = 'VENUE' AND sender_reservation IS NOT NULL AND recipient_reservation IS NOT NULL)
 OR (context = 'STUDY' AND sender_reservation IS NULL AND recipient_reservation IS NULL));
CREATE UNIQUE INDEX study_chat_pair ON reader_chat(least(sender_id,recipient_id), greatest(sender_id,recipient_id)) WHERE context = 'STUDY';
CREATE TABLE study_group (
 id uuid PRIMARY KEY,
 owner_id bigint NOT NULL REFERENCES reader_account(id),
 title varchar(80) NOT NULL,
 join_token uuid NOT NULL UNIQUE,
 state varchar(12) NOT NULL DEFAULT 'DRAFT' CHECK(state IN ('DRAFT','CONFIRMING','BOOKED','CLOSED')),
 version integer NOT NULL DEFAULT 1,
 expires_at timestamptz,
 notice varchar(200) NOT NULL DEFAULT '',
 created_at timestamptz NOT NULL
);
ALTER TABLE study_group ADD COLUMN request_key uuid NOT NULL DEFAULT gen_random_uuid();
ALTER TABLE study_group ADD COLUMN source_chat uuid REFERENCES reader_chat(id);
CREATE UNIQUE INDEX study_group_request ON study_group(owner_id,request_key);
CREATE TABLE study_group_member (
 group_id uuid NOT NULL REFERENCES study_group(id),
 reader_id bigint NOT NULL REFERENCES reader_account(id),
 state varchar(10) NOT NULL CHECK(state IN ('PENDING','JOINED')),
 requested boolean NOT NULL DEFAULT true,
 confirmed_version integer,
 PRIMARY KEY(group_id,reader_id)
);
CREATE TABLE study_group_seat (
 group_id uuid NOT NULL REFERENCES study_group(id),
 reader_id bigint NOT NULL REFERENCES reader_account(id),
 shop_id bigint NOT NULL REFERENCES library(shop_id),
 seat_id bigint NOT NULL REFERENCES library_seat(id),
 starts_at timestamptz NOT NULL,
 ends_at timestamptz NOT NULL CHECK(ends_at > starts_at),
 PRIMARY KEY(group_id,reader_id),
 UNIQUE(group_id,seat_id)
);
ALTER TABLE seat_reservation ADD COLUMN group_id uuid REFERENCES study_group(id);
CREATE TABLE study_notification (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 reader_id bigint NOT NULL REFERENCES reader_account(id),
 group_id uuid NOT NULL REFERENCES study_group(id),
 body varchar(200) NOT NULL,
 seen boolean NOT NULL DEFAULT false,
 created_at timestamptz NOT NULL
);
CREATE INDEX study_notification_reader ON study_notification(reader_id,created_at);
