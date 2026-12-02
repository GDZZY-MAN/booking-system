ALTER TABLE study_group ADD COLUMN kind varchar(10) NOT NULL DEFAULT 'FRIENDS' CHECK(kind IN ('PARTNER','FRIENDS'));
UPDATE study_group g SET kind='PARTNER' FROM reader_chat c WHERE g.source_chat=c.id AND c.context='STUDY';
CREATE TABLE study_recruitment (
 group_id uuid PRIMARY KEY REFERENCES study_group(id),
 description varchar(500) NOT NULL,
 starts_at timestamptz NOT NULL,
 ends_at timestamptz NOT NULL CHECK(ends_at>starts_at),
 capacity integer NOT NULL CHECK(capacity BETWEEN 2 AND 6),
 state varchar(8) NOT NULL DEFAULT 'OPEN' CHECK(state IN ('OPEN','PAUSED')),
 version integer NOT NULL DEFAULT 1,
 published_at timestamptz NOT NULL,
 request_payload text NOT NULL
);
ALTER TABLE study_group_member ADD COLUMN applied_recruit_version integer;
CREATE INDEX study_recruitment_published ON study_recruitment(published_at DESC);
