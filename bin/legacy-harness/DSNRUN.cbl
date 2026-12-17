      *> Stand-in for the TSO "DSN RUN PROGRAM(COBTUPDT)" step of job
      *> MNTTRDB2: connect to the database, run the program unchanged,
      *> and commit at normal end of the run unit (Db2 does this when
      *> the DSN RUN step ends normally). Harness code, not legacy code.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. DSNRUN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       EXEC SQL BEGIN DECLARE SECTION END-EXEC.
       01 DB-NAME                 PIC X(64) VALUE SPACES.
       01 DB-USER                 PIC X(32) VALUE SPACES.
       01 DB-PASS                 PIC X(32) VALUE SPACES.
       EXEC SQL END DECLARE SECTION END-EXEC.
       EXEC SQL INCLUDE SQLCA END-EXEC.
       01 EXIT-PROC-PTR           USAGE PROCEDURE-POINTER.
       01 EXIT-INSTALL            PIC X COMP-X VALUE 0.
       01 RUN-PROGRAM             PIC X(8) VALUE SPACES.
       PROCEDURE DIVISION.
       MAIN-PARA.
           ACCEPT DB-NAME FROM ENVIRONMENT 'DSNRUN_DB'
           ACCEPT DB-USER FROM ENVIRONMENT 'DSNRUN_USER'
           ACCEPT DB-PASS FROM ENVIRONMENT 'DSNRUN_PASS'
           ACCEPT RUN-PROGRAM FROM ENVIRONMENT 'DSNRUN_PROGRAM'
           EXEC SQL
               CONNECT :DB-USER IDENTIFIED BY :DB-PASS USING :DB-NAME
           END-EXEC
           IF SQLCODE NOT = 0
               DISPLAY 'DSNRUN: CONNECT FAILED SQLCODE ' SQLCODE
                   UPON SYSERR
               MOVE 12 TO RETURN-CODE
               STOP RUN
           END-IF
           SET EXIT-PROC-PTR TO ENTRY 'DSNCOMMIT'
           CALL 'CBL_EXIT_PROC' USING EXIT-INSTALL EXIT-PROC-PTR
           CALL RUN-PROGRAM
           STOP RUN.

       ENTRY 'DSNCOMMIT'.
           EXEC SQL COMMIT WORK END-EXEC
           GOBACK.
