--liquibase formatted sql

--changeset boilerplate:004-seed-roles
INSERT INTO role (name)
VALUES ('ADMIN'), ('MEMBER')
ON CONFLICT (name) DO NOTHING;

--changeset boilerplate:004-seed-payment-methods
INSERT INTO payment_methods (name)
VALUES ('CASH'), ('MOMO')
ON CONFLICT (name) DO NOTHING;
