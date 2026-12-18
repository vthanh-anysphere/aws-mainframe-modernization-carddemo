      * Harness stand-in for the MNTTRDB2 step
      *   DSN SYSTEM(DAZ1) / RUN PROGRAM(COBTUPDT) PLAN(CARDDEMO)
      * (app/app-transaction-type-db2/jcl/MNTTRDB2.jcl:28-30).
      * Connects to the case database, registers DSNCOMIT as an exit
      * procedure so that normal end of the run unit commits the unit
      * of work (harness assumption OQ-5-1 in HARNESS.md), then CALLs
      * the unmodified COBTUPDT, which ends the run with STOP RUN.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. DSNRUN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       EXEC SQL BEGIN DECLARE SECTION END-EXEC.
       01 DBNAME            PIC X(64) VALUE SPACES.
       01 DBUSER            PIC X(32) VALUE SPACES.
       01 DBPASS            PIC X(32) VALUE SPACES.
       EXEC SQL END DECLARE SECTION END-EXEC.
       EXEC SQL INCLUDE SQLCA END-EXEC.
       01 EXIT-PROC         USAGE PROCEDURE-POINTER.
       01 INSTALL-FLAG      PIC X COMP-X VALUE 0.
       PROCEDURE DIVISION.
           ACCEPT DBNAME FROM ENVIRONMENT 'DSNRUN_DB'
           ACCEPT DBUSER FROM ENVIRONMENT 'DSNRUN_USER'
           EXEC SQL CONNECT :DBUSER IDENTIFIED BY :DBPASS
                USING :DBNAME END-EXEC
           IF SQLCODE NOT = 0
              DISPLAY 'DSNRUN: CONNECT FAILED ' SQLCODE UPON SYSERR
              MOVE 12 TO RETURN-CODE
              STOP RUN
           END-IF
           SET EXIT-PROC TO ENTRY 'DSNCOMIT'
           CALL 'CBL_EXIT_PROC' USING INSTALL-FLAG EXIT-PROC
           CALL 'COBTUPDT'
           STOP RUN.
       END PROGRAM DSNRUN.
