package com.example.modernization.poc.cotrtupc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Db2 stand-in for unit tests: CHAR(2) keys, +100 when no row matches, -803 on a duplicate insert,
 * -532 when category rows reference a deleted type. Further failures can be queued per operation.
 */
class InMemoryCotrtupcTransactionTypeRepository implements CotrtupcTransactionTypeRepository {

    static final String FK_MESSAGE = "update or delete on table \"transaction_type\" violates foreign key "
            + "constraint \"trc_type_code_fk\" on table \"transaction_type_category\"";
    static final String DUPLICATE_MESSAGE = "duplicate key value violates unique constraint \"transaction_type_pk\"";

    final Map<String, String> rows = new TreeMap<>();
    final Set<String> categoryRefs = new HashSet<>();
    final List<String> log = new ArrayList<>();
    int syncpoints;
    private final Map<String, Deque<SqlResult>> failures = new TreeMap<>();

    InMemoryCotrtupcTransactionTypeRepository row(String type, String desc) {
        rows.put(Cobol.x(type, 2), desc);
        return this;
    }

    InMemoryCotrtupcTransactionTypeRepository childOf(String type) {
        categoryRefs.add(Cobol.x(type, 2));
        return this;
    }

    void failNext(String operation, int sqlcode, String sqlerrmc) {
        failures.computeIfAbsent(operation, k -> new ArrayDeque<>()).add(new SqlResult(sqlcode, sqlerrmc));
    }

    private SqlResult injected(String operation) {
        Deque<SqlResult> q = failures.get(operation);
        return q == null ? null : q.pollFirst();
    }

    @Override
    public Fetch selectByType(String trType) {
        log.add("SELECT " + trType);
        SqlResult f = injected("select");
        if (f != null) {
            return new Fetch(f, null);
        }
        String key = Cobol.x(trType, 2);
        String desc = rows.get(key);
        return desc == null ? new Fetch(SqlResult.NOT_FOUND, null) : new Fetch(SqlResult.OK, new Row(key, desc));
    }

    @Override
    public SqlResult updateDescription(String trType, String trDescription) {
        log.add("UPDATE " + trType + " " + trDescription);
        SqlResult f = injected("update");
        if (f != null) {
            return f;
        }
        String key = Cobol.x(trType, 2);
        if (!rows.containsKey(key)) {
            return SqlResult.NOT_FOUND;
        }
        rows.put(key, trDescription);
        return SqlResult.OK;
    }

    @Override
    public SqlResult insert(String trType, String trDescription) {
        log.add("INSERT " + trType + " " + trDescription);
        SqlResult f = injected("insert");
        if (f != null) {
            return f;
        }
        String key = Cobol.x(trType, 2);
        if (rows.containsKey(key)) {
            return new SqlResult(-803, DUPLICATE_MESSAGE);
        }
        rows.put(key, trDescription);
        return SqlResult.OK;
    }

    @Override
    public SqlResult deleteByType(String trType) {
        log.add("DELETE " + trType);
        SqlResult f = injected("delete");
        if (f != null) {
            return f;
        }
        String key = Cobol.x(trType, 2);
        if (!rows.containsKey(key)) {
            return SqlResult.NOT_FOUND;
        }
        if (categoryRefs.contains(key)) {
            return new SqlResult(-532, FK_MESSAGE);
        }
        rows.remove(key);
        return SqlResult.OK;
    }

    @Override
    public void syncpoint() {
        log.add("SYNCPOINT");
        syncpoints++;
    }
}
