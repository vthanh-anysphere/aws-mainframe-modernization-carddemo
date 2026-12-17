-- Scope: shared (foundation). Account master, from copybook CVACT01Y (app/cpy/CVACT01Y.cpy:4-18),
-- VSAM KSDS AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS, key ACCT-ID (offset 0, length 11).
-- Boundary decision (scopes/poc/SCOPE.md): the legacy VSAM file stays the system of record;
-- this table is the target shape and the read model used by migrated readers.
CREATE TABLE account (
    acct_id                 BIGINT        NOT NULL,
    acct_active_status      CHAR(1)       NOT NULL,
    acct_curr_bal           NUMERIC(12,2) NOT NULL,
    acct_credit_limit       NUMERIC(12,2) NOT NULL,
    acct_cash_credit_limit  NUMERIC(12,2) NOT NULL,
    acct_open_date          CHAR(10)      NOT NULL,
    acct_expiration_date    CHAR(10)      NOT NULL,
    acct_reissue_date       CHAR(10)      NOT NULL,
    acct_curr_cyc_credit    NUMERIC(12,2) NOT NULL,
    acct_curr_cyc_debit     NUMERIC(12,2) NOT NULL,
    acct_addr_zip           CHAR(10)      NOT NULL,
    acct_group_id           CHAR(10)      NOT NULL,
    CONSTRAINT account_pk PRIMARY KEY (acct_id),
    CONSTRAINT account_id_range CHECK (acct_id BETWEEN 0 AND 99999999999)
);

COMMENT ON TABLE account IS 'CVACT01Y ACCOUNT-RECORD (300 bytes; 178-byte FILLER not carried)';
COMMENT ON COLUMN account.acct_expiration_date IS 'Legacy name ACCT-EXPIRAION-DATE (sic)';
COMMENT ON COLUMN account.acct_open_date IS 'PIC X(10) kept as text (YYYY-MM-DD in the seed data); not converted to DATE until the business approves';
