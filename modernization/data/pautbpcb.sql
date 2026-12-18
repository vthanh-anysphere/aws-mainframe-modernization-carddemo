-- DRAFT generated from PAUTBPCB.CPY by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE pautbpcb (
    paut_dbdname CHAR(8) NOT NULL,
    paut_seg_level CHAR(2) NOT NULL,
    paut_pcb_status CHAR(2) NOT NULL,
    paut_pcb_procopt CHAR(4) NOT NULL,
    paut_seg_name CHAR(8) NOT NULL,
    paut_keyfb_name INTEGER NOT NULL,
    paut_num_sensegs INTEGER NOT NULL,
    paut_keyfb VARCHAR(255) NOT NULL
);
