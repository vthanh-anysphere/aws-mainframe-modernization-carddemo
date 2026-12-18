package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.shared.domain.TransactionType;
import java.util.List;
import java.util.Optional;

/**
 * One OPEN / FETCH ... / CLOSE of a cursor, as the SQLCODEs the program sees: the OPEN outcome, the rows fetched
 * with SQLCODE 0 in fetch order (at most the limit asked for), the outcome of the fetch that ended the read (+100,
 * an error, or success when the limit was reached first) and the CLOSE outcome. When the OPEN fails, no row is
 * fetched and {@code end} repeats the OPEN outcome.
 */
public record CursorPage(SqlOutcome open, List<TransactionType> rows, SqlOutcome end, SqlOutcome close) {

    public CursorPage {
        rows = List.copyOf(rows);
    }

    /** The n-th FETCH (1-based): a row, or the outcome that ended the read for every fetch after the last row. */
    public Optional<TransactionType> fetch(int n) {
        return n <= rows.size() ? Optional.of(rows.get(n - 1)) : Optional.empty();
    }
}
