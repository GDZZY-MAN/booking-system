-- Keep each confirmed week's timetable separate; never reuse a previous week's courses.
CREATE TABLE study_week (
 reader_id bigint NOT NULL REFERENCES study_profile(reader_id),
 week_start date NOT NULL,
 day_start integer NOT NULL CHECK(day_start BETWEEN 0 AND 1439),
 day_end integer NOT NULL CHECK(day_end BETWEEN 1 AND 1440 AND day_end > day_start),
 PRIMARY KEY(reader_id,week_start)
);
CREATE TABLE study_week_busy (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 reader_id bigint NOT NULL,
 week_start date NOT NULL,
 weekday integer NOT NULL CHECK(weekday BETWEEN 1 AND 7),
 start_minute integer NOT NULL CHECK(start_minute BETWEEN 0 AND 1439),
 end_minute integer NOT NULL CHECK(end_minute > start_minute AND end_minute <= 1440),
 kind varchar(10) NOT NULL CHECK(kind IN ('COURSE','PERSONAL')),
 label varchar(80) NOT NULL DEFAULT '',
 FOREIGN KEY(reader_id,week_start) REFERENCES study_week(reader_id,week_start)
);
INSERT INTO study_week SELECT reader_id,week_start,day_start,day_end FROM study_profile WHERE week_start IS NOT NULL;
INSERT INTO study_week_busy(reader_id,week_start,weekday,start_minute,end_minute,kind,label)
 SELECT b.reader_id,p.week_start,b.weekday,b.start_minute,b.end_minute,b.kind,b.label
 FROM study_busy b JOIN study_profile p ON p.reader_id=b.reader_id WHERE p.week_start IS NOT NULL;
ALTER TABLE study_group ADD COLUMN activity_goal varchar(100) NOT NULL DEFAULT '一起学习';
ALTER TABLE study_group ADD COLUMN duration_minutes integer NOT NULL DEFAULT 60 CHECK(duration_minutes BETWEEN 15 AND 480);
ALTER TABLE study_group ADD COLUMN schedule_week date;
ALTER TABLE study_group ADD COLUMN activity_state varchar(12) NOT NULL DEFAULT 'DRAFT' CHECK(activity_state IN ('DRAFT','PROPOSED','CONFIRMED','CANCELLED'));
ALTER TABLE study_group ADD COLUMN activity_version integer NOT NULL DEFAULT 1;
ALTER TABLE study_group ADD COLUMN activity_start timestamptz;
ALTER TABLE study_group ADD COLUMN activity_end timestamptz;
ALTER TABLE study_group ADD CONSTRAINT activity_time_pair CHECK(
 (activity_start IS NULL AND activity_end IS NULL AND activity_state IN ('DRAFT','CANCELLED'))
 OR (activity_start IS NOT NULL AND activity_end > activity_start AND activity_state IN ('PROPOSED','CONFIRMED','CANCELLED')));
ALTER TABLE study_group_member ADD COLUMN activity_confirmed_version integer;
CREATE INDEX study_group_activity_time ON study_group(activity_start,activity_end) WHERE activity_state='CONFIRMED';

UPDATE study_group SET schedule_week=date_trunc('week',created_at AT TIME ZONE 'Asia/Shanghai')::date WHERE schedule_week IS NULL;

ALTER TABLE study_group ADD COLUMN request_activity_config varchar(300);
