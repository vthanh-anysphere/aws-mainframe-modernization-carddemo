-- Scope shared. ACCTDATA VSAM KSDS (app/cpy/CVACT01Y.cpy, RECLN 300), key ACCT-ID.
-- Boundary decision (modernization/scopes/poc): the legacy file stays the system of
-- record; this table is loaded from a reconciled unload and is read-only to the POC.
CREATE TABLE account (
    acct_id                BIGINT        NOT NULL,
    acct_active_status     CHAR(1)       NOT NULL,
    acct_curr_bal          NUMERIC(12,2) NOT NULL,
    acct_credit_limit      NUMERIC(12,2) NOT NULL,
    acct_cash_credit_limit NUMERIC(12,2) NOT NULL,
    acct_open_date         CHAR(10)      NOT NULL,
    acct_expiraion_date    CHAR(10)      NOT NULL,
    acct_reissue_date      CHAR(10)      NOT NULL,
    acct_curr_cyc_credit   NUMERIC(12,2) NOT NULL,
    acct_curr_cyc_debit    NUMERIC(12,2) NOT NULL,
    acct_addr_zip          CHAR(10)      NOT NULL,
    acct_group_id          CHAR(10)      NOT NULL,
    CONSTRAINT account_pk PRIMARY KEY (acct_id),
    CONSTRAINT account_acct_id_range CHECK (acct_id BETWEEN 0 AND 99999999999)
);
