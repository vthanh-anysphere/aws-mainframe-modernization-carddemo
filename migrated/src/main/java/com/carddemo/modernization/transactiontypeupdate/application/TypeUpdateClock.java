package com.carddemo.modernization.transactiontypeupdate.application;

import java.time.LocalDateTime;

/** FUNCTION CURRENT-DATE (COTRTUPC.cbl:1113, 1120), supplied by the adapter so runs are reproducible. */
public interface TypeUpdateClock {

    LocalDateTime now();
}
