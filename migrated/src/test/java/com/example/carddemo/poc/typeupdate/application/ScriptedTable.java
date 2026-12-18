package com.example.carddemo.poc.typeupdate.application;

import com.example.carddemo.poc.typeupdate.adapter.memory.InMemoryTransactionTypeTable;
import com.example.carddemo.poc.typeupdate.domain.SelectResult;
import com.example.carddemo.poc.typeupdate.domain.SqlResult;
import com.example.carddemo.shared.domain.TransactionType;
import java.util.Optional;

/** The seeded in-memory table, with the next outcome of a statement forced to an SQLCODE the export tests. */
final class ScriptedTable implements TransactionTypeTable {

    final InMemoryTransactionTypeTable rows = InMemoryTransactionTypeTable.seeded();
    private Optional<SqlResult> nextSelect = Optional.empty();
    private Optional<SqlResult> nextUpdate = Optional.empty();
    private Optional<SqlResult> nextInsert = Optional.empty();

    ScriptedTable failSelect(SqlResult result) {
        nextSelect = Optional.of(result);
        return this;
    }

    ScriptedTable failUpdate(SqlResult result) {
        nextUpdate = Optional.of(result);
        return this;
    }

    ScriptedTable failInsert(SqlResult result) {
        nextInsert = Optional.of(result);
        return this;
    }

    @Override
    public SelectResult executeSelect(String typeCode) {
        Optional<SqlResult> forced = nextSelect;
        nextSelect = Optional.empty();
        return forced.map(r -> new SelectResult(r, Optional.<TransactionType>empty())).orElseGet(() -> rows.executeSelect(typeCode));
    }

    @Override
    public SqlResult executeUpdate(TransactionType row) {
        Optional<SqlResult> forced = nextUpdate;
        nextUpdate = Optional.empty();
        return forced.orElseGet(() -> rows.executeUpdate(row));
    }

    @Override
    public SqlResult executeInsert(TransactionType row) {
        Optional<SqlResult> forced = nextInsert;
        nextInsert = Optional.empty();
        return forced.orElseGet(() -> rows.executeInsert(row));
    }

    @Override
    public SqlResult executeDelete(String typeCode) {
        return rows.executeDelete(typeCode);
    }

    @Override
    public void syncpoint() {
        rows.syncpoint();
    }
}
