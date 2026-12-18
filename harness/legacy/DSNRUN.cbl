      *> Stand-in for TSO "DSN SYSTEM(...) RUN PROGRAM(COBTUPDT)": opens the database thread the
      *> program expects (COBTUPDT issues no CONNECT) and commits at normal end like DSN does.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. DSNRUN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       EXEC SQL BEGIN DECLARE SECTION END-EXEC.
       01 DB-NAME                  PIC X(64) VALUE SPACES.
       01 DB-USER                  PIC X(64) VALUE SPACES.
       01 DB-PASS                  PIC X(64) VALUE SPACES.
       EXEC SQL END DECLARE SECTION END-EXEC.
       01 RUN-PROGRAM              PIC X(8)  VALUE SPACES.
       EXEC SQL INCLUDE SQLCA END-EXEC.
       PROCEDURE DIVISION.
           ACCEPT DB-NAME FROM ENVIRONMENT 'DSN_DBNAME'
           ACCEPT DB-USER FROM ENVIRONMENT 'DSN_USER'
           ACCEPT RUN-PROGRAM FROM ENVIRONMENT 'DSN_PROGRAM'
           EXEC SQL
               CONNECT :DB-USER IDENTIFIED BY :DB-PASS USING :DB-NAME
           END-EXEC
           IF SQLCODE NOT = 0
               DISPLAY 'DSNRUN: CONNECT FAILED, SQLCODE ' SQLCODE
                   UPON SYSERR
               MOVE 12 TO RETURN-CODE
               STOP RUN
           END-IF
           CALL 'dsn_commit_at_exit'
           CALL RUN-PROGRAM
           STOP RUN.
