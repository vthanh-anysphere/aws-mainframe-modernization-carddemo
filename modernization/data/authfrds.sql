-- DRAFT generated from the Db2 DDL of CARDDEMO.AUTHFRDS (app/app-authorization-ims-db2-mq/ddl/AUTHFRDS.ddl:1) by tools/map_copybooks.py
-- Review with the data-mapping skill before use.
CREATE TABLE authfrds (
    card_num CHAR(16) NOT NULL,
    auth_ts TIMESTAMP(6) NOT NULL,
    auth_type CHAR(4),
    card_expiry_date CHAR(4),
    message_type CHAR(6),
    message_source CHAR(6),
    auth_id_code CHAR(6),
    auth_resp_code CHAR(2),
    auth_resp_reason CHAR(4),
    processing_code CHAR(6),
    transaction_amt NUMERIC(12,2),
    approved_amt NUMERIC(12,2),
    merchant_catagory_code CHAR(4),
    acqr_country_code CHAR(3),
    pos_entry_mode SMALLINT,
    merchant_id CHAR(15),
    merchant_name VARCHAR(22),
    merchant_city CHAR(13),
    merchant_state CHAR(02),
    merchant_zip CHAR(09),
    transaction_id CHAR(15),
    match_status CHAR(1),
    auth_fraud CHAR(1),
    fraud_rpt_date DATE,
    acct_id NUMERIC(11,0),
    cust_id NUMERIC(9,0),
    PRIMARY KEY (card_num, auth_ts)
);

-- REVIEW REQUIRED:
--   (table): app/app-authorization-ims-db2-mq/dcl/AUTHFRDS.dcl:24 declares different columns or types; check which matches the Db2 catalog
