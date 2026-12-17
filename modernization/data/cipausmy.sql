-- DRAFT generated from CIPAUSMY.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cipausmy (
    pa_acct_id BIGINT NOT NULL,
    pa_cust_id INTEGER NOT NULL,
    pa_auth_status CHAR(1) NOT NULL,
    pa_account_status CHAR(2) NOT NULL,
    pa_credit_limit NUMERIC(11,2) NOT NULL,
    pa_cash_limit NUMERIC(11,2) NOT NULL,
    pa_credit_balance NUMERIC(11,2) NOT NULL,
    pa_cash_balance NUMERIC(11,2) NOT NULL,
    pa_approved_auth_cnt SMALLINT NOT NULL,
    pa_declined_auth_cnt SMALLINT NOT NULL,
    pa_approved_auth_amt NUMERIC(11,2) NOT NULL,
    pa_declined_auth_amt NUMERIC(11,2) NOT NULL
);

-- REVIEW REQUIRED:
--   pa_cust_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   pa_account_status: inside OCCURS group PA-ACCOUNT-STATUS: normally a child table, not repeated columns
