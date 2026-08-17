-- Moves the citext extension to `public`.
--
-- V3 created it while Flyway's default schema was `platform_data`, so the type landed there and
-- PostgreSQL reports the column type as "platform_data"."citext". Hibernate compares the reported
-- type name against the mapping when the JDBC type codes disagree — and they always disagree for an
-- extension type, which reports as OTHER rather than VARCHAR — so a schema-qualified name means
-- schema validation fails and the application refuses to start.
--
-- In `public`, which is on the connection's search path, the same type is reported as plain `citext`
-- and matches the mapping. citext is relocatable, so this is a metadata change: no table is rewritten
-- and no value is touched.

ALTER EXTENSION citext SET SCHEMA public;
