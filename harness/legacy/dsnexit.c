/* DSN commits a batch program's unit of work when the program ends normally (STOP RUN or GOBACK).
   GnuCOBOL ends the process inside STOP RUN, so the commit has to run as an exit handler. */
#include <stdlib.h>

extern int OCESQLExec(void *sqlca, char *query);

static char exit_sqlca[512];

static void commit_unit_of_work(void)
{
    OCESQLExec(exit_sqlca, "COMMIT");
}

int dsn_commit_at_exit(void)
{
    return atexit(commit_unit_of_work);
}
