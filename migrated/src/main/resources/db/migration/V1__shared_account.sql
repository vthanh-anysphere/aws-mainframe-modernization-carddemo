-- Foundation scope `shared`: account master (VSAM KSDS AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS, layout CVACT01Y, 300-byte records).
-- Mapping decisions: modernization/data/shared/DATA_MAPPING.md
CREATE TABLE account (
    acct_id                 BIGINT        NOT NULL CHECK (acct_id BETWEEN 0 AND 99999999999),
    acct_active_status      CHAR(1)       NOT NULL,
    acct_curr_bal           NUMERIC(12,2) NOT NULL,
    acct_credit_limit       NUMERIC(12,2) NOT NULL,
    acct_cash_credit_limit  NUMERIC(12,2) NOT NULL,
    acct_open_date          VARCHAR(10)   NOT NULL,
    acct_expiration_date    VARCHAR(10)   NOT NULL,
    acct_reissue_date       VARCHAR(10)   NOT NULL,
    acct_curr_cyc_credit    NUMERIC(12,2) NOT NULL,
    acct_curr_cyc_debit     NUMERIC(12,2) NOT NULL,
    acct_addr_zip           VARCHAR(10)   NOT NULL,
    acct_group_id           VARCHAR(10)   NOT NULL,
    CONSTRAINT pk_account PRIMARY KEY (acct_id)
);
