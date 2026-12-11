--liquibase formatted sql

--changeset boilerplate:004-seed-roles
INSERT INTO role (name)
VALUES ('ADMIN'), ('MEMBER')
ON CONFLICT (name) DO NOTHING;
