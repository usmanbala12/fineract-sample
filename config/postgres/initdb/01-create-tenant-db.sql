-- Runs once, on first boot, against the POSTGRES_DB (fineract_tenants).
--
-- Fineract needs TWO databases up front:
--   fineract_tenants  - the tenant registry (created by POSTGRES_DB)
--   fineract_default  - the default tenant's business data (created here)
--
-- MariaDB let Fineract create the tenant DB on demand; PostgreSQL does not,
-- so it must exist before Liquibase runs or first boot fails.
-- Owned by POSTGRES_USER, so no extra GRANTs are needed.
CREATE DATABASE fineract_default;
