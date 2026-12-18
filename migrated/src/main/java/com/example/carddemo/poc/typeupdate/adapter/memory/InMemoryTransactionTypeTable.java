package com.example.carddemo.poc.typeupdate.adapter.memory;

import com.example.carddemo.poc.typeupdate.adapter.TaskTable;
import com.example.carddemo.poc.typeupdate.domain.SelectResult;
import com.example.carddemo.poc.typeupdate.domain.SqlResult;
import com.example.carddemo.shared.domain.TransactionType;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * CARDDEMO.TRANSACTION_TYPE with the one constraint COTRTUPC can hit: a code that still has
 * TRANSACTION_TYPE_CATEGORY rows cannot be deleted (TRNTYCAT.ddl, ON DELETE RESTRICT), which Db2 reports as -532.
 * A statement that changes no row returns +100, as Db2 does for searched UPDATE and DELETE.
 * {@link #syncpoint()} counts commits so tests can see where the program commits.
 */
public final class InMemoryTransactionTypeTable implements TaskTable {

    private final TreeMap<String, String> rows = new TreeMap<>();
    private final TreeSet<String> codesWithCategories = new TreeSet<>();
    private int syncpoints;

    /**
     * The rows of app/app-transaction-type-db2/ctl/DB2LTTYP.ctl:17-23 and the codes that DB2LTCAT.ctl:20-37 gives
     * category rows (all seven).
     */
    public static InMemoryTransactionTypeTable seeded() {
        InMemoryTransactionTypeTable table = new InMemoryTransactionTypeTable();
        table.put(new TransactionType("01", "PURCHASE"));
        table.put(new TransactionType("02", "PAYMENT"));
        table.put(new TransactionType("03", "CREDIT"));
        table.put(new TransactionType("04", "AUTHORIZATION"));
        table.put(new TransactionType("05", "REFUND"));
        table.put(new TransactionType("06", "REVERAL"));
        table.put(new TransactionType("07", "ADJUSTMENT"));
        for (String code : table.rows.keySet()) {
            table.addCategory(code);
        }
        return table;
    }

    public void put(TransactionType row) {
        rows.put(row.code(), row.description());
    }

    public void addCategory(String code) {
        codesWithCategories.add(code);
    }

    public Optional<TransactionType> find(String code) {
        return Optional.ofNullable(rows.get(code)).map(description -> new TransactionType(code, description));
    }

    public int size() {
        return rows.size();
    }

    public List<TransactionType> snapshot() {
        return rows.entrySet().stream().map(e -> new TransactionType(e.getKey(), e.getValue())).toList();
    }

    public int syncpoints() {
        return syncpoints;
    }

    @Override
    public SelectResult executeSelect(String typeCode) {
        return find(typeCode).map(SelectResult::found).orElseGet(SelectResult::notFound);
    }

    @Override
    public SqlResult executeUpdate(TransactionType row) {
        if (!rows.containsKey(row.code())) {
            return SqlResult.notFound();
        }
        rows.put(row.code(), row.description());
        return SqlResult.success();
    }

    @Override
    public SqlResult executeInsert(TransactionType row) {
        rows.put(row.code(), row.description());
        return SqlResult.success();
    }

    @Override
    public SqlResult executeDelete(String typeCode) {
        if (!rows.containsKey(typeCode)) {
            return SqlResult.notFound();
        }
        if (codesWithCategories.contains(typeCode)) {
            return SqlResult.of(SqlResult.DELETE_RESTRICTED, "");
        }
        rows.remove(typeCode);
        return SqlResult.success();
    }

    @Override
    public void syncpoint() {
        syncpoints++;
    }

    /** Nothing to back out: every change is visible at once, as after SYNCPOINT. */
    @Override
    public void close() {
        // no unit of work to end
    }
}
