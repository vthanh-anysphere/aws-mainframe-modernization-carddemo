package com.example.modernization.poc.cobtupdt;

import com.example.modernization.poc.common.SqlCode;
import com.example.modernization.shared.cobol.Pic;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Fake table: PK duplicate -803, no row +100, delete restricted by a category row -532. */
class InMemoryTransactionTypeMaintenance implements TransactionTypeMaintenance {
    final Map<String, String> rows = new LinkedHashMap<>();
    final Set<String> categoryTypes = new LinkedHashSet<>();
    private final Deque<Integer> forced = new ArrayDeque<>();

    InMemoryTransactionTypeMaintenance withType(String type, String description) {
        rows.put(Pic.x(type, 2), Pic.x(description, 50));
        return this;
    }

    InMemoryTransactionTypeMaintenance withCategory(String type) {
        categoryTypes.add(Pic.x(type, 2));
        return this;
    }

    /** The next statement returns this SQLCODE without touching the table. */
    InMemoryTransactionTypeMaintenance forceNext(int sqlcode) {
        forced.addLast(sqlcode);
        return this;
    }

    @Override
    public int insert(String trType, String trDescription) {
        if (!forced.isEmpty()) {
            return forced.pollFirst();
        }
        String key = Pic.x(trType, 2);
        if (rows.containsKey(key)) {
            return SqlCode.DUPLICATE_KEY;
        }
        rows.put(key, Pic.x(trDescription, 50));
        return SqlCode.OK;
    }

    @Override
    public int update(String trType, String trDescription) {
        if (!forced.isEmpty()) {
            return forced.pollFirst();
        }
        String key = Pic.x(trType, 2);
        if (!rows.containsKey(key)) {
            return SqlCode.NOT_FOUND;
        }
        rows.put(key, Pic.x(trDescription, 50));
        return SqlCode.OK;
    }

    @Override
    public int delete(String trType) {
        if (!forced.isEmpty()) {
            return forced.pollFirst();
        }
        String key = Pic.x(trType, 2);
        if (!rows.containsKey(key)) {
            return SqlCode.NOT_FOUND;
        }
        if (categoryTypes.contains(key)) {
            return SqlCode.FK_RESTRICT;
        }
        rows.remove(key);
        return SqlCode.OK;
    }
}
