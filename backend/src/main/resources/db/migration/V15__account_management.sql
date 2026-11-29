ALTER TABLE account ADD COLUMN enabled boolean NOT NULL DEFAULT true,
    ADD COLUMN auth_version bigint NOT NULL DEFAULT 0;
ALTER TABLE reader_account ADD COLUMN enabled boolean NOT NULL DEFAULT true,
    ADD COLUMN auth_version bigint NOT NULL DEFAULT 0;
ALTER TABLE platform_admin ADD COLUMN enabled boolean NOT NULL DEFAULT true,
    ADD COLUMN auth_version bigint NOT NULL DEFAULT 0;

CREATE TABLE account_management_event (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor varchar(80) NOT NULL,
    target_role varchar(10) NOT NULL,
    target_username varchar(80) NOT NULL,
    action varchar(24) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
