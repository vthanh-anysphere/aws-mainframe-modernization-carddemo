-- Account master (VSAM KSDS AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS, layout CVACT01Y, 300-byte records).
-- Owned by the foundation scope `shared`; the poc scope (COACCT01) only reads it.
CREATE TABLE account (
    acct_id                 BIGINT        NOT NULL CHECK (acct_id >= 0 AND acct_id <= 99999999999),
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
    CONSTRAINT account_pk PRIMARY KEY (acct_id)
);
