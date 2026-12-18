-- DRAFT generated from PASFLPCB.CPY by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE pasflpcb (
    pasfl_dbdname CHAR(8) NOT NULL,
    pasfl_seg_level CHAR(2) NOT NULL,
    pasfl_pcb_status CHAR(2) NOT NULL,
    pasfl_pcb_procopt CHAR(4) NOT NULL,
    pasfl_seg_name CHAR(8) NOT NULL,
    pasfl_keyfb_name INTEGER NOT NULL,
    pasfl_num_sensegs INTEGER NOT NULL,
    pasfl_keyfb VARCHAR(100) NOT NULL
);
