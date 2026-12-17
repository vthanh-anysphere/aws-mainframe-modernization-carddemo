-- DRAFT generated from PADFLPCB.CPY by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE padflpcb (
    padfl_dbdname CHAR(8) NOT NULL,
    padfl_seg_level CHAR(2) NOT NULL,
    padfl_pcb_status CHAR(2) NOT NULL,
    padfl_pcb_procopt CHAR(4) NOT NULL,
    padfl_seg_name CHAR(8) NOT NULL,
    padfl_keyfb_name INTEGER NOT NULL,
    padfl_num_sensegs INTEGER NOT NULL,
    padfl_keyfb VARCHAR(255) NOT NULL
);
