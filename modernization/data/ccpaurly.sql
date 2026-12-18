-- DRAFT generated from CCPAURLY.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE ccpaurly (
    pa_rl_card_num VARCHAR(16) NOT NULL,
    pa_rl_transaction_id VARCHAR(15) NOT NULL,
    pa_rl_auth_id_code CHAR(6) NOT NULL,
    pa_rl_auth_resp_code CHAR(2) NOT NULL,
    pa_rl_auth_resp_reason CHAR(4) NOT NULL,
    pa_rl_approved_amt VARCHAR(14) NOT NULL
);

-- REVIEW REQUIRED:
--   pa_rl_approved_amt: edited PIC in a record layout: confirm it is really persisted
