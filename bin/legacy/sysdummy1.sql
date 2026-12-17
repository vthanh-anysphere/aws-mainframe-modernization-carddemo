-- Db2 catalog stand-in so the legacy seed files (app/app-transaction-type-db2/ctl/*.ctl) run unmodified.
CREATE SCHEMA IF NOT EXISTS sysibm;
CREATE TABLE IF NOT EXISTS sysibm.sysdummy1 (ibmreqd CHAR(1));
INSERT INTO sysibm.sysdummy1 SELECT 'Y' WHERE NOT EXISTS (SELECT 1 FROM sysibm.sysdummy1);
